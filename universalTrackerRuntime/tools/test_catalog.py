"""Consumer contracts for the actual release, independent of a sibling checkout."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

from stage_catalog import ARCHIPELAGO, extract_modules, package_worlds

ROOT = Path(__file__).resolve().parents[2]
LOCK = json.loads((ROOT / "gradle/packsanity.lock.json").read_text())
AAR = Path(os.environ["PACKSANITY_AAR"])


class CatalogTest(unittest.TestCase):
    def test_interpreter_matches_packsanity(self):
        self.assertEqual(LOCK["cpythonVersion"], ".".join(map(str, sys.version_info[:3])))

    def test_released_adapter_generates_and_replays_a_world(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp)
            extract_modules(AAR, LOCK["runtimeId"], output)
            for name in ("Archipelago-MIT.txt", "CPython-PSF-2.txt", "PyYAML-MIT.txt",
                         "schema-MIT.txt", "pathspec-MPL-2.txt", "typing-extensions-PSF-2.txt",
                         "UniversalTracker-MIT.txt", "packaging/LICENSE.BSD"):
                self.assertTrue((output / "notices" / name).read_text().strip(), name)
            with zipfile.ZipFile(output / "probe.apworld", "w") as archive:
                archive.writestr("probe/__init__.py", """
from BaseClasses import Region
from worlds.AutoWorld import World

class Probe(World):
    game = "Catalog Probe"
    ut_can_gen_without_yaml = True
    item_name_to_id = {}
    location_name_to_id = {"Station": 3001}
    def generate_early(self):
        from worlds.tracker import UT_VERSION_TUPLE
        assert tuple(UT_VERSION_TUPLE) >= (0, 3, 10)
        self.enabled = self.multiworld.re_gen_passthrough[self.game]["enabled"]
    def create_regions(self):
        region = Region("Menu", self.player, self.multiworld)
        if self.enabled:
            region.add_locations(self.location_name_to_id)
        self.multiworld.regions.append(region)
""")
            subprocess.run([sys.executable, "-I", "-B", "-S", "-c", """
import sys
sys.path.insert(0, sys.argv[1])
from packsanity_ut_adapter import MobileUniversalTracker
tracker = MobileUniversalTracker()
tracker.load_world(sys.argv[2], "probe")
state = tracker.initialize("Catalog Probe", 1, "Player", {"enabled": True})
assert [(row["id"], row["checked"]) for row in state["locations"]] == [(3001, False)]
state = tracker.update([], {3001}, set())
assert [(row["id"], row["checked"]) for row in state["locations"]] == [(3001, True)]
""", temp, str(output / "probe.apworld")], check=True)

    def test_rejects_mismatched_runtime(self):
        with tempfile.TemporaryDirectory() as temp, self.assertRaisesRegex(ValueError, "runtime ID"):
            extract_modules(AAR, "obsolete", Path(temp))

    def test_catalog_uses_locked_source_and_portable_package_name(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            repo = root / "source"
            package = repo / "worlds/example"
            package.mkdir(parents=True)
            init = package / "__init__.py"
            init.write_text("original")
            (package / "generated.pyc").write_bytes(b"ignored")
            subprocess.run(["git", "init", "-q", repo], check=True)
            subprocess.run(["git", "-C", repo, "add", "-f", "worlds"], check=True)
            subprocess.run(["git", "-C", repo, "-c", "user.name=Test", "-c", "user.email=test@example.org",
                            "commit", "-qm", "fixture", "--no-gpg-sign"], check=True)
            pin = subprocess.check_output(["git", "-C", repo, "rev-parse", "HEAD"], text=True).strip()
            init.write_text("modified")
            records = [{"githubUrl": ARCHIPELAGO, "bundledWorldDirectory": "example", "assetName": "alias.apworld"}]
            package_worlds(repo, pin, records, root)
            with zipfile.ZipFile(root / "bundled-apworlds/alias.apworld") as archive:
                self.assertEqual(["alias/__init__.py"], archive.namelist())
                self.assertEqual(b"original", archive.read("alias/__init__.py"))
