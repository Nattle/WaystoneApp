"""Exercise the publication guard without reading the developer's index or history."""

from pathlib import Path
import stat
import subprocess
import sys
import tempfile
import unittest
import zipfile

from public_source import REQUIRED, validate_archive

GUARD = Path(__file__).with_name("check-public-source.py").resolve()


class PublicSourceTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.root, check=True, capture_output=True)

    def commit(self):
        self.git(
            "-c", "user.name=Test", "-c", "user.email=test@example.org",
            "commit", "--no-gpg-sign", "-m", "fixture",
        )

    def check(self, *args, cwd=None):
        return subprocess.run(
            [sys.executable, GUARD, *args], cwd=cwd or self.root, text=True, capture_output=True
        )

    def test_export_checks_files_and_content_without_printing_credentials(self):
        archive = self.root / "source.zip"
        fake = "ghp_" + "A" * 36
        for name, contents in [
            ("README.md", fake),
            (".firebaserc", "{}"),
            ("values.xml", "1:123456789:" + "android:123456789abc"),
            ("Info.plist", "1:123456789:" + "ios:123456789abc"),
            ("project.pbxproj", "DEVELOPMENT_TEAM = " + "ABC1234567;"),
            ("private-validation/foo", ""),
            ("PRIVATE-VALIDATION/foo", ""),
            ("dist/release-manifest.json", ""),
            ("waystone.ipa", ""),
            ("waystone.aab", ""),
            ("waystone.apk", ""),
            ("waystone-v1.0.0-dSYMs.zip", ""),
            ("GoogleService-Info.plist", ""),
            (".git/config", ""),
        ]:
            with self.subTest(name=name):
                with zipfile.ZipFile(archive, "w") as bundle:
                    for path in REQUIRED:
                        bundle.writestr(path, "")
                    bundle.writestr(name, contents)
                with self.assertRaises(ValueError) as error:
                    validate_archive(archive, REQUIRED | {name})
                self.assertNotIn(fake, str(error.exception))
        with self.assertRaises(ValueError):
            validate_archive(archive, REQUIRED)

    def test_export_rejects_symbolic_links(self):
        archive = self.root / "source.zip"
        link = zipfile.ZipInfo("linked-data")
        link.external_attr = (stat.S_IFLNK | 0o777) << 16
        with zipfile.ZipFile(archive, "w") as bundle:
            for path in REQUIRED:
                bundle.writestr(path, "")
            bundle.writestr(link, "../data")
        with self.assertRaisesRegex(ValueError, "linked-data"):
            validate_archive(archive, REQUIRED | {link.filename})

    def test_index_and_history_are_separate_publication_scopes(self):
        self.git("init")
        private = ["name-release.txt", "key.JKS", "GoogleService-Info.plist", ".env.local", "google-services.json"]
        for name in ["release.env.example", ".env.example", *private]:
            (self.root / name).write_text("dummy value")
        self.git("add", ".")
        result = self.check()
        self.assertEqual(result.returncode, 1)
        for name in private:
            self.assertIn(name, result.stderr)
        self.assertNotIn("dummy value", result.stderr)
        self.commit()
        self.git("rm", "--cached", *private)
        self.assertEqual(self.check().returncode, 0)
        self.assertEqual(self.check("--history").returncode, 1)

    def test_private_fixtures_are_allowed_locally_but_block_publication_even_after_deletion(self):
        self.git("init")
        fixture = self.root / "private-validation" / "jvmTest" / "fixture.txt"
        fixture.parent.mkdir(parents=True)
        fixture.write_text("private test input")
        (self.root / ".gitattributes").write_text("/private-validation export-ignore\n")
        self.git("add", ".")
        self.assertEqual(self.check().returncode, 0)
        self.assertEqual(self.check("--history").returncode, 1)
        self.commit()
        self.git("rm", "-r", "private-validation")
        self.commit()
        result = self.check("--history")
        self.assertEqual(result.returncode, 1)
        self.assertIn("private-validation/", result.stderr)
        self.assertNotIn(fixture.name, result.stderr)

    def test_local_fixtures_still_get_checked_for_private_filenames(self):
        self.git("init")
        key = self.root / "private-validation" / "secret.key"
        key.parent.mkdir()
        key.write_text("dummy")
        self.git("add", ".")
        result = self.check()
        self.assertEqual(result.returncode, 1)
        self.assertIn("secret.key", result.stderr)

    def test_shallow_checkout_cannot_verify_history(self):
        self.git("init")
        (self.root / "README.md").write_text("public")
        self.git("add", ".")
        self.commit()
        self.assertEqual(self.check("--history").returncode, 0)
        self.git("clone", "--depth=1", self.root.as_uri(), "shallow")
        result = self.check("--history", cwd=self.root / "shallow")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("full checkout", result.stderr)


if __name__ == "__main__":
    unittest.main()
