"""Offline checks for Waystone's archive import report."""

import importlib.util
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "catalog_runner", Path(__file__).with_name("test-catalog-packs.py")
)
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class CatalogReportTest(unittest.TestCase):
    def test_each_archive_requires_one_waystone_import(self):
        rows = [
            {"gameName": "Station", "repository": "org/pack", "file": "station.zip"},
            {"gameName": "Tower", "repository": "org/world", "file": "tower.apworld"},
        ]
        with tempfile.TemporaryDirectory() as directory:
            runner.OUTPUT = Path(directory)
            results = runner.OUTPUT / "checks.tsv"
            errors = runner.OUTPUT / "errors.tsv"
            results.write_text("station.zip\timport\t\ntower.apworld\timport\t\n")
            self.assertFalse(runner.report(rows, results))

            results.write_text("station.zip\timport\tTracker lost the imported package\n")
            self.assertTrue(runner.report(rows, results))
            report = errors.read_text()
            self.assertIn("station.zip\timport\tTracker lost the imported package", report)
            self.assertIn("tower.apworld\timport\tImport did not complete", report)
