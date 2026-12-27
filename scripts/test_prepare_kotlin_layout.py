import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location(
    "prepare_kotlin_layout", Path(__file__).with_name("prepare-kotlin-layout.py")
)
layout = importlib.util.module_from_spec(spec)
spec.loader.exec_module(layout)


class LayoutMirrorTest(unittest.TestCase):
    def test_updates_and_deletions_preserve_unchanged_file_timestamps(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "source"
            source.mkdir()
            (source / "keep.kt").write_text("original")
            (source / "remove.kt").write_text("removed")
            output = root / "output"
            layout.mirror(source, output)
            timestamp = (output / "keep.kt").stat().st_mtime_ns
            (source / "remove.kt").unlink()
            layout.mirror(source, output)
            self.assertFalse((output / "remove.kt").exists())
            self.assertEqual(timestamp, (output / "keep.kt").stat().st_mtime_ns)
            (source / "keep.kt").write_text("updated")
            layout.mirror(source, output)
            self.assertEqual("updated", (output / "keep.kt").read_text())

    def test_mirror_never_writes_through_an_old_symlink(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "source"
            source.mkdir()
            (source / "file.kt").write_text("new")
            unrelated = root / "unrelated"
            unrelated.mkdir()
            (unrelated / "file.kt").write_text("untouched")
            output = root / "output"
            output.symlink_to(unrelated, target_is_directory=True)
            layout.mirror(source, output)
            self.assertEqual("untouched", (unrelated / "file.kt").read_text())
            self.assertEqual("new", (output / "file.kt").read_text())
            self.assertFalse(output.is_symlink())

    def test_file_directory_changes_do_not_leave_stale_sources(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "source"
            source.mkdir()
            (source / "entry").write_text("old file")
            output = root / "output"
            layout.mirror(source, output)
            (source / "entry").unlink()
            (source / "entry").mkdir()
            (source / "entry/new.kt").write_text("new source")
            layout.mirror(source, output)
            self.assertTrue((output / "entry/new.kt").is_file())
            (source / "entry/new.kt").unlink()
            (source / "entry").rmdir()
            (source / "entry").write_text("file again")
            layout.mirror(source, output)
            self.assertEqual("file again", (output / "entry").read_text())

    def test_desktop_commands_do_not_invoke_android_gradle_tasks(self):
        with patch.object(layout.subprocess, "run") as run:
            for arguments in [
                ["build", "-m", "desktopApp"],
                ["build", "--platform=jvm"],
                ["build", "-p", "iosArm64"],
                ["build", "--help"],
                ["show", "modules"],
                ["do", "packageDesktop", "-m", "desktopApp"],
            ]:
                layout.prepare_android_app(arguments)
                if "iosArm64" not in arguments:
                    layout.prepare_ios_runtime(arguments)
            run.assert_not_called()

    def test_preparation_retires_local_ios_bindings(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            mirrors = root / "kotlin-build"
            shared = mirrors / "shared"
            for name in ("cinterop@iosArm64", "cinterop@iosSimulatorArm64"):
                (shared / name).mkdir(parents=True)
                (shared / name / "obsolete.def").write_text("old binding")
            (shared / "cinterop@ios").symlink_to(root, target_is_directory=True)
            (shared / "module.yaml").write_text("keep")
            with patch.object(layout, "ROOT", root), patch.object(layout, "ADAPTERS", mirrors):
                layout.prepare()
            self.assertEqual([], list(shared.glob("cinterop@*")))
            self.assertEqual("keep", (shared / "module.yaml").read_text())

    def test_ios_preparation_stages_the_pinned_release(self):
        with patch.object(layout.subprocess, "run") as run:
            layout.prepare_ios_runtime(["build", "-m", "shared", "-p", "iosSimulatorArm64"])
            arguments = run.call_args.args[0]
            self.assertEqual([":shared:stageIosTrackerPayload"], arguments[1:])

    def test_generated_resources_survive_desktop_only_preparation(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "source"
            (source / "values").mkdir(parents=True)
            output = root / "output"
            (output / "values").mkdir(parents=True)
            (output / "values/generated.xml").write_text("generated")
            (output / "values/deleted.xml").write_text("old source")
            layout.mirror(source, output, keep=("values/generated.xml",))
            self.assertTrue((output / "values/generated.xml").exists())
            self.assertFalse((output / "values/deleted.xml").exists())


if __name__ == "__main__":
    unittest.main()
