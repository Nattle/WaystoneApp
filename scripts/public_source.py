"""Checks shared by the Git publication guard and source archive exporter."""

from pathlib import Path, PurePosixPath
import re
import stat
import zipfile

PRIVATE_VALIDATION = "private-validation/"
PRIVATE_SUFFIXES = {
    ".jks", ".keystore", ".p8", ".p12", ".mobileprovision", ".pem", ".key", ".pyc", ".pfx",
    ".ipa", ".apk", ".aab",
}
PRIVATE_NAMES = {
    "google-services.json", "googleservice-info.plist", "local.properties", "release.env", ".env",
    "release-manifest.json", ".firebaserc",
}

SECRET = re.compile(
    rb"-----BEGIN (?:[A-Z0-9 ]+ )?PRIVATE KEY-----|"
    rb"(?:github_pat_|gh[pousr]_)[a-zA-Z0-9_]{32,}|AIza[0-9A-Za-z_-]{35}|"
    rb"1:[0-9]+:(?:android|ios):[0-9a-fA-F]{8,}|"
    rb"\bDEVELOPMENT_TEAM\s*=\s*[\"\']?[A-Z0-9]{10}\b|"
    rb"(?:AKIA|ASIA)[A-Z0-9]{16}|(?:sk_live_|rk_live_)[A-Za-z0-9]{20,}"
)
REQUIRED = {
    "LICENSE",
    "gradlew",
    "gradle/wrapper/gradle-wrapper.jar",
    "gradle/packsanity.lock.json",
    "scripts/stage-packsanity.py",
    "settings.gradle.kts",
    "shared/build.gradle.kts",
    "androidApp/build.gradle.kts",
    "iosApp/iosApp.xcodeproj/project.pbxproj",
    "universalTrackerRuntime/tools/stage_catalog.py",
    "imports.json",
    "worlds.json",
    "packs.json",
}


def private_path(name: str, *, allow_validation: bool = False) -> bool:
    path = PurePosixPath(name.lower())
    if not allow_validation and name.lower().startswith(PRIVATE_VALIDATION):
        return True
    if path.suffix in PRIVATE_SUFFIXES or path.name in PRIVATE_NAMES:
        return True
    if path.name.endswith(("-release.txt", "-dsyms.zip")):
        return True
    return path.name.startswith(".env.") and path.name != ".env.example"


def validate_archive(archive: Path, expected: set[str], *, release_repo: str = "") -> None:
    # Ignore package paths and longer public repository names.
    repo_pattern = None
    slug = release_repo.lower().encode()
    if slug:
        repo_pattern = re.compile(
            rb"(?:github\.com/|(?<![\w./-]))" + re.escape(slug) + rb"(?![\w-])"
        )
    with zipfile.ZipFile(archive) as bundle:
        paths = {item.filename for item in bundle.infolist() if not item.is_dir()}
        if paths != expected or not REQUIRED <= paths:
            raise ValueError("Source archive does not match the tracked publication set")
        for name in sorted(paths):
            item = bundle.getinfo(name)
            if (
                private_path(name)
                or ".git" in PurePosixPath(name).parts
                or stat.S_ISLNK(item.external_attr >> 16)
            ):
                raise ValueError(f"Unpublishable source path: {name}")
            data = bundle.read(item)
            if repo_pattern:
                lower = data.lower()
                if slug in lower and repo_pattern.search(lower):
                    raise ValueError(f"Release repository reference in {name}. Review locally.")
            if SECRET.search(data):
                raise ValueError(f"Possible credential in {name}. Review locally.")
