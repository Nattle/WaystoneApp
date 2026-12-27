import copy
from datetime import datetime, timezone
import hashlib
import importlib.util
import io
from pathlib import Path
import subprocess
import unittest
from unittest.mock import patch
import zipfile


spec = importlib.util.spec_from_file_location(
    "cleanup_artifacts", Path(__file__).with_name("cleanup-actions-artifacts.py")
)
cleanup = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cleanup)
NOW = datetime(2026, 10, 19, tzinfo=timezone.utc)


class Client:
    def __init__(self):
        self.rows = [{"id": 12, "name": "waystone-v2.0.0", "size_in_bytes": 100,
                      "expired": False, "created_at": "2026-10-01T00:00:00Z"}]
        self.contents = [("waystone-v2.0.0.apk", b"signed APK"), ("checksum.txt", b"checksum")]
        self.assets = [{"id": i, "name": name, "size": len(data), "state": "uploaded",
                        "digest": "sha256:" + hashlib.sha256(data).hexdigest()}
                       for i, (name, data) in enumerate(self.contents)]
        self.deleted = []
        self.downloads = []
        self.release_calls = 0
        self.change_release = False
        self.download_error = False
        self.corrupt = False

    def artifacts(self):
        return self.rows

    def release(self, tag):
        self.release_calls += 1
        if self.change_release and self.release_calls > 1:
            return None
        return copy.deepcopy(self.assets)

    def download(self, artifact_id, path):
        self.downloads.append(artifact_id)
        if self.download_error:
            raise RuntimeError("GitHub download failed")
        if self.corrupt:
            path.write_bytes(b"not a ZIP")
            return
        with zipfile.ZipFile(path, "w") as archive:
            for name, data in self.contents:
                archive.writestr(name, data)

    def delete(self, artifact_id):
        self.deleted.append(artifact_id)


class CleanupTest(unittest.TestCase):
    def run_cleanup(self, client, delete=True):
        with patch("sys.stdout", new=io.StringIO()):
            return cleanup.clean(client, delete=delete, now=NOW)

    def test_deletes_only_when_every_member_matches_published_release(self):
        client = Client()
        result = self.run_cleanup(client)
        self.assertEqual([12], client.deleted)
        self.assertEqual("deleted", result[0]["status"])
        self.assertEqual(2, client.release_calls)

    def test_dry_run_verifies_but_never_deletes(self):
        client = Client()
        result = self.run_cleanup(client, delete=False)
        self.assertEqual("would_delete", result[0]["status"])
        self.assertEqual([12], client.downloads)
        self.assertEqual([], client.deleted)

    def test_keeps_an_entire_archive_when_one_member_is_missing(self):
        client = Client()
        client.assets.pop()
        result = self.run_cleanup(client)
        self.assertEqual("retained", result[0]["status"])
        self.assertEqual([], client.deleted)

    def test_same_size_different_content_is_not_a_duplicate(self):
        client = Client()
        client.contents[0] = (client.contents[0][0], b"alteredAPK")
        result = self.run_cleanup(client)
        self.assertIn("mismatch", result[0]["reason"])
        self.assertEqual([], client.deleted)

    def test_missing_digest_wrong_size_and_unfinished_asset_are_retained(self):
        for changes in ({"digest": None}, {"size": 999}, {"state": "new"}):
            with self.subTest(changes=changes):
                client = Client()
                client.assets[0].update(changes)
                self.assertEqual("retained", self.run_cleanup(client)[0]["status"])
                self.assertEqual([], client.deleted)

    def test_missing_or_draft_release_never_downloads_or_deletes(self):
        client = Client()
        client.assets = None
        self.assertEqual("retained", self.run_cleanup(client)[0]["status"])
        self.assertEqual([], client.downloads)
        self.assertEqual([], client.deleted)

    def test_release_replaced_during_download_is_retained(self):
        client = Client()
        client.change_release = True
        result = self.run_cleanup(client)
        self.assertIn("changed", result[0]["reason"])
        self.assertEqual([], client.deleted)

    def test_unrelated_recent_and_expired_artifacts_are_not_downloaded(self):
        for changes in ({"name": "test-report"}, {"name": "waystone-v2.0.0-extra"},
                        {"expired": True}, {"created_at": "2026-10-18T23:00:00Z"}):
            with self.subTest(changes=changes):
                client = Client()
                client.rows[0].update(changes)
                self.assertEqual("retained", self.run_cleanup(client)[0]["status"])
                self.assertEqual([], client.downloads)
                self.assertEqual([], client.deleted)

    def test_all_legacy_release_artifact_names_are_recognized(self):
        for name in ("waystone-v2.0.0", "waystone-ios-v2.0.0", "poptrapper-v2.0.0"):
            with self.subTest(name=name):
                client = Client()
                client.rows[0]["name"] = name
                self.assertEqual("deleted", self.run_cleanup(client)[0]["status"])

    def test_download_and_zip_errors_preserve_artifact_and_report_failure(self):
        for field in ("download_error", "corrupt"):
            with self.subTest(field=field):
                client = Client()
                setattr(client, field, True)
                self.assertEqual("error", self.run_cleanup(client)[0]["status"])
                self.assertEqual([], client.deleted)

    def test_empty_and_ambiguous_archives_are_retained(self):
        for contents in ([], [("same.apk", b"a"), ("same.apk", b"a")]):
            with self.subTest(contents=contents):
                client = Client()
                client.contents = contents
                with patch("warnings.warn"):
                    self.assertEqual("retained", self.run_cleanup(client)[0]["status"])
                self.assertEqual([], client.deleted)

    def test_failure_for_one_artifact_does_not_delete_it_or_block_other_verified_copies(self):
        client = Client()
        client.rows.insert(0, dict(client.rows[0], id=99, created_at="invalid"))
        results = self.run_cleanup(client)
        self.assertEqual(["error", "deleted"], [row["status"] for row in results])
        self.assertEqual([12], client.deleted)


class GitHubClientTest(unittest.TestCase):
    def test_cli_defaults_to_dry_run_and_reports_api_failures_as_nonzero(self):
        client = Client()
        with patch.object(cleanup, "GitHub", return_value=client), \
             patch("sys.argv", ["cleanup-actions-artifacts.py", "--repo", "owner/repo"]), \
             patch("sys.stdout", new=io.StringIO()):
            self.assertEqual(0, cleanup.main())
        self.assertEqual([], client.deleted)
        client.download_error = True
        with patch.object(cleanup, "GitHub", return_value=client), \
             patch("sys.argv", ["cleanup-actions-artifacts.py", "--repo", "owner/repo", "--delete"]), \
             patch("sys.stdout", new=io.StringIO()):
            self.assertEqual(1, cleanup.main())
        self.assertEqual([], client.deleted)

    def test_artifact_inventory_materializes_all_pages_before_mutation(self):
        client = cleanup.GitHub("owner/repo")
        with patch.object(client, "json", side_effect=[
            {"total_count": 3, "artifacts": [{"id": 1}, {"id": 2}]},
            {"total_count": 3, "artifacts": [{"id": 3}]},
        ]) as request:
            self.assertEqual([1, 2, 3], [row["id"] for row in client.artifacts()])
            self.assertEqual("actions/artifacts?per_page=100&page=2", request.call_args.args[0])

    def test_release_assets_are_paginated_and_drafts_are_rejected(self):
        client = cleanup.GitHub("owner/repo")
        with patch.object(client, "json", side_effect=[{"id": 7, "draft": False}, [{}] * 100, [{"id": 101}]]) as request:
            self.assertEqual(101, len(client.release("v2.0.0")))
            self.assertEqual("releases/7/assets?per_page=100&page=2", request.call_args.args[0])
        with patch.object(client, "json", return_value={"id": 7, "draft": True}) as request:
            self.assertIsNone(client.release("v2.0.0"))
            self.assertEqual(1, request.call_count)

    def test_only_a_404_is_treated_as_a_missing_release(self):
        client = cleanup.GitHub("owner/repo")
        with patch.object(cleanup.subprocess, "run", return_value=subprocess.CompletedProcess([], 1, "", "gh: Not Found (HTTP 404)")):
            self.assertIsNone(client.json("releases/tags/v2.0.0", missing_ok=True))
        with patch.object(cleanup.subprocess, "run", return_value=subprocess.CompletedProcess([], 1, "", "gh: Forbidden (HTTP 403)")):
            with self.assertRaises(RuntimeError):
                client.json("releases/tags/v2.0.0", missing_ok=True)

    def test_delete_targets_only_the_actions_artifact_endpoint(self):
        client = cleanup.GitHub("owner/repo")
        with patch.object(cleanup.subprocess, "run") as request:
            client.delete(12)
            self.assertEqual(["gh", "api", "--method", "DELETE", "repos/owner/repo/actions/artifacts/12"], request.call_args.args[0])


if __name__ == "__main__":
    unittest.main()
