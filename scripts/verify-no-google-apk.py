#!/usr/bin/env python3
"""Reject Google SDK references and permissions in the actual no-Google APK."""
import sys
from pathlib import Path
from zipfile import ZipFile


def verify(path: Path) -> None:
    with ZipFile(path) as apk:
        dex_files = [name for name in apk.namelist() if name.startswith("classes") and name.endswith(".dex")]
        if not dex_files:
            raise ValueError("APK contains no DEX files")
        for name in dex_files:
            data = apk.read(name)
            for prefix in (b"Lcom/google/firebase/", b"Lcom/google/android/gms/", b"Lcom/google/android/play/", b"Lcom/android/billingclient/"):
                if prefix in data:
                    raise ValueError(f"Google SDK reference {prefix!r} found in {name}")
        manifest = apk.read("AndroidManifest.xml")
        for permission in ("com.google.android.gms.permission.AD_ID", "com.android.vending.BILLING"):
            if any(permission.encode(encoding) in manifest for encoding in ("utf-8", "utf-16le")):
                raise ValueError(f"Google permission found: {permission}")
    print(f"Verified no Google SDK references or permissions: {path.name}")


if __name__ == "__main__":
    verify(Path(sys.argv[1]))
