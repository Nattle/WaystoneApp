#!/usr/bin/env bash
# Builds signed mobile artifacts locally, stages them on a draft GitHub Release,
# then dispatches private verification and publication to WaystoneApp.
set -euo pipefail

root_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cd "$root_dir"

log() {
  printf '[%s] %s\n' "$(date '+%H:%M:%S')" "$*"
}

usage() {
  echo "Usage: scripts/release.sh [--tag vX.Y.Z] [--yes] [--dry-run]" >&2
  exit 2
}

tag=""; assume_yes=false; dry_run=false
while (($#)); do
  case "$1" in
    --tag) tag=${2:-}; shift 2 ;;
    --smoke-android) shift ;; # Accepted for older invocations. Smoke tests always run.
    --skip-android|--skip-ios) echo "Releases require both local platform checks." >&2; exit 2 ;;
    --yes) assume_yes=true; shift ;;
    --dry-run) dry_run=true; assume_yes=true; shift ;;
    *) usage ;;
  esac
done

confirm() {
  "$assume_yes" && return 0
  local answer
  log "Awaiting confirmation: $1"
  IFS= read -r -p "${1} [y/N] " answer
  [[ "$answer" =~ ^[Yy]([Ee][Ss])?$ ]]
}
require_command() { command -v "$1" >/dev/null || { echo "Missing required command: $1" >&2; return 1; }; }
decode_base64() { base64 --decode 2>/dev/null || base64 -D; }

check_ios_disk_space() {
  # Kotlin/Native linking, Xcode intermediates, the archive and IPA export can
  # coexist. This is a minimum headroom check, not a peak-usage guarantee.
  local directory available_kib minimum_kib=$((10 * 1024 * 1024))
  for directory in "$root_dir" "${TMPDIR:-/tmp}"; do
    available_kib=$(df -Pk "$directory" | awk 'END {print $4}')
    if [[ ! "$available_kib" =~ ^[0-9]+$ ]]; then
      echo "Unable to determine free disk space for $directory." >&2
      return 1
    fi
    if ((available_kib < minimum_kib)); then
      echo "Insufficient disk space for iOS release: $directory has $((available_kib / 1024)) MiB free; at least 10 GiB is required." >&2
      echo "Free disk space before retrying. Kotlin/Native libtool write failures with errno=28 mean the disk is full." >&2
      return 1
    fi
  done
}

android_sdk_dir() {
  if [[ -n ${ANDROID_HOME:-} && -d $ANDROID_HOME ]]; then
    printf '%s\n' "$ANDROID_HOME"
  elif [[ -n ${ANDROID_SDK_ROOT:-} && -d $ANDROID_SDK_ROOT ]]; then
    printf '%s\n' "$ANDROID_SDK_ROOT"
  elif [[ -f local.properties ]]; then
    awk -F= '/^sdk\.dir=/{sub(/^sdk\.dir=/, ""); gsub(/\\\\:/, ":"); print; exit}' local.properties
  elif [[ -d "$HOME/Library/Android/sdk" ]]; then
    printf '%s\n' "$HOME/Library/Android/sdk"
  fi
}

require_command git
if ! "$dry_run"; then
  require_command gh; require_command jq; require_command python3
fi
log "Release script started in $root_dir (dry run: $dry_run)."

# Reused artifacts are trusted by the release workflows based on the manifest's Git SHA.
require_clean_release_tree() {
  local status
  status=$(git status --porcelain)
  if [[ -n "$status" ]]; then
    echo "Release requires a clean working tree so staged artifacts match the recorded commit." >&2
    exit 1
  fi
}
require_clean_release_tree

load_release_env() {
  if [[ ! -f scripts/release.env ]]; then
    log "No scripts/release.env found; using the current environment."
    return 0
  fi
  log "Validating scripts/release.env."
  # Validate in a separate Bash process so quoted multi-line values work.
  if ! bash -n scripts/release.env 2>/dev/null || ! bash -e -c 'set -a; source "$1"' bash scripts/release.env >/dev/null 2>&1; then
    echo "Unable to parse scripts/release.env. Check that every entry is a valid shell assignment and quote multi-line values." >&2
    return 1
  fi
  log "Loading scripts/release.env."
  set -a
  # Keep parser errors private because this file contains release credentials.
  if ! source scripts/release.env >/dev/null 2>&1; then
    set +a
    echo "Unable to parse scripts/release.env." >&2
    return 1
  fi
  set +a
  log "Release environment loaded."
}

load_release_env

if ! "$dry_run"; then
  repository=$(gh repo view --json nameWithOwner,isPrivate,defaultBranchRef)
  if ! jq -e '.nameWithOwner == "Nattle/Waystone" and .isPrivate' <<< "$repository" >/dev/null; then
    echo "Run releases from the private Nattle/Waystone repository." >&2
    exit 1
  fi
  log "Fetching release tags from origin."
  git fetch --progress --tags origin
  log "Release tags fetched."
else
  log "Dry run: using locally available Git refs; no network, builds, files, releases, or workflows will be changed."
fi
log "Finding the latest stable release tag."
latest_tag=$(git tag --list | grep -E '^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$' | sort -V | tail -n 1 || true)
if [[ -n "$latest_tag" ]]; then
  log "Latest stable release tag is $latest_tag."
else
  log "No stable release tag was found locally."
fi
if [[ -z "$tag" ]]; then
  if [[ -n "$latest_tag" ]]; then
    IFS=. read -r latest_major latest_minor latest_patch <<< "${latest_tag#v}"
    next_tag="v$latest_major.$latest_minor.$((10#$latest_patch + 1))"
  fi
  if [[ -n "$latest_tag" ]] && confirm "Release patch bump ${latest_tag} -> $next_tag"; then
    tag="$next_tag"
  else
    log "Awaiting release tag input."
    IFS= read -r -p 'Release tag (vX.Y.Z): ' tag
  fi
fi
if [[ ! "$tag" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
  echo "Release tag must be a stable semantic version such as v1.4.0." >&2; exit 1
fi
IFS=. read -r major minor patch <<< "${tag#v}"
if (( 10#$minor > 999 || 10#$patch > 999 )); then echo "Minor and patch must be less than 1000." >&2; exit 1; fi
if [[ -n "$latest_tag" ]] && [[ "$(printf '%s\n%s\n' "$latest_tag" "$tag" | sort -V | tail -n 1)" != "$tag" || "$tag" == "$latest_tag" ]]; then
  echo "Release tag must be newer than existing release $latest_tag." >&2; exit 1
fi
version=${tag#v}; build_number=$((10#$major * 1000000 + 10#$minor * 1000 + 10#$patch))
(( build_number >= 1 && build_number <= 2100000000 )) || { echo "Derived build number is invalid." >&2; exit 1; }
release_sha=$(git rev-parse HEAD)
log "Preparing release $tag from $release_sha (build $build_number)."
if "$dry_run"; then
  default_branch=$(git symbolic-ref --short refs/remotes/origin/HEAD)
else
  branch=$(jq -r '.defaultBranchRef.name' <<< "$repository")
  git fetch --progress origin "$branch" --no-tags
  default_branch="origin/$branch"
fi
log "Checking the release commit against $default_branch."
git merge-base --is-ancestor "$release_sha" "$default_branch" || {
  echo "Push the release commit to $default_branch before releasing." >&2
  exit 1
}
log "Release commit verified."

validate_secrets() {
  local variable
  for variable in "$@"; do
    [[ -n ${!variable:-} ]] || { echo "Set $variable in scripts/release.env or the environment." >&2; return 1; }
  done
}

if "$dry_run"; then
  echo "Dry run: $tag from $release_sha (build $build_number)."
  echo "Build both platforms locally, run Android and iOS checks, then tag, stage and dispatch."
  echo "After verification and App Store upload, publish a source commit, tag and APKs to Nattle/WaystoneApp."
  exit 0
fi

log "Checking local Android and iOS release prerequisites."
[[ "$(uname -s)" == Darwin && "$(uname -m)" == arm64 ]] || {
  echo "Local release checks require an Apple Silicon Mac with Xcode." >&2
  exit 1
}
for tool in java xcodebuild xcrun; do require_command "$tool"; done
python3 -c 'from websockets.sync.server import serve' || {
  echo "Install the local smoke dependencies with python3 -m pip install -r scripts/requirements-smoke.txt" >&2
  exit 1
}
validate_secrets ANDROID_KEYSTORE_BASE64 ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD GOOGLE_SERVICES_JSON_BASE64
validate_secrets APPLE_CERTIFICATE_BASE64 APPLE_CERTIFICATE_PASSWORD APPLE_PROVISIONING_PROFILE_BASE64 APPLE_KEYCHAIN_PASSWORD
sdk_dir=$(android_sdk_dir)
export ANDROID_HOME="$sdk_dir" ANDROID_SDK_ROOT="$sdk_dir"
for path in platform-tools/adb emulator/emulator cmdline-tools/latest/bin/avdmanager system-images/android-34/default/arm64-v8a/package.xml; do
  [[ -f "$sdk_dir/$path" ]] || { echo "Missing Android SDK input $sdk_dir/$path. See docs/releasing.md." >&2; exit 1; }
done
check_ios_disk_space

temp_dir=$(mktemp -d)
ios_plist=iosApp/iosApp/GoogleService-Info.plist
user_keychain_search_list=()
while IFS= read -r current_keychain; do
  [[ -e "$current_keychain" ]] && user_keychain_search_list+=("$current_keychain")
done < <(security list-keychains -d user | sed -E 's/^[[:space:]]*"//; s/"[[:space:]]*$//')
login_keychain="$HOME/Library/Keychains/login.keychain-db"
if [[ -e "$login_keychain" ]]; then
  user_keychain_search_list+=("$login_keychain")
fi
cleanup() {
  if [[ -f "$temp_dir/GoogleService-Info.plist" ]] && cmp -s "$temp_dir/GoogleService-Info.plist" "$ios_plist"; then
    rm -f "$ios_plist"
  fi
  if ((${#user_keychain_search_list[@]})); then
    security list-keychains -d user -s "${user_keychain_search_list[@]}" || true
  fi
  if [[ -n ${keychain_path:-} && -f "$keychain_path" ]]; then
    security delete-keychain "$keychain_path" || true
  fi
  rm -rf "$temp_dir"
}
trap cleanup EXIT

prepare_ios_firebase() {
  local candidate="$temp_dir/GoogleService-Info.plist" revision
  if [[ -s "$ios_plist" ]]; then
    log "Using local $ios_plist."
    candidate="$ios_plist"
  elif [[ -n ${GOOGLE_SERVICE_INFO_PLIST_BASE64:-} ]]; then
    log "Using iOS Firebase configuration from the release environment."
    printf '%s' "$GOOGLE_SERVICE_INFO_PLIST_BASE64" | decode_base64 > "$candidate"
  else
    # The private repo tracked this client config before public source exports.
    # Only consider ancestors of the verified release commit, never unrelated refs.
    revision=$(git log -1 --format=%H --diff-filter=AM "$release_sha" -- "$ios_plist")
    if [[ -z "$revision" ]]; then
      echo "No iOS Firebase configuration in this checkout's history. Save $ios_plist or set GOOGLE_SERVICE_INFO_PLIST_BASE64 in scripts/release.env." >&2
      return 1
    fi
    log "Using iOS Firebase configuration from private commit $revision."
    git show "$revision:$ios_plist" > "$candidate"
  fi
  python3 - "$candidate" "$temp_dir/google-services.json" <<'PY'
import json, plistlib, sys
from pathlib import Path
from xml.parsers.expat import ExpatError

try:
    ios = plistlib.loads(Path(sys.argv[1]).read_bytes())
    project = json.loads(Path(sys.argv[2]).read_bytes())["project_info"]["project_id"]
except (ValueError, KeyError, TypeError, plistlib.InvalidFileException, ExpatError):
    sys.exit("Invalid Firebase configuration. Check the iOS plist and Android google-services.json.")
if (not isinstance(ios, dict) or ios.get("BUNDLE_ID") != "dev.nattle.waystone"
        or not ios.get("GOOGLE_APP_ID") or not project or ios.get("PROJECT_ID") != project):
    sys.exit("Supply iosApp/iosApp/GoogleService-Info.plist for dev.nattle.waystone in the Android Firebase project.")
PY
  if [[ "$candidate" != "$ios_plist" ]]; then
    cp "$candidate" "$ios_plist"
  fi
}

printf '%s' "$GOOGLE_SERVICES_JSON_BASE64" | decode_base64 > "$temp_dir/google-services.json"
prepare_ios_firebase

dist_dir="dist/$tag"
log "Creating local staging directory $dist_dir."
rm -rf "$dist_dir"; mkdir -p "$dist_dir"

build_android() {
  log "Preparing Android signing inputs."
  printf '%s' "$ANDROID_KEYSTORE_BASE64" | decode_base64 > "$temp_dir/waystone-release.jks"
  cp "$temp_dir/google-services.json" androidApp/google-services.json
  export ANDROID_KEYSTORE_PATH="$temp_dir/waystone-release.jks" RELEASE_VERSION_NAME="$version" RELEASE_VERSION_CODE="$build_number"
  log "Testing shared code, catalog packaging and installed Android runtime."
  ./gradlew spotlessCheck test :shared:jvmTest :shared:testAndroidHostTest :universalTrackerRuntime:check -PexcludeLocalPacksCorpus=true -PgooglePlayServices=true --stacktrace
  python3 -m unittest discover -s scripts -p 'test_*.py'
  python3 scripts/android-regressions.py --output "$dist_dir/android-regressions"
  log "Building and validating Android release artifacts."
  ./gradlew :androidApp:lintRelease :androidApp:validateReleaseBundle :androidApp:assembleRelease -PexcludeLocalPacksCorpus=true -PgooglePlayServices=true --stacktrace
  bash scripts/verify-android-release.sh googlePlay
  # Stage before switching: Gradle may remove the previous distribution's task outputs.
  cp androidApp/build/outputs/bundle/release/androidApp-release.aab "$dist_dir/waystone-v$version.aab"
  cp androidApp/build/outputs/apk/release/androidApp-release.apk "$dist_dir/waystone-v$version.apk"
  ./gradlew :androidApp:lintRelease :androidApp:assembleRelease -PgooglePlayServices=false --stacktrace
  bash scripts/verify-android-release.sh noGoogle
  cp androidApp/build/noGoogle/outputs/apk/release/androidApp-release.apk "$dist_dir/waystone-v$version-no-google.apk"
  (cd "$dist_dir" && shasum -a 256 "waystone-v$version.aab" > "waystone-v$version.aab.sha256" && shasum -a 256 "waystone-v$version.apk" > "waystone-v$version.apk.sha256" && shasum -a 256 "waystone-v$version-no-google.apk" > "waystone-v$version-no-google.apk.sha256")
  log "Android artifacts staged."
}

build_ios() {
  log "Running shared and native Kotlin tests on iOS Simulator."
  ./gradlew :shared:iosSimulatorArm64Test --rerun -PexcludeLocalPacksCorpus=true --stacktrace
  # Android may have consumed space since the initial preflight.
  check_ios_disk_space
  log "Preparing iOS signing inputs and temporary keychain."
  certificate_path="$temp_dir/distribution.p12"; profile_path="$temp_dir/distribution.mobileprovision"; keychain_path="$temp_dir/waystone-signing.keychain-db"
  printf '%s' "$APPLE_CERTIFICATE_BASE64" | decode_base64 > "$certificate_path"; printf '%s' "$APPLE_PROVISIONING_PROFILE_BASE64" | decode_base64 > "$profile_path"
  security create-keychain -p "$APPLE_KEYCHAIN_PASSWORD" "$keychain_path"; security set-keychain-settings -lut 21600 "$keychain_path"; security unlock-keychain -p "$APPLE_KEYCHAIN_PASSWORD" "$keychain_path"
  security import "$certificate_path" -P "$APPLE_CERTIFICATE_PASSWORD" -A -t cert -f pkcs12 -k "$keychain_path"; security set-key-partition-list -S apple-tool:,apple: -k "$APPLE_KEYCHAIN_PASSWORD" "$keychain_path"; security list-keychain -d user -s "$keychain_path" "${user_keychain_search_list[@]}"
  security cms -D -i "$profile_path" > "$temp_dir/profile.plist"
  profile_uuid=$(/usr/libexec/PlistBuddy -c 'Print UUID' "$temp_dir/profile.plist"); profile_name=$(/usr/libexec/PlistBuddy -c 'Print Name' "$temp_dir/profile.plist"); team_id=$(/usr/libexec/PlistBuddy -c 'Print TeamIdentifier:0' "$temp_dir/profile.plist")
  signing_certificate_sha1=$(security find-identity -v -p codesigning "$keychain_path" | awk '/Apple Distribution/ { print $2; exit }')
  if [[ -z "$signing_certificate_sha1" ]]; then
    echo "The signing certificate does not contain an Apple Distribution identity." >&2
    exit 1
  fi
  profile_certificate_sha1s=$(
    python3 -c 'import hashlib, plistlib, sys; profile = plistlib.load(open(sys.argv[1], "rb")); print(*(hashlib.sha1(certificate).hexdigest().upper() for certificate in profile.get("DeveloperCertificates", [])), sep="\n")' "$temp_dir/profile.plist"
  )
  if ! grep -Fqx "$signing_certificate_sha1" <<< "$profile_certificate_sha1s"; then
    echo "The provisioning profile '$profile_name' does not include the imported Apple Distribution certificate." >&2
    echo "Regenerate the profile with that certificate and update APPLE_PROVISIONING_PROFILE_BASE64." >&2
    exit 1
  fi
  mkdir -p "$HOME/Library/MobileDevice/Provisioning Profiles"; cp "$profile_path" "$HOME/Library/MobileDevice/Provisioning Profiles/$profile_uuid.mobileprovision"
  log "Archiving iOS release artifact."
  if ! xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release -destination 'generic/platform=iOS' -archivePath "$temp_dir/Waystone.xcarchive" CODE_SIGN_STYLE=Manual CODE_SIGN_IDENTITY="Apple Distribution" DEVELOPMENT_TEAM="$team_id" WAYSTONE_PROVISIONING_PROFILE_SPECIFIER="$profile_name" MARKETING_VERSION="$version" CURRENT_PROJECT_VERSION="$build_number" archive 2>&1 | tee "$dist_dir/ios-archive.log"; then
    echo "iOS archive failed. Full build output preserved in $dist_dir/ios-archive.log; look above ARCHIVE FAILED for the underlying Gradle or linker error." >&2
    exit 1
  fi
  export_options="$temp_dir/ExportOptions.plist"; plutil -create xml1 "$export_options"
  /usr/libexec/PlistBuddy -c 'Add :method string app-store-connect' "$export_options"; /usr/libexec/PlistBuddy -c 'Add :signingStyle string manual' "$export_options"; /usr/libexec/PlistBuddy -c "Add :teamID string $team_id" "$export_options"; /usr/libexec/PlistBuddy -c 'Add :provisioningProfiles dict' "$export_options"; /usr/libexec/PlistBuddy -c "Add :provisioningProfiles:dev.nattle.waystone string $profile_name" "$export_options"; /usr/libexec/PlistBuddy -c 'Add :uploadSymbols bool true' "$export_options"
  log "Exporting iOS IPA."
  # Export re-signs embedded frameworks. Refresh key access after the archive,
  # which can take long enough for sleep or keychain locking to intervene.
  security unlock-keychain -p "$APPLE_KEYCHAIN_PASSWORD" "$keychain_path"
  /usr/libexec/PlistBuddy -c "Add :signingCertificate string $signing_certificate_sha1" "$export_options"
  if ! xcodebuild -exportArchive -archivePath "$temp_dir/Waystone.xcarchive" -exportPath "$temp_dir/export" -exportOptionsPlist "$export_options"; then
    ditto "$temp_dir/Waystone.xcarchive" "$dist_dir/Waystone.xcarchive"
    cp "$export_options" "$dist_dir/ExportOptions.plist"
    echo "IPA export failed. Archive and export options preserved in $dist_dir for an export-only retry." >&2
    echo "Check signing-key access in the Xcode distribution logs; the temporary signing keychain will be removed." >&2
    exit 1
  fi
  ipa_path=$(find "$temp_dir/export" -maxdepth 1 -type f -name '*.ipa' -print -quit); test -n "$ipa_path"
  mv "$ipa_path" "$dist_dir/waystone-v$version.ipa"; ditto -c -k --keepParent "$temp_dir/Waystone.xcarchive/dSYMs" "$dist_dir/waystone-v$version-dSYMs.zip"
  (cd "$dist_dir" && shasum -a 256 "waystone-v$version.ipa" > "waystone-v$version.ipa.sha256")
  log "iOS artifacts staged."
}

build_android
build_ios
log "Checking release payloads, both signed APKs, upgrades and iOS app launch."
python3 scripts/mobile_smoke.py "$tag" "$dist_dir"
log "Local release checks passed."

require_clean_release_tree
if [[ $(git rev-parse HEAD) != "$release_sha" ]]; then
  echo "HEAD changed during the release build. Rebuild from the intended commit." >&2
  exit 1
fi
python3 scripts/mobile_smoke.py "$tag" "$dist_dir" --verify-manifest "$release_sha"

log "Checking the source publication set before tagging."
python3 scripts/export-public-source.py "$temp_dir/waystone-$tag-source.zip"

log "Checking for draft GitHub release $tag."
git push origin "$release_sha:refs/tags/$tag"
if ! gh release view "$tag" >/dev/null 2>&1; then
  log "Creating draft GitHub release $tag."
  gh release create "$tag" --draft --title "Waystone $version" --target "$release_sha"
fi
log "Uploading staged artifacts to GitHub."
release_uploads=("$dist_dir/release-manifest.json")
while IFS= read -r artifact_name; do
  release_uploads+=("$dist_dir/$artifact_name")
  [[ ! -f "$dist_dir/$artifact_name.sha256" ]] || release_uploads+=("$dist_dir/$artifact_name.sha256")
done < <(jq -r '.artifacts[].name' "$dist_dir/release-manifest.json")
gh release upload "$tag" "${release_uploads[@]}" --clobber
log "Waiting for staged release artifacts to be downloadable."
staged_release_dir="$temp_dir/staged-release"
mkdir -p "$staged_release_dir"
staged_artifacts_ready=false
for attempt in {1..12}; do
  if gh release download "$tag" --pattern release-manifest.json --clobber --dir "$staged_release_dir" \
      && cmp -s "$dist_dir/release-manifest.json" "$staged_release_dir/release-manifest.json"; then
    staged_artifacts_ready=true
    while IFS= read -r name; do
      if ! gh release download "$tag" --pattern "$name" --clobber --dir "$staged_release_dir" </dev/null \
          || ! cmp -s "$dist_dir/$name" "$staged_release_dir/$name"; then
        staged_artifacts_ready=false
        break
      fi
    done < <(jq -r '.artifacts[].name' "$dist_dir/release-manifest.json")
    "$staged_artifacts_ready" && break
  fi
  log "Staged artifacts are not all available yet (attempt $attempt/12); retrying in 5 seconds."
  sleep 5
done
"$staged_artifacts_ready" || { echo "Staged release artifacts did not become available with their manifest checksums." >&2; exit 1; }
python3 scripts/mobile_smoke.py "$tag" "$staged_release_dir" --verify-manifest "$release_sha"
log "Dispatching private release checks for Android and iOS."
gh workflow run ios-release.yml --ref "$tag" -f release_tag="$tag"
echo "Draft release $tag staged from $release_sha. Follow the iOS release workflow through the WaystoneApp publication job."
