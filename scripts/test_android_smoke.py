"""The smoke harness must not accept stale events or target an implicit adb device."""
import importlib.util
import io
import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
import xml.etree.ElementTree as ET
from unittest.mock import call, patch

spec = importlib.util.spec_from_file_location("android_smoke", Path(__file__).with_name("android-smoke.py"))
smoke = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)


class SmokeHarnessTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.runner = smoke.Smoke(Path("/sdk"), Path(self.temp.name))

    def test_connection_input_waits_for_verified_focused_server(self):
        with patch.object(self.runner, "click") as click, patch.object(smoke.time, "sleep"), \
                patch.object(self.runner, "ui", side_effect=[False, True]) as ui, patch.object(self.runner, "adb") as adb:
            self.runner.replace_field("127.0.0.1", "Server")
        click.assert_called_once_with("Server", scroll=True)
        self.assertEqual(ui.call_args_list, [call("replace", label="Server", value="127.0.0.1")] * 2)
        adb.assert_called_once_with("shell", "input", "keyevent", "4")

    def test_rename_replaces_focused_old_name_and_checks_new_name_before_save(self):
        with patch.object(self.runner, "click") as click, patch.object(self.runner, "ui") as ui, \
                patch.object(self.runner, "adb") as adb, \
                patch.object(self.runner, "wait_visible_text", side_effect=[{}, RuntimeError("wrong name")]) as visible:
            with self.assertRaisesRegex(RuntimeError, "wrong name"):
                self.runner.check_saved_slot_rename()
            ui.assert_called_once_with("replace", value="Smoke slot")
            visible.assert_called_with("Smoke slot", "Save")
            self.assertNotIn(call("Save"), click.call_args_list)
            adb.assert_called_once_with("shell", "input", "keyevent", "4")

    def test_driver_disconnect_and_action_errors_are_fatal(self):
        for reply, reason in [(b"", "disconnected"), (b'{"error":"stale node"}', "stale node")]:
            with self.subTest(reply=reply), patch.object(self.runner, "channel") as channel:
                channel.readline.return_value = reply
                with self.assertRaisesRegex(RuntimeError, reason):
                    self.runner.click("Settings")

    def test_driver_requires_successful_instrumentation_even_with_zero_exit_code(self):
        log = self.runner.report / "driver.log"
        with patch.object(self.runner, "driver") as driver, patch.object(self.runner, "channel"):
            driver.wait.return_value = 0
            log.write_text("FAILURES!!!")
            with self.assertRaisesRegex(RuntimeError, "instrumentation"):
                self.runner.finish_driver()
            log.write_text("OK (1 test)")
            self.runner.finish_driver()

    def test_adb_requires_explicit_owned_serial(self):
        with self.assertRaisesRegex(RuntimeError, "serial"):
            self.runner.adb("devices")
        self.runner.serial = "emulator-5558"
        with patch.object(smoke, "command", return_value=b"ok") as cmd:
            self.runner.adb("shell", "am", "force-stop", "example.app")
        self.assertEqual(cmd.call_args.args[0], [Path("/sdk/platform-tools/adb"), "-s",
                                               "emulator-5558", "shell", "am", "force-stop", "example.app"])

    def test_private_adb_server_is_used_for_owned_device_and_cleanup(self):
        self.runner.serial = "emulator-5600"
        self.runner.adb_server_port = 59001
        with patch.object(smoke, "command", return_value=b"ok") as cmd:
            self.runner.adb("shell", "pm", "path", "example.app")
            logcat = self.runner.adb_command("logcat", "-v", "threadtime")
            self.runner.close()
        self.assertEqual(logcat, [Path("/sdk/platform-tools/adb"), "-P", "59001", "-s",
                                  "emulator-5600", "logcat", "-v", "threadtime"])
        self.assertEqual(cmd.call_args_list[0].args[0],
                         [Path("/sdk/platform-tools/adb"), "-P", "59001", "-s", "emulator-5600",
                          "shell", "pm", "path", "example.app"])
        self.assertEqual(cmd.call_args_list[1].args[0],
                         [Path("/sdk/platform-tools/adb"), "-P", "59001", "kill-server"])

    def test_concurrent_boot_reserves_distinct_ports_before_emulators_bind(self):
        folder = Path(self.temp.name)
        other = smoke.Smoke(Path("/sdk"), folder)
        self.addCleanup(other.close)
        self.addCleanup(self.runner.close)
        with patch.object(smoke, "command", return_value=b"emulator-5600 device"), \
             patch.object(smoke.socket, "socket"):
            self.assertEqual(self.runner.reserve_emulator_port(folder), 5602)
            self.assertEqual(other.reserve_emulator_port(folder), 5604)
            self.runner.close()
            self.assertEqual(self.runner.reserve_emulator_port(folder), 5602)

    def test_old_success_cannot_satisfy_new_action(self):
        event = {"version": 1, "event": "runtime", "state": {"panel": "Map"}}
        self.runner.events.append(event)
        mark = self.runner.mark()
        with self.assertRaisesRegex(RuntimeError, "Timed out"):
            self.runner.wait("runtime", since=mark, timeout=0.01, panel="Map")
        self.runner.events.append(event)
        self.assertEqual(self.runner.wait("runtime", since=mark, panel="Map"), event)

    def test_catalog_search_handles_restored_details_and_requires_a_new_selection(self):
        fresh = {"event": "catalog_source", "state": {
            "source": smoke.SOURCE, "cached": True, "downloaded": True,
        }}

        def clicked(label=None, **kwargs):
            if label == "New slot":
                self.runner.events.extend([
                    {"event": "workspace", "state": {"screen": "Tracker", "loading": False}},
                    {"event": "catalog", "state": {"selection": selected, "loading": False}},
                    dict(fresh),
                ])
            elif label == "All games":
                self.runner.events.append({"event": "catalog", "state": {"selection": False, "loading": False}})
            elif label == smoke.GAME:
                self.runner.events.append(fresh)

        for selected in (False, True):
            with self.subTest(selected=selected), patch.object(self.runner, "replace_field") as replace, \
                    patch.object(self.runner, "click", side_effect=clicked) as click:
                self.assertIs(self.runner.select_fixture(cached=True, downloaded=True), fresh)
                details = [call("All games")] if selected else []
                self.assertEqual(click.call_args_list, [
                    call("New slot", scroll=True), *details, call(smoke.GAME),
                ])
                replace.assert_called_once_with(smoke.GAME)

    def test_upgrade_requires_two_independent_cold_starts(self):
        def launched():
            self.runner.events.append({"event": "workspace", "state": {
                "screen": "SavedSlots", "ready": True, "loading": False, "savedSlots": count,
                "themeMode": "Dark", "downloadedPackages": 1, "onboarding": False,
            }})

        count = 1
        self.runner.package = "example.app"
        with patch.object(self.runner, "adb") as adb, patch.object(self.runner, "upgrade") as upgrade, \
             patch.object(self.runner, "launch", side_effect=launched):
            restored = self.runner.restart_saved_slot()
            self.assertEqual(restored["state"]["savedSlots"], 1)
            adb.assert_called_once_with("shell", "am", "force-stop", self.runner.package)
            count = 0
            with self.assertRaisesRegex(RuntimeError, "after APK upgrade, observed 0"):
                self.runner.restart_saved_slot(Path("new.apk"))
            upgrade.assert_called_once_with(Path("new.apk"))

    def test_missing_baseline_slot_stops_before_installing_candidate(self):
        runner = self.runner
        with patch.object(runner, "complete_onboarding"), patch.object(runner, "click"), \
             patch.object(runner, "select_fixture", return_value={"state": {"cached": False, "downloaded": False}}), \
             patch.object(runner, "wait", return_value={"state": {"savedSlots": 0}}), \
             patch.object(runner, "exit_runtime") as leave, patch.object(runner, "launch"), \
             patch.object(runner, "adb"), patch.object(runner, "upgrade") as upgrade:
            def download(label, **kwargs):
                if label == "Download PopTracker pack":
                    runner.events.append({"event": "workspace", "state": {"loading": True}})

            runner.click.side_effect = download
            with self.assertRaisesRegex(RuntimeError, "after APK restart, observed 0"):
                runner.run_flows(upgrade_apk=Path("new.apk"))
            leave.assert_called_once()
            upgrade.assert_not_called()

    def test_tracker_anr_invalidates_smoke_evidence(self):
        self.runner.package = "dev.nattle.waystone"
        self.runner.logcat = SimpleNamespace(stdout=io.StringIO(
            "ActivityManager: ANR in other.package\nActivityManager: ANR in dev.nattle.waystone\n"))
        self.runner.read_logs()
        self.assertEqual(self.runner.fatals, ["ActivityManager: ANR in dev.nattle.waystone"])

    def test_crash_overrides_matching_success(self):
        self.runner.events.append({"event": "workspace", "state": {"ready": True}})
        self.runner.fatals.append("FATAL EXCEPTION: main")
        with self.assertRaisesRegex(RuntimeError, "FATAL EXCEPTION"):
            self.runner.wait("workspace", ready=True)

    def test_visible_text_requires_enabled_nonempty_bounds(self):
        tree = ET.fromstring('''<hierarchy>
            <node text="Privacy Policy" enabled="false" bounds="[0,0][100,40]"/>
            <node text="Privacy Policy" enabled="true" bounds="[0,0][0,0]"/>
            <node text="About Waystone" enabled="true" bounds="[0,0][100,40]"/>
        </hierarchy>''')
        with patch.object(self.runner, "tree", return_value=tree):
            with self.assertRaisesRegex(RuntimeError, "visible UI text"):
                self.runner.wait_visible_text("Privacy Policy", timeout=0.01)
            self.assertEqual(self.runner.wait_visible_text("About Waystone"),
                             {"visibleText": ["About Waystone"]})

    def test_visible_text_waits_for_rotation_and_hidden_controls(self):
        children = '<node text="Items" enabled="true" bounds="[0,0][100,40]"/>'
        old = ET.fromstring(f'<hierarchy rotation="0">{children}</hierarchy>')
        overlay = ET.fromstring(
            f'<hierarchy rotation="1">{children}'
            '<node text="Map" enabled="false" bounds="[0,50][100,90]"/></hierarchy>')
        ready = ET.fromstring(f'<hierarchy rotation="1">{children}</hierarchy>')
        with patch.object(self.runner, "tree", side_effect=[old, overlay, ready]), \
             patch.object(smoke.time, "sleep"):
            self.assertEqual(
                self.runner.wait_visible_text("Items", absent=("Map",), rotation=1),
                {"visibleText": ["Items"], "absentText": ["Map"], "rotation": 1},
            )

    def test_reinstalled_apk_invalidates_otherwise_successful_run(self):
        self.runner.installed_apk_path = b"package:/data/app/original/base.apk"
        self.runner.events.append({"event": "workspace", "state": {"ready": True}})
        with patch.object(self.runner, "adb", return_value=b"package:/data/app/replaced/base.apk"):
            with self.assertRaisesRegex(RuntimeError, "external install"):
                self.runner.wait("workspace", ready=True)

    def test_navigation_label_wins_over_same_named_pack_heading(self):
        tree = ET.fromstring("""<hierarchy>
            <node text="Settings" enabled="true" bounds="[0,50][100,70]"/>
            <node content-desc="Settings" enabled="true" bounds="[200,800][300,900]"/>
        </hierarchy>""")
        self.assertEqual(smoke.tap_point(tree, "Settings"), (250, 850))
        with patch.object(self.runner, "ui", return_value=True) as ui:
            self.runner.click("Settings")
        ui.assert_called_once_with("click", label="Settings", editable=False, prefix=False)

    def test_already_selected_directory_uses_fresh_items_state_without_no_op_event(self):
        event = {"event": "item_presentation", "state": {
            "pageSelectors": 5, "visiblePageGroups": 1, "cardItems": 144, "gridCells": 8}}
        with patch.object(self.runner, "mark", return_value=7), \
             patch.object(self.runner, "select_fixture"), \
             patch.object(self.runner, "click_action_below_heading"), \
             patch.object(self.runner, "click") as click, \
             patch.object(self.runner, "wait", return_value=event) as wait, \
             patch.object(self.runner, "adb", return_value=b"screenshot"), \
             patch.object(self.runner, "exit_runtime") as exit_runtime:
            self.runner.run_layout_regressions(saved_slots=0, case="celeste")
        wait.assert_any_call("item_presentation", since=7, timeout=90)
        self.assertFalse(any(c.args == ("Logic Directory",) for c in click.call_args_list))
        click.assert_any_call("Prologue", scroll=True)
        self.assertEqual(exit_runtime.call_count, 2)
        exit_runtime.assert_called_with(saved_slots=1)

    def test_variant_locator_accepts_pack_authored_parenthetical_note(self):
        tree = ET.fromstring("""<hierarchy>
            <node text="Map Tracker" enabled="true" bounds="[0,0][100,40]"/>
            <node text="Map Tracker with Logic Directory (1080p screen minimum)"
                  enabled="true" bounds="[0,50][100,90]"/>
        </hierarchy>""")
        self.assertEqual(smoke.tap_point(tree, "Map Tracker with Logic Directory", prefix=True), (50, 70))
        with patch.object(self.runner, "ui", return_value=True) as ui:
            self.runner.click("Map Tracker with Logic Directory", prefix=True)
        ui.assert_called_once_with("click", label="Map Tracker with Logic Directory", editable=False, prefix=True)

    def test_download_action_uses_requested_source_heading(self):
        tree = ET.fromstring("""<hierarchy>
            <node text="Download" enabled="true" bounds="[0,0][100,40]"/>
            <node text="Requested source" bounds="[0,50][100,70]"/>
            <node text="Download" enabled="false" bounds="[0,75][100,90]"/>
            <node text="Download" enabled="true" bounds="[0,100][100,140]"/>
            <node text="Download" enabled="true" bounds="[0,200][100,240]"/>
        </hierarchy>""")
        self.assertEqual(smoke.action_below_heading(tree, "Requested source", "Download"),
                         (0, 100, 100, 140))
        self.assertIsNone(smoke.action_below_heading(tree, "Missing source", "Download"))

    def test_canvas_requires_images_from_current_presentation(self):
        state = {"canvasCells": 13, "canvasImagesReady": False}
        self.runner.events.append({"event": "item_presentation", "state": state})
        with self.assertRaisesRegex(RuntimeError, "Timed out"):
            self.runner.wait("item_presentation", timeout=0.01, canvasCells=13, canvasImagesReady=True)
        ready = {"event": "item_presentation", "state": dict(state, canvasImagesReady=True)}
        self.runner.events.append(ready)
        self.assertEqual(self.runner.wait("item_presentation", canvasCells=13, canvasImagesReady=True), ready)

    def test_log_reader_preserves_typed_state_and_rejects_malformed_records(self):
        record = {"version": 1, "event": "catalog_source", "state": {"cached": False, "count": 1}}
        lines = "unrelated log\nI WaystoneUi: WAYSTONE_UI " + json.dumps(record) + "\n"
        lines += 'WAYSTONE_UI {"version":2}\nWAYSTONE_UI []\nFATAL EXCEPTION: main\n'
        self.runner.logcat = SimpleNamespace(stdout=io.StringIO(lines))
        self.runner.read_logs()
        self.assertEqual(self.runner.events, [record])
        self.assertEqual(len(self.runner.fatals), 2)
        self.assertIn("Malformed UI event", self.runner.fatals[0])
        self.assertIn("FATAL EXCEPTION", self.runner.fatals[1])



class UpgradeHarnessTest(unittest.TestCase):
    def test_owned_upgrade_preserves_data_and_refreshes_apk_guard(self):
        with tempfile.TemporaryDirectory() as directory:
            sdk = Path(directory)
            aapt = sdk / "build-tools/37/aapt"
            aapt.parent.mkdir(parents=True)
            aapt.touch()
            runner = smoke.Smoke(sdk, sdk)
            runner.package = "example.app"
            runner.installed_apk_path = b"package:/old/base.apk"
            badging = (b"package: name='example.app' versionCode='2' versionName='1.0.1'\n"
                       b"launchable-activity: name='example.Main'")
            with patch.object(smoke, "command", return_value=badging), \
                 patch.object(runner, "assert_apk_unchanged"), \
                 patch.object(runner, "adb", return_value=b"package:/new/base.apk") as adb:
                runner.upgrade(Path("candidate.apk"))
            self.assertEqual(runner.installed_apk_path, b"package:/new/base.apk")
            self.assertEqual((runner.version_name, runner.version_code), ("1.0.1", "2"))
            self.assertEqual([c.args[:2] for c in adb.call_args_list],
                             [("shell", "am"), ("install", "-r"), ("shell", "pm")])
            self.assertEqual(adb.call_args_list[1].args, ("install", "-r", "-g", Path("candidate.apk")))

    def test_mismatched_upgrade_package_fails_before_mutating_device(self):
        with tempfile.TemporaryDirectory() as directory:
            sdk = Path(directory)
            aapt = sdk / "build-tools/37/aapt"
            aapt.parent.mkdir(parents=True)
            aapt.touch()
            runner = smoke.Smoke(sdk, sdk)
            runner.package = "example.app"
            with patch.object(smoke, "command", return_value=b"package: name='different.app'"), \
                 patch.object(runner, "adb") as adb:
                with self.assertRaisesRegex(RuntimeError, "application ID"):
                    runner.upgrade(Path("candidate.apk"))
            adb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
