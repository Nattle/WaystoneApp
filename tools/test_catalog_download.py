"""Offline coverage for the GitHub release shapes used by the live catalog."""

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile

import catalog_packs as catalog


def release(tag, *names, prerelease=False):
    return {
        "tag_name": tag,
        "draft": False,
        "prerelease": prerelease,
        "assets": [
            {"name": name, "browser_download_url": "https://example.org/" + name}
            for name in names
        ],
        "zipball_url": "https://example.org/source.zip",
    }


class CatalogDownloadTest(unittest.TestCase):
    def setUp(self):
        self.row = {"repository": "user/repo", "extension": ".zip"}

    def test_commit_pins_are_immutable_and_do_not_need_release_metadata(self):
        commit = "a" * 40
        self.row.update(sourceCommit=commit)
        self.assertEqual(catalog.select(self.row), "aaaaaaaaaaaa-source.zip")
        self.assertEqual(
            self.row["url"], f"https://api.github.com/repos/user/repo/zipball/{commit}"
        )
        self.row.update(extension=".apworld", assetName="game.apworld")
        self.assertEqual(catalog.select(self.row), "game.apworld")
        self.assertEqual(
            self.row["url"],
            f"https://raw.githubusercontent.com/user/repo/{commit}/game.apworld",
        )
        for change in [
            {"sourceCommit": "main"},
            {"releaseTag": "v1"},
            {"assetName": "../game.apworld"},
        ]:
            with self.assertRaises(ValueError):
                catalog.select(self.row | change)

    @patch.object(catalog, "metadata")
    def test_stable_release_prefers_poptracker(self, metadata):
        metadata.return_value = [
            release("preview", "preview.zip", prerelease=True),
            release("stable", "first.zip", "tracker.zip", "PopTracker.ZIP"),
        ]
        self.assertEqual(catalog.select(self.row, True), "PopTracker.ZIP")
        self.assertNotIn("fallback", self.row)

    @patch.object(catalog, "metadata")
    def test_pinned_asset_never_falls_back_to_source(self, metadata):
        self.row.update(releaseTag="pin", assetName="chosen.zip")
        metadata.return_value = release("pin", "different.zip")
        with self.assertRaisesRegex(ValueError, "chosen.zip"):
            catalog.select(self.row, True)
        metadata.assert_called_once_with("repos/user/repo/releases/tags/pin")

    @patch.object(catalog, "metadata")
    def test_shared_repo_uses_older_exact_asset_only_when_requested(self, metadata):
        self.row.update(extension=".apworld", assetName="one.apworld")
        metadata.return_value = [
            release("new", "two.apworld"),
            release("old", "one.apworld"),
        ]
        with self.assertRaisesRegex(ValueError, "one.apworld"):
            catalog.select(self.row)
        self.assertEqual(catalog.select(self.row, True), "one.apworld")
        self.assertIn("new lacks", self.row["fallback"])
        self.assertEqual(self.row["version"], "old")

    @patch.object(catalog, "metadata")
    def test_no_releases_uses_commit_only_when_requested(self, metadata):
        metadata.side_effect = [[], [], [{"sha": "a" * 40}]]
        with self.assertRaisesRegex(ValueError, "No stable release"):
            catalog.select(self.row)
        self.assertEqual(catalog.select(self.row, True), "aaaaaaaaaaaa-source.zip")
        self.assertIn("fallback", self.row)

    def test_changed_asset_preserves_old_file_and_reuses_identical_copy(self):
        with (
            tempfile.TemporaryDirectory() as temp,
            patch.object(catalog, "BUNDLED", Path(temp)),
        ):
            base = Path(temp)
            self.row.update(
                extension=".apworld",
                assetName="game.apworld",
                bundledWorldDirectory="game",
            )
            with ZipFile(base / "game.apworld", "w") as z:
                z.writestr("game/__init__.py", "")
            old = base / "user-repo-game.apworld"
            old.write_bytes(b"old")
            for _ in range(2):
                catalog.download(self.row, base)
                self.assertNotIn("error", self.row)
            self.assertEqual(old.read_bytes(), b"old")
            self.assertEqual(len(list(base.glob("user-repo-*.apworld"))), 2)
