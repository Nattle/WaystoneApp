"""Exercise the public handoff using independent Git histories and a local release double."""
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import publish_waystone_app as publisher
from public_source import REQUIRED

TAG = "v3.1.0"


class PublicationTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.private = self.root / "private"
        self.public = self.root / "public"
        self.remote = self.root / "remote.git"
        self.dist = self.root / "dist"
        self.dist.mkdir()
        for repo in (self.private, self.public):
            repo.mkdir()
            publisher.git(repo, "init", "-q", "-b", "main")
            publisher.git(repo, "config", "user.name", "Test")
            publisher.git(repo, "config", "user.email", "test@example.org")
        self.write(self.public, ".github/FUNDING.yml", "sponsors")
        self.write(self.public, "README.md", "original")
        self.write(self.public, "assets/public.png", "public-only")
        self.parent = self.commit(self.public)
        publisher.git(self.root, "clone", "--bare", "-q", str(self.public), str(self.remote))
        self.write(self.private, "release.env", "historical credentials")
        self.commit(self.private)
        (self.private / "release.env").unlink()
        for path in REQUIRED:
            self.write(self.private, path, path)
        for name in ("check-public-source.py", "export-public-source.py", "public_source.py"):
            shutil.copy2(publisher.ROOT / "scripts" / name, self.private / "scripts")
        (self.private / "gradlew").chmod(0o755)
        self.write(self.private, ".gitattributes", "/private-validation export-ignore\n")
        self.write(self.private, ".gitignore", "__pycache__/\nlocal.properties\n")
        self.write(self.private, ".github/workflows/private.yml", "private workflow")
        self.write(self.private, "private-validation/fixture", "private")
        self.write(self.private, "private-validation/release-repository", "Example/Tracker\n")
        self.write(self.private, "README.md", "new")
        self.write(self.private, "old folder/source.kt", "old")
        self.sha = self.commit(self.private)
        self.write(self.private, "local.properties", "ignored by export")
        self.write(self.private, "README.md", "uncommitted")
        root = patch.object(publisher, "ROOT", self.private)
        root.start()
        self.addCleanup(root.stop)
        self.prepare(TAG)

    @staticmethod
    def write(repo, path, data):
        output = repo / path
        output.parent.mkdir(exist_ok=True, parents=True)
        output.write_text(data)

    @staticmethod
    def commit(repo):
        publisher.git(repo, "add", "-A")
        publisher.git(repo, "commit", "-qm", "fixture")
        return publisher.git(repo, "rev-parse", "HEAD")

    def prepare(self, tag):
        items = []
        for suffix in (".apk", "-no-google.apk", ".aab", ".ipa", "-dSYMs.zip"):
            path = self.dist / f"waystone-{tag}{suffix}"
            path.write_text(suffix)
            items.append({"name": path.name, "sha256": publisher.digest(path),
                          "platform": "android" if suffix.endswith((".apk", ".aab")) else "ios"})
        manifest = {"local_checks": "mobile-v1", "tag": tag, "git_sha": self.sha, "artifacts": items}
        self.write(self.dist, "release-manifest.json", json.dumps(manifest))

    def clone(self):
        repo = Path(tempfile.mkdtemp(dir=self.root))
        publisher.git(self.root, "clone", "--quiet", "--no-checkout", str(self.remote), str(repo))
        return repo

    def publish(self, tag, archive, repo=None):
        return publisher.publish_source(repo or self.clone(), tag, archive, publisher.source_files(self.sha))

    def test_public_parent_only_preserves_metadata_and_deletes_obsolete_source(self):
        archive, assets = publisher.release_assets(self.dist, TAG, self.sha)
        self.assertEqual({p.name for p in assets}, {
            f"waystone-{TAG}{ext}{checksum}" for ext in (".apk", "-no-google.apk", "-source.zip")
            for checksum in ("", ".sha256")
        })
        with zipfile.ZipFile(archive) as bundle:
            self.assertNotIn("private-validation/fixture", bundle.namelist())
            self.assertNotIn("local.properties", bundle.namelist())
        first = self.publish(TAG, archive)
        self.assertEqual(first, self.publish(TAG, archive))
        remote = self.remote
        self.assertEqual(self.parent, publisher.git(remote, "rev-parse", f"{TAG}^"))
        self.assertEqual(first, publisher.git(remote, "rev-parse", "main"))
        self.assertEqual("new", publisher.git(remote, "show", f"{TAG}:README.md"))
        files = publisher.tree(remote, TAG)
        self.assertIn(".github/FUNDING.yml", files)
        self.assertIn("assets/public.png", files)
        self.assertNotIn(".github/workflows/private.yml", files)
        self.assertNotIn("private-validation/fixture", files)
        self.assertNotIn("local.properties", files)
        self.assertTrue(files["gradlew"].startswith("100755 "))
        self.assertEqual("2", publisher.git(remote, "rev-list", "--count", "--all"))
        (self.private / "old folder/source.kt").unlink()
        (self.private / "local.properties").unlink()
        self.sha = self.commit(self.private)
        second = "v3.1.1"
        self.prepare(second)
        next_zip, _ = publisher.release_assets(self.dist, second, self.sha)
        with self.assertRaisesRegex(ValueError, "different source"):
            self.publish(TAG, next_zip)
        self.publish(second, next_zip)
        self.assertNotIn("old folder/source.kt", publisher.tree(remote, "main"))
        self.assertEqual(first, publisher.git(remote, "rev-parse", "main^"))
        self.assertEqual(first, publisher.git(remote, "rev-parse", TAG))

    def test_export_rejects_release_repo_but_accepts_public_suffix(self):
        self.write(self.private, "docs.md", "https://github.com/Example/TrackerApp")
        self.sha = self.commit(self.private)
        self.prepare(TAG)
        archive, _ = publisher.release_assets(self.dist, TAG, self.sha)
        with zipfile.ZipFile(archive) as bundle:
            self.assertNotIn("private-validation/release-repository", bundle.namelist())
        archive.unlink()
        self.write(self.private, "docs.md", "https://github.com/example/tracker.git")
        self.sha = self.commit(self.private)
        self.prepare(TAG)
        with self.assertRaises(subprocess.CalledProcessError):
            publisher.release_assets(self.dist, TAG, self.sha)
        self.assertFalse(archive.exists())

    def test_failed_push_leaves_no_tag_or_overwritten_branch(self):
        archive, _ = publisher.release_assets(self.dist, TAG, self.sha)
        stale = self.clone()
        self.write(self.public, "NOTICE", "concurrent edit")
        change = self.commit(self.public)
        publisher.git(self.public, "push", "-q", str(self.remote), "main")
        with self.assertRaises(subprocess.CalledProcessError):
            self.publish(TAG, archive, stale)
        self.assertEqual(change, publisher.git(self.remote, "rev-parse", "main"))
        self.assertEqual("", publisher.git(self.remote, "tag", "--list"))

    def test_wrong_commit_or_tampered_apk_fails_before_export(self):
        with self.assertRaisesRegex(ValueError, "manifest"):
            publisher.release_assets(self.dist, TAG, "other")
        self.write(self.dist, f"waystone-{TAG}-no-google.apk", "tampered")
        with self.assertRaisesRegex(ValueError, "APK differs"):
            publisher.release_assets(self.dist, TAG, self.sha)
        self.assertEqual([], list(self.dist.glob("*-source.zip")))

    def test_creates_verified_draft_and_never_publishes_an_unexpected_asset(self):
        _, assets = publisher.release_assets(self.dist, TAG, self.sha)
        calls = [subprocess.CalledProcessError(1, "gh"), "", "url"]
        extra = json.dumps({"draft": True, "assets": [{"name": "private.ipa"}]})
        with patch.object(publisher, "release", side_effect=calls) as gh, \
                patch.object(subprocess, "check_output", return_value=extra):
            with self.assertRaisesRegex(ValueError, "Unexpected assets"):
                publisher.publish_assets(TAG, "public-commit", assets)
        self.assertEqual(["view", "create", "view"], [call.args[0] for call in gh.call_args_list])
        create = gh.call_args_list[1].args
        self.assertIn("--draft", create)
        self.assertIn("--verify-tag", create)
        self.assertIn("https://github.com/Nattle/WaystoneApp/tree/public-commit", create[-1])
        self.assertNotIn(self.sha, create[-1])

    def test_public_release_requires_exact_digests_and_never_overwrites_published_assets(self):
        _, assets = publisher.release_assets(self.dist, TAG, self.sha)
        good = [{"name": p.name, "digest": "sha256:" + publisher.digest(p)} for p in assets]
        wrong = [*good[:-1], {**good[-1], "digest": "wrong"}]
        for draft, uploaded, commands in [
            (True, good, ["view", "upload", "edit", "view"]),
            (True, wrong, ["view", "upload"]),
            (False, good, ["view"]),
            (False, wrong, ["view"]),
        ]:
            with self.subTest(draft=draft, match=uploaded == good):
                result = json.dumps({"draft": draft, "assets": uploaded})
                with patch.object(publisher, "release", return_value="false") as gh, \
                        patch.object(subprocess, "check_output", return_value=result):
                    if uploaded == good:
                        publisher.publish_assets(TAG, "public-commit", assets)
                    else:
                        with self.assertRaisesRegex(ValueError, "assets differ"):
                            publisher.publish_assets(TAG, "public-commit", assets)
                    self.assertEqual(commands, [call.args[0] for call in gh.call_args_list])
