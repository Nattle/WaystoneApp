import importlib.util
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("verify_no_google", Path(__file__).with_name("verify-no-google-apk.py"))
verifier = importlib.util.module_from_spec(spec)
spec.loader.exec_module(verifier)


class NoGoogleApkTest(unittest.TestCase):
    def check_apk(self, dex=None, manifest=b"manifest"):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "candidate.apk"
            with ZipFile(path, "w") as apk:
                apk.writestr("AndroidManifest.xml", manifest)
                for name, data in (dex if dex is not None else {"classes.dex": b"Ldev/nattle/waystone/MainActivity;"}).items():
                    apk.writestr(name, data)
            verifier.verify(path)

    def test_accepts_apk_without_google(self):
        self.check_apk()

    def test_rejects_google_sdk_in_secondary_dex(self):
        for package in ("com/google/firebase", "com/google/android/gms", "com/google/android/play", "com/android/billingclient"):
            with self.subTest(package=package), self.assertRaisesRegex(ValueError, "classes2.dex"):
                self.check_apk({"classes.dex": b"app", "classes2.dex": f"L{package}/Client;".encode()})

    def test_rejects_google_permissions_in_binary_manifest(self):
        for permission in ("com.google.android.gms.permission.AD_ID", "com.android.vending.BILLING"):
            for encoding in ("utf-8", "utf-16le"):
                with self.subTest(permission=permission, encoding=encoding), self.assertRaisesRegex(ValueError, "permission"):
                    self.check_apk(manifest=permission.encode(encoding))

    def test_rejects_missing_dex(self):
        with self.assertRaisesRegex(ValueError, "no DEX"):
            self.check_apk({})
