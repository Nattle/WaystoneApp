#!/usr/bin/env bash
# Both distributions must carry the same release metadata and valid signatures.
set -euo pipefail
case "${1:?Expected googlePlay or noGoogle}" in
  googlePlay)
    output_root=androidApp/build
    bundle_path="$output_root/outputs/bundle/release/androidApp-release.aab"
    jarsigner -verify "$bundle_path" 2>&1 | grep -Fq 'jar verified.'
    ;;
  noGoogle) output_root=androidApp/build/noGoogle ;;
  *) echo "Expected googlePlay or noGoogle" >&2; exit 2 ;;
esac
apksigner=$(find "${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK path is not configured}}/build-tools" -type f -name apksigner -print | sort -V | tail -n 1)
apk_path="$output_root/outputs/apk/release/androidApp-release.apk"
manifest_path="$output_root/intermediates/packaged_manifests/release/processReleaseManifestForPackage/AndroidManifest.xml"
mapping_path="$output_root/outputs/mapping/release/mapping.txt"
test -f "$apk_path"
grep -Fq '# compiler: R8' "$mapping_path"
grep -Fq "android:versionCode=\"$RELEASE_VERSION_CODE\"" "$manifest_path"
grep -Fq "android:versionName=\"$RELEASE_VERSION_NAME\"" "$manifest_path"
"$apksigner" verify --verbose --print-certs "$apk_path"
if [[ "$1" == noGoogle ]]; then
  python3 scripts/verify-no-google-apk.py "$apk_path"
fi
