#!/usr/bin/env python3
"""Small real-APK smoke run. Always owns a fresh emulator; never uses existing devices."""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import platform
import re
import socket
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import uuid
import xml.etree.ElementTree as ET

from smoke_pack import CLOCK_PACK, OFFLINE_PACK, build_smoke_pack

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "WAYSTONE_UI "
# Public catalog fixture, not production special casing. Real downloads are intentional.
GAME = "Pseudoregalia"
SOURCE = "highrow623/pseudoregalia_brooty"
RENAMED_SLOT = "Smoke slot"


def command(args, *, timeout=60, **kwargs):
    result = subprocess.run([str(x) for x in args], stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, timeout=timeout, **kwargs)
    if result.returncode:
        raise RuntimeError(f"Command failed: {' '.join(map(str, args))}\n"
                           + result.stdout.decode(errors="replace")[-4000:])
    return result.stdout


def parse_event(line):
    if PREFIX not in line:
        return None
    record = json.loads(line.split(PREFIX, 1)[1])
    if not isinstance(record, dict):
        raise ValueError("UI record must be an object")
    if record.get("version") != 1:
        return None
    if not isinstance(record.get("event"), str) or not isinstance(record.get("state"), dict):
        raise ValueError("UI record requires event and state")
    return record


def action_below_heading(tree, heading, action):
    def bounds(node):
        value = tuple(map(int, re.findall(r"-?\d+", node.get("bounds", ""))))
        return value if len(value) == 4 and value[2] > value[0] and value[3] > value[1] else None

    anchors = [bounds(n) for n in tree.iter("node") if n.get("text") == heading]
    anchors = [b for b in anchors if b]
    if not anchors:
        return None
    bottom = anchors[0][3]
    actions = [bounds(n) for n in tree.iter("node") if n.get("enabled") == "true" and
               action in (n.get("text"), n.get("content-desc"))]
    return min((b for b in actions if b and b[1] >= bottom), key=lambda b: b[1], default=None)


def tap_point(tree, label=None, *, editable=False, prefix=False):
    nodes = [n for n in tree.iter("node") if n.get("enabled") == "true" and
             ((editable and "EditText" in n.get("class", "")) or
              (label is not None and "EditText" not in n.get("class", "") and
               any(t == label or (prefix and t and t.startswith(label))
                   for t in (n.get("text"), n.get("content-desc")))))]
    # Navigation icons have accessible labels; prefer them over same-named pack headings.
    nodes.sort(key=lambda node: node.get("content-desc") != label)
    for node in nodes:
        bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            return (bounds[0]+bounds[2])//2, (bounds[1]+bounds[3])//2
    return None


class Smoke:
    def __init__(self, sdk, report):
        self.sdk, self.report = sdk, report
        self.adb_path = sdk / "platform-tools/adb"
        self.serial = None
        self.adb_server_port = None
        self.port_lock = None
        self.driver = self.channel = None
        self.emulator = self.logcat = None
        self.events, self.fatals, self.checks = [], [], []
        self.lock = threading.Lock()
        self.started = time.monotonic()
        self.package = self.activity = None
        self.installed_apk_path = None
        self.next_apk_check = 0

    def adb_command(self, *args):
        if self.serial is None:
            raise RuntimeError("adb requires this run's emulator serial")
        server = ["-P", str(self.adb_server_port)] if self.adb_server_port else []
        return [self.adb_path, *server, "-s", self.serial, *args]

    def adb(self, *args, **kwargs):
        return command(self.adb_command(*args), **kwargs)

    def reserve_emulator_port(self, directory):
        devices = command([self.adb_path, "devices"]).decode()
        for candidate in range(5600, 5682, 2):
            if f"emulator-{candidate}" in devices:
                continue
            # Another smoke process may have selected this pair but not yet
            # bound the emulator sockets. Hold its lease through shutdown.
            lease = (directory / f"waystone-smoke-{candidate}.lock").open("a")
            sockets = []
            try:
                fcntl.flock(lease, fcntl.LOCK_EX | fcntl.LOCK_NB)
                for number in (candidate, candidate + 1):
                    sock = socket.socket()
                    sockets.append(sock)
                    sock.bind(("127.0.0.1", number))
                self.port_lock = lease
                return candidate
            except OSError:
                pass
            finally:
                if self.port_lock is not lease:
                    lease.close()
                for sock in sockets:
                    sock.close()
        raise RuntimeError("No free emulator port")

    def boot(self, avd_home, image):
        # Recent emulators enforce a 6 GiB minimum userdata disk, plus 20% free-space headroom.
        if shutil.disk_usage(avd_home).free < 8 * 1024**3:
            raise RuntimeError("Emulator needs at least 8 GiB free on the temporary-directory volume")
        manager = self.sdk / "cmdline-tools/latest/bin/avdmanager"
        name = "waystone-smoke-" + uuid.uuid4().hex[:8]
        env = dict(os.environ, ANDROID_AVD_HOME=str(avd_home))
        command([manager, "create", "avd", "-n", name, "-k", image,
                 "-d", "pixel_7", "-p", avd_home / f"{name}.avd"],
                input=b"no\n", env=env, timeout=120)
        # Replace avdmanager's 10 GiB default with the emulator's supported 6 GiB minimum.
        config = avd_home / f"{name}.avd/config.ini"
        config.write_text(re.sub(r"(?m)^disk\.dataPartition\.size\s*=.*\n?",
                                 "", config.read_text()) + "\ndisk.dataPartition.size=6G\n")
        port = self.reserve_emulator_port(avd_home.parent)
        self.serial = f"emulator-{port}"
        # A separate server prevents other Gradle installs from finding this emulator.
        # Disable scanning and USB discovery so it never claims an existing device.
        with socket.socket() as server_socket:
            server_socket.bind(("127.0.0.1", 0))
            self.adb_server_port = server_socket.getsockname()[1]
        env.update(ANDROID_ADB_SERVER_PORT=str(self.adb_server_port),
                   ADB_LOCAL_TRANSPORT_MAX_PORT="0")
        command([self.adb_path, "-P", str(self.adb_server_port), "--one-device", self.serial,
                 "start-server"], env=env)
        self.emulator_output = (self.report / "emulator.log").open("wb")
        self.emulator = subprocess.Popen(
            [str(self.sdk / "emulator/emulator"), "-avd", name, "-port", str(port),
             "-no-window", "-no-audio", "-no-snapshot", "-gpu", "swiftshader_indirect",
             "-memory", "2048", "-partition-size", "2048"],
            env=env, stdout=self.emulator_output, stderr=subprocess.STDOUT)
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            if self.emulator.poll() is not None:
                raise RuntimeError("Emulator stopped; see emulator.log")
            try:
                if self.adb("shell", "getprop", "sys.boot_completed", timeout=5).strip() == b"1":
                    break
            except (RuntimeError, subprocess.TimeoutExpired):
                pass
            time.sleep(1)
        else:
            raise RuntimeError("Emulator boot timed out")
        for setting in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            self.adb("shell", "settings", "put", "global", setting, "0")
        self.adb("shell", "input", "keyevent", "82")
        self.device_api = self.adb("shell", "getprop", "ro.build.version.sdk").decode().strip()

    def install(self, apk):
        aapts = sorted((self.sdk / "build-tools").glob("*/aapt"))
        if not aapts:
            raise RuntimeError("Android SDK build-tools/aapt is required")
        badging = command([aapts[-1], "dump", "badging", apk]).decode()
        self.package = re.search(r"package: name='([^']+)'", badging).group(1)
        self.read_version(badging)
        self.activity = re.search(r"launchable-activity: name='([^']+)'", badging).group(1)
        self.adb("install", "-g", apk, timeout=180)
        self.installed_apk_path = self.adb("shell", "pm", "path", self.package).strip()
        self.adb("logcat", "-c")
        self.logcat = subprocess.Popen(
            [str(x) for x in self.adb_command("logcat", "-v", "threadtime",
                                             "WaystoneUi:I", "AndroidRuntime:E", "ActivityManager:E", "libc:F", "DEBUG:F", "*:S")],
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
        self.reader = threading.Thread(target=self.read_logs, daemon=True)
        self.reader.start()
        self.launch()

    def read_version(self, badging):
        package_line = re.search(r"(?m)^package:.*$", badging).group()
        self.version_name = re.search(r"versionName='([^']+)'", package_line).group(1)
        self.version_code = re.search(r"versionCode='([^']+)'", package_line).group(1)

    def upgrade(self, apk):
        # Explicit owned update: no uninstall, data clear, downgrade or signature bypass.
        aapt = sorted((self.sdk / "build-tools").glob("*/aapt"))[-1]
        badging = command([aapt, "dump", "badging", apk]).decode()
        package = re.search(r"package: name='([^']+)'", badging).group(1)
        if package != self.package:
            raise RuntimeError("Upgrade APK application ID must match the installed APK")
        self.assert_apk_unchanged()
        self.adb("shell", "am", "force-stop", self.package)
        self.adb("install", "-r", "-g", apk, timeout=180)
        self.installed_apk_path = self.adb("shell", "pm", "path", self.package).strip()
        self.activity = re.search(r"launchable-activity: name='([^']+)'", badging).group(1)
        self.read_version(badging)

    def read_logs(self):
        with (self.report / "logcat.log").open("w") as output:
            for line in self.logcat.stdout:
                output.write(line)
                output.flush()
                with self.lock:
                    if ("FATAL EXCEPTION" in line or "Fatal signal" in line or
                            (self.package and f"ANR in {self.package}" in line)):
                        self.fatals.append(line.strip())
                    if PREFIX in line:
                        try:
                            record = parse_event(line)
                            if record is not None:
                                self.events.append(record)
                        except ValueError:
                            self.fatals.append("Malformed UI event: " + line.strip())

    def launch(self):
        self.adb("shell", "am", "start", "-W", "-n", f"{self.package}/{self.activity}")

    def mark(self):
        with self.lock:
            return len(self.events)

    def assert_apk_unchanged(self):
        if self.installed_apk_path is None or time.monotonic() < self.next_apk_check:
            return
        self.next_apk_check = time.monotonic() + 5
        if self.adb("shell", "pm", "path", self.package).strip() != self.installed_apk_path:
            raise RuntimeError("APK was replaced on the owned emulator by an external install; run invalidated")

    def wait(self, event, since=0, timeout=45, **state):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.assert_apk_unchanged()
            with self.lock:
                if self.fatals:
                    raise RuntimeError(self.fatals[0])
                matches = [record for record in self.events[since:]
                           if record["event"] == event and
                           all(record["state"].get(k) == v for k, v in state.items())]
            if matches:
                return matches[-1]
            time.sleep(0.2)
        with self.lock:
            last = next((e["state"] for e in reversed(self.events[since:]) if e["event"] == event), None)
        observed = {k: last.get(k) for k in state} if last is not None else None
        raise RuntimeError(f"Timed out waiting for {event} {state}; last observed {observed}; see logcat.log")

    def check(self, name, evidence):
        elapsed = round(time.monotonic() - self.started, 1)
        self.checks.append({"name": name, "elapsedSeconds": elapsed, "evidence": evidence})
        print(f"PASS {name} [{self.report.name} · {elapsed}s]", flush=True)

    def start_driver(self):
        artifacts = ROOT / "smokeDriver/build/outputs/apk"
        for apk in ("debug/smokeDriver-debug.apk", "androidTest/debug/smokeDriver-debug-androidTest.apk"):
            self.adb("install", "-t", artifacts / apk)
        name = "waystone-" + uuid.uuid4().hex
        port = int(self.adb("forward", "tcp:0", "localabstract:" + name))
        args = self.adb_command("shell", "am", "instrument", "-w", "-e", "socket", name,
                                "dev.nattle.smoke.test/androidx.test.runner.AndroidJUnitRunner")
        with (self.report / "driver.log").open("wb") as log:
            self.driver = subprocess.Popen(args, stdout=log, stderr=subprocess.STDOUT)
        deadline = time.monotonic() + 30
        while self.driver.poll() is None and time.monotonic() < deadline:
            try:
                with socket.create_connection(("127.0.0.1", port), timeout=15) as sock:
                    channel = sock.makefile("rwb")
                    if channel.readline() == b"ready\n":
                        self.channel = channel
                        return
                    channel.close()
            except ConnectionError:
                pass
            time.sleep(0.2)
        raise RuntimeError("AndroidX UI Automator did not start; see driver.log")

    def finish_driver(self):
        self.channel.close()
        if self.driver.wait(timeout=15) or "OK (1 test)" not in (self.report / "driver.log").read_text():
            raise RuntimeError("AndroidX instrumentation did not finish successfully; see driver.log")

    def ui(self, action, **args):
        request = json.dumps(dict(action=action, **args))
        self.channel.write(request.encode() + b"\n")
        self.channel.flush()
        line = self.channel.readline()
        if not line:
            raise RuntimeError("AndroidX UI Automator disconnected; see driver.log")
        reply = json.loads(line)
        if "error" in reply:
            raise RuntimeError(f"AndroidX {action} failed: {reply['error']}")
        return reply["result"]

    def tree(self):
        data = self.ui("tree")
        (self.report / "last-ui.xml").write_text(data)
        return ET.fromstring(data)

    def click(self, label=None, *, editable=False, scroll=False, prefix=False):
        # AndroidX locates live nodes. App-state assertions come from structured logs.
        deadline = time.monotonic() + (90 if scroll else 20)
        swipes = 0
        while time.monotonic() < deadline:
            if self.ui("click", label=label, editable=editable, prefix=prefix):
                return
            if scroll and swipes < 24:
                # Screen dimensions come from the device, not fixed screenshot coordinates.
                size = self.adb("shell", "wm", "size").decode()
                width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
                self.adb("shell", "input", "swipe", str(width//2), str(height*3//4),
                         str(width//2), str(height//3), "350")
                swipes += 1
            time.sleep(0.3)
        raise RuntimeError(f"Action not found: {label or 'search field'}; see last-ui.xml")

    def back(self):
        self.adb("shell", "input", "keyevent", "4")

    def wait_visible_text(self, *labels, timeout=20, absent=(), rotation=None):
        """Verify freshly rendered UI text, including enabled controls, on the owned device."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            self.assert_apk_unchanged()
            with self.lock:
                if self.fatals:
                    raise RuntimeError(self.fatals[0])
            tree = self.tree()
            visible = set()
            enabled = set()
            for node in tree.iter("node"):
                bounds = list(map(int, re.findall(r"-?\d+", node.get("bounds", ""))))
                if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
                    names = set(filter(None, (node.get("text"), node.get("content-desc"))))
                    visible.update(names)
                    if node.get("enabled") == "true":
                        enabled.update(names)
            if (all(label in enabled for label in labels)
                    and not visible.intersection(absent)
                    and (rotation is None or tree.get("rotation") == str(rotation))):
                evidence = {"visibleText": list(labels)}
                if absent:
                    evidence["absentText"] = list(absent)
                if rotation is not None:
                    evidence["rotation"] = rotation
                return evidence
            time.sleep(0.3)
        raise RuntimeError(
            f"Timed out waiting for visible UI text {labels}, absent={absent}, rotation={rotation}; see last-ui.xml"
        )

    def select_fixture(self, game=GAME, source=SOURCE, **expected):
        mark = self.mark()
        self.click("New slot", scroll=True)
        self.wait("workspace", since=mark, screen="Tracker", loading=False)
        catalog = self.wait("catalog", since=mark, loading=False)
        # A new slot can restore the last detail page (and its search query).
        # Always perform the search and require a new source event for this tap.
        if catalog["state"]["selection"]:
            mark = self.mark()
            self.click("All games")
            self.wait("catalog", since=mark, selection=False, loading=False)
        self.replace_field(game)
        mark = self.mark()
        self.click(game)
        return self.wait("catalog_source", since=mark, source=source, **expected)

    def exit_runtime(self, saved_slots=1):
        mark = self.mark()
        self.click("Settings")
        self.wait("runtime", since=mark, panel="Settings")
        self.click("Back to saved slots", scroll=True)
        return self.wait("workspace", since=mark, screen="SavedSlots", loading=False, savedSlots=saved_slots)

    def check_about_and_licenses(self):
        self.click("Menu")
        self.click("About")
        version = f"Version {self.version_name} (build {self.version_code})"
        self.check("about shows installed version and privacy action",
                   self.wait_visible_text("About Waystone", version, "Privacy Policy", "Open source licenses"))
        self.click("Open source licenses")
        self.check("open source license notice opens", self.wait_visible_text(
            "Components included in this Android build, grouped by license."))
        self.back()

    def check_offline_items(self):
        mark = self.mark()
        self.click("Items")
        self.check("offline item panel opens", self.wait("runtime", since=mark, panel="Items", hasItems=True))
        presentation = self.wait("item_presentation", since=mark)
        if presentation["state"]["cardItems"] + presentation["state"]["gridCells"] <= 0:
            raise RuntimeError("Items panel rendered no item content")
        self.check("item content renders", presentation)

    def check_catalog_search_with_keyboard(self):
        mark = self.mark()
        self.click("New slot")
        self.wait("workspace", since=mark, screen="Tracker", loading=False)
        self.click(editable=True)
        # Let the keyboard take focus before injecting individual keystrokes.
        deadline = time.monotonic() + 10
        while not re.search(rb"\bmInputShown=true\b", self.adb("shell", "dumpsys", "input_method")):
            if time.monotonic() >= deadline:
                raise RuntimeError("The catalog search keyboard did not open")
            time.sleep(0.2)
        self.adb("shell", "; ".join(f"input text {key}" for key in [*"tUnIc", "%s"]))
        self.wait_visible_text("tUnIc ", "TUNIC")
        ime = self.adb("shell", "dumpsys", "input_method").decode()
        if not re.search(r"\bmInputShown=true\b", ime):
            raise RuntimeError("The catalog search keyboard is not showing")
        mark = self.mark()
        self.click("TUNIC")
        selected = self.wait("catalog", since=mark, selection=True, loading=False)
        self.check("catalog search trims spaces and can be used with the keyboard open", selected)
        mark = self.mark()
        self.click("SAVED SLOTS")
        self.wait("workspace", since=mark, screen="SavedSlots", savedSlots=0)

    def check_map_navigation_handle(self, map_state):
        mark = self.mark()
        self.click("Minimize navigation")
        minimized = self.wait_visible_text("Show navigation", absent=("Items", "Checks", "Minimize navigation"))
        self.click("Show navigation")
        restored = self.wait_visible_text("Minimize navigation", "Items", "Checks", absent=("Show navigation",))
        with self.lock:
            if any(e["event"] == "runtime" and (e["state"]["panel"] != "Map" or not e["state"]["mapImageReady"])
                   for e in self.events[mark:]):
                raise RuntimeError("Toggling navigation changed or unloaded the map")
        self.check("map navigation minimizes and restores over the loaded map", {
            "map": map_state, "minimized": minimized, "restored": restored,
        })

    def rotate(self, rotation):
        self.adb("shell", "cmd", "window", "user-rotation", "lock", str(rotation))

    def background_and_resume(self, rotation, on_background=None):
        pid = self.adb("shell", "pidof", "-s", self.package).strip()
        self.adb("shell", "input", "keyevent", "HOME")
        deadline = time.monotonic() + 10
        while any(n.get("package") == self.package for n in self.tree().iter("node")):
            if time.monotonic() >= deadline:
                raise RuntimeError("Tracker never left the foreground")
        if on_background:
            on_background()
        self.rotate(rotation)
        self.launch()
        if not pid or self.adb("shell", "pidof", "-s", self.package).strip() != pid:
            raise RuntimeError("Tracker process changed during background/resume")

    def check_marker_rotation(self):
        # The fixture's 64x64 image has a single marker at (32, 32).
        self.click("relay|relay.png")
        self.wait_visible_text("Cabinet Check", "Close")
        self.rotate(1)
        self.wait_visible_text("Cabinet Check", "Close", rotation=1)
        self.click("Complete", prefix=True)
        completed = self.wait_visible_text("Reset", "Complete")
        self.click("Reset")
        self.wait_visible_text("Unavailable", "Cabinet Check")
        self.click("Close")
        self.rotate(0)
        self.check("marker survives rotation, completes, resets and closes", {
            "completed": completed, "closed": self.wait_visible_text(
                "RELAY  ▾", absent=("Cabinet Check", "Close"), rotation=0),
        })

    def check_rapid_navigation(self):
        # Cache tap targets once so UIAutomator's idle waits don't serialize the burst.
        def point(tree, label):
            target = tap_point(tree, label)
            if not target:
                raise RuntimeError(f"Missing rapid navigation target {label}")
            return f"input tap {target[0]} {target[1]}"

        mark = self.mark()
        self.click("Items")
        self.wait("runtime", since=mark, panel="Items")
        self.wait_visible_text("Items", "Checks", "Map")
        navigation = self.tree()
        items, checks, back_to_map = (point(navigation, label) for label in ("Items", "Checks", "Map"))
        self.click("Map")
        self.wait_visible_text("RELAY  ▾")
        for _ in range(3):
            self.click("RELAY  ▾")
            self.click("annex")
            self.wait_visible_text("ANNEX  ▾", "annex|relay.png")
            self.click("ANNEX  ▾")
            self.click("relay")
            self.wait_visible_text("RELAY  ▾", "relay|relay.png")
            mark = self.mark()
            self.click("Items")
            self.wait("runtime", since=mark, panel="Items")
            self.adb("shell", "; sleep 0.25; ".join([checks, items, checks, back_to_map]))
            self.wait("runtime", since=mark, panel="Checks")
            self.wait("runtime", since=mark, panel="Map", error=False, mapImageReady=True)
        self.check("repeated map and rapid tab changes restore the original map",
                   self.wait_visible_text("RELAY  ▾", "relay|relay.png"))

    def check_compact_text(self):
        try:
            self.adb("shell", "wm", "size", "900x1600")
            self.adb("shell", "settings", "put", "system", "font_scale", "1.5")
            if self.adb("shell", "settings", "get", "system", "font_scale").strip() != b"1.5":
                raise RuntimeError("Unable to enable large text")
            self.click("Items")
            self.click("Relay Switch · not acquired", scroll=True)
            self.click("On", scroll=True)
            self.wait_visible_text("Relay Switch · acquired")
            self.click("Off", scroll=True)
            self.wait_visible_text("Relay Switch · not acquired")
            self.click("Checks")
            self.wait_visible_text("Cabinet Check, Unavailable")
            self.click("Map")
            self.check("compact display with large text keeps tracker controls usable",
                       self.wait_visible_text("RELAY  ▾", "relay|relay.png"))
        finally:
            self.adb("shell", "settings", "put", "system", "font_scale", "1.0")
            self.adb("shell", "wm", "size", "reset")

    def check_slot_switch(self):
        archive = self.report / "ClockTower.zip"
        build_smoke_pack(archive, CLOCK_PACK)
        self.adb("push", archive, f"/sdcard/Download/{archive.name}")
        self.click("New slot")
        self.click("Import tracker file", scroll=True)
        self.click(archive.name)
        self.click("Start offline", scroll=True)
        self.wait_visible_text("Brass Key · not acquired", absent=("Map", "Relay Switch"))
        self.click("Brass Key · not acquired")
        self.click("On")
        self.wait_visible_text("Brass Key · acquired")
        self.click("Off")
        self.wait_visible_text("Brass Key · not acquired")
        self.exit_runtime(saved_slots=2)
        self.click("Relay Cabinet", scroll=True)
        mark = self.mark()
        self.click("Open slot", scroll=True)
        self.rotate(1)
        loading = self.wait("workspace", since=mark, restoringSlot=True, loading=True)
        ready = self.wait("runtime", since=mark, panel="Map", mapImageReady=True, error=False)
        self.check("rotate on saved pack load and render the map", {
            "loading": loading, "ready": ready, "map": self.wait_visible_text("RELAY  ▾", rotation=1),
        })
        self.rotate(0)
        self.wait_visible_text("RELAY  ▾", rotation=0)
        self.click("Items")
        self.wait_visible_text("Relay Switch · not acquired", absent=("Brass Key · acquired", "Brass Key · not acquired"))
        self.exit_runtime(saved_slots=2)
        self.click("Clock Tower", scroll=True)
        self.click("Open slot", scroll=True)
        self.check("different saved games restore isolated maps and items",
                   self.wait_visible_text("Brass Key · not acquired", absent=("Map", "Relay Switch")))
        self.exit_runtime(saved_slots=2)

    def replace_field(self, value, label=None):
        if label:
            self.click(label, scroll=True)
        else:
            self.click(editable=True)
        deadline = time.monotonic() + 20
        while time.monotonic() < deadline:
            if self.ui("replace", value=value, **({"label": label} if label else {})):
                self.back()
                return
            time.sleep(0.2)
        raise RuntimeError(f"Could not replace {label or 'text field'}; see last-ui.xml")

    def check_reconnect(self):
        from smoke_room import SmokeRoom

        with SmokeRoom() as room:
            endpoint = f"tcp:{room.port}"
            self.adb("reverse", endpoint, endpoint)
            try:
                self.click("wss://", scroll=True)
                self.click("ws://")
                for label, value in (("Server", "127.0.0.1"), ("Port", str(room.port)), ("Slot", "Smoke")):
                    self.replace_field(value, label)
                self.wait_visible_text("ws://", "127.0.0.1", str(room.port), "Smoke")
                mark = self.mark()
                self.click("Connect", scroll=True)
                self.wait("runtime", since=mark, connected=True, panel="Map", mapImageReady=True)
                self.click("Items")
                self.wait_visible_text("Relay Switch · not acquired")
                mark = self.mark()
                self.background_and_resume(0, room.disconnect)
                self.wait("runtime", since=mark, connected=False)
                self.click("Reconnect")
                self.wait_visible_text("Edit connection")
                mark = self.mark()
                self.click_action_below_heading("Port", "Reconnect")
                connected = self.wait("runtime", since=mark, connected=True, error=False)
                self.click("Checks")
                self.wait_visible_text("Cabinet Check", absent=("Reconnect",))
                room.verify(2)
                self.check("local socket drop during background and one reconnect", connected)
            finally:
                self.adb("reverse", "--remove", endpoint)

    def check_map_rotation(self):
        for start, end in ((0, 1), (1, 0)):
            self.adb("shell", "cmd", "window", "user-rotation", "lock", str(start))
            self.wait_visible_text("Relay Cabinet", rotation=start)
            self.click("Relay Cabinet", scroll=True)
            self.click("Open slot", scroll=True)
            self.wait_visible_text("RELAY  ▾", "relay|relay.png", rotation=start)
            self.adb("shell", "cmd", "window", "user-rotation", "lock", str(end))
            rotated = self.wait_visible_text("RELAY  ▾", rotation=end)
            self.click("RELAY  ▾")
            self.click("annex")
            changed = self.wait_visible_text("ANNEX  ▾", "annex|relay.png", rotation=end)
            self.click("Items")
            self.click("Map")
            self.click("ANNEX  ▾")
            self.adb("shell", "cmd", "window", "user-rotation", "lock", str(start))
            self.wait_visible_text("relay", rotation=start)
            self.click("relay")
            restored = self.wait_visible_text("RELAY  ▾", "relay|relay.png", rotation=start)
            self.check("change maps after rotation and rotate with the menu open", {
                "rotated": rotated, "changed": changed, "restored": restored,
            })
            self.click("Checks")
            self.click("Filters")
            self.check("Checks filters open after rotation", self.wait_visible_text(
                "Checks must match every selected filter.", rotation=start))
            self.back()
            # Settings scrolls inside a split pane in landscape. Exit in portrait.
            if start == 1:
                self.adb("shell", "cmd", "window", "user-rotation", "lock", "0")
                self.wait_visible_text("Filters", rotation=0)
            self.exit_runtime()

    def check_rotation_keeps_item_state(self, active):
        self.adb("shell", "cmd", "window", "user-rotation", "lock", "1")
        landscape = self.wait_visible_text(active, rotation=1)
        self.adb("shell", "cmd", "window", "user-rotation", "lock", "0")
        portrait = self.wait_visible_text(active, rotation=0)
        self.check("rotating the tracker preserves the Items panel and acquired state", {
            "landscape": landscape, "portrait": portrait,
        })

    def check_help_can_be_reopened(self):
        mark = self.mark()
        self.click("Help")
        shown = self.wait("workspace", since=mark, screen="SavedSlots", savedSlots=1, onboarding=True)
        self.rotate(1)
        self.wait_visible_text("Getting started", rotation=1)
        self.rotate(0)
        self.wait_visible_text("Getting started", rotation=0)
        mark = self.mark()
        self.click("Get started", scroll=True)
        closed = self.wait("workspace", since=mark, screen="SavedSlots", savedSlots=1, onboarding=False)
        mark = self.mark()
        self.adb("shell", "am", "force-stop", self.package)
        self.launch()
        restarted = self.wait("workspace", since=mark, timeout=90, ready=True, screen="SavedSlots",
                              savedSlots=1, onboarding=False)
        self.check("Help reopens without resetting the saved slot or onboarding", {
            "shown": shown, "closed": closed, "restarted": restarted,
        })

    def check_items_only_variant(self, inactive, active):
        mark = self.mark()
        self.click("Relay Cabinet", scroll=True)
        self.show_slot_delete_confirmation()
        self.rotate(1)
        self.wait_visible_text("Delete saved slot?", "Cancel", rotation=1)
        self.click("Cancel")
        self.rotate(0)
        self.check("rotated delete dialog cancels without losing slot",
                   self.wait_visible_text("Open slot", rotation=0))
        self.click("Slot actions")
        self.click("Edit connection")
        self.wait("workspace", since=mark, screen="Connection", packageLoaded=True, loading=False, error=False)
        self.rotate(1)
        self.wait_visible_text("Variant: Map Tracker", rotation=1)
        self.rotate(0)
        self.wait_visible_text("Variant: Map Tracker", rotation=0)
        self.click("Variant: Map Tracker", scroll=True)
        mark = self.mark()
        self.click("Items Only")
        self.wait("workspace", since=mark, screen="Connection", packageLoaded=True, loading=False, error=False)
        self.wait_visible_text("Variant: Items Only")

        mark = self.mark()
        self.click("Start offline", scroll=True)
        runtime = self.wait("runtime", since=mark, panel="Items", connected=False, loading=False,
                            error=False, hasItems=True, maps=0, checks=0)
        self.wait_visible_text(inactive, absent=("Map", "Checks"))
        self.click(inactive)
        self.click("On")
        changed = self.wait_visible_text(active)
        self.check("items-only variant opens directly and its controls work", {
            "runtime": runtime, "changed": changed,
        })

    def run_offline_pack(self):
        self.complete_onboarding()
        self.check_catalog_search_with_keyboard()
        archive = self.report / "PackRuntimeSmoke.zip"
        build_smoke_pack(archive)
        self.adb("push", archive, f"/sdcard/Download/{archive.name}")

        mark = self.mark()
        self.click("New slot")
        self.wait("workspace", since=mark, screen="Tracker", loading=False)
        self.click("Import tracker file", scroll=True)
        self.click("Show roots")
        self.click("Downloads")
        self.click(archive.name)
        loaded = self.wait("workspace", since=mark, screen="Connection", packageLoaded=True,
                           loading=False, error=False, mode="PopTracker")
        self.check("import local fixture through the Android file picker", {
            "workspace": loaded, "archiveSha256": hashlib.sha256(archive.read_bytes()).hexdigest(),
        })

        mark = self.mark()
        self.click("Start offline", scroll=True)
        self.wait("workspace", since=mark, screen="Runtime", offline=True, savedSlots=1, error=False)
        map_state = self.wait("runtime", since=mark, panel="Map", connected=False, loading=False,
                              error=False, hasItems=True, checks=1, mapImageReady=True)
        self.check_map_navigation_handle(map_state)
        self.check_marker_rotation()
        self.check_rapid_navigation()
        self.check_compact_text()
        inactive = "Relay Switch · not acquired"
        active = "Relay Switch · acquired"
        unavailable = "Cabinet Check, Unavailable"
        available = "Cabinet Check, Available"
        self.click("Checks")
        self.check("Lua check starts unavailable", self.wait_visible_text(unavailable))

        self.click("Items")
        self.click(inactive, scroll=True)
        self.wait_visible_text(inactive, "On")
        self.click("On")
        self.check("offline pack item can be activated", self.wait_visible_text(active, "Off"))
        self.background_and_resume(1)
        self.check("background rotation preserves item progress", self.wait_visible_text(active, rotation=1))
        self.rotate(0)
        self.wait_visible_text(active, rotation=0)
        self.check_rotation_keeps_item_state(active)
        self.click("Checks")
        self.check("Lua check becomes available after item activation", self.wait_visible_text(available))

        mark = self.mark()
        self.click("Settings")
        self.wait("runtime", since=mark, panel="Settings", connected=False)
        self.click("Reset progress", scroll=True)
        mark = self.mark()
        self.click("Items")
        self.wait("runtime", since=mark, panel="Items", connected=False, hasItems=True)
        self.check("reset progress restores the pack item default", self.wait_visible_text(inactive))
        self.click("Checks")
        self.check("reset progress restores the Lua check default", self.wait_visible_text(unavailable))
        self.exit_runtime()
        self.check_help_can_be_reopened()
        self.check_map_rotation()
        self.check_slot_switch()
        self.check_items_only_variant(inactive, active)
        self.exit_runtime(saved_slots=2)
        self.click("New slot", scroll=True)
        self.click("Import tracker file", scroll=True)
        self.click(archive.name)
        self.check_reconnect()

    def check_saved_slot_rename(self):
        self.click(GAME, scroll=True)
        self.click("Slot actions")
        self.click("Rename")
        self.wait_visible_text("Rename slot")
        self.replace_field(RENAMED_SLOT)
        self.wait_visible_text(RENAMED_SLOT, "Save")
        self.click("Save")
        self.wait_visible_text(RENAMED_SLOT, "New slot")
        mark = self.mark()
        self.adb("shell", "am", "force-stop", self.package)
        self.launch()
        restored = self.wait("workspace", since=mark, timeout=90, ready=True, screen="SavedSlots",
                             savedSlots=1, downloadedPackages=1)
        self.check("slot rename survives restart", {**self.wait_visible_text(RENAMED_SLOT), "workspace": restored})

    def show_slot_delete_confirmation(self):
        self.click("Slot actions")
        self.click("Delete")
        self.wait_visible_text("Delete saved slot?", "Cancel")

    def check_saved_slot_deletion(self):
        self.click(RENAMED_SLOT, scroll=True)
        self.show_slot_delete_confirmation()
        self.click("Cancel")
        self.check("cancel slot deletion keeps the slot", self.wait_visible_text(RENAMED_SLOT, "Open slot"))
        self.show_slot_delete_confirmation()
        mark = self.mark()
        self.click("Delete")
        self.check("delete saved slot keeps its downloaded pack", self.wait(
            "workspace", since=mark, screen="SavedSlots", loading=False, savedSlots=0,
            downloadedPackages=1, error=False))

    def check_cached_pack_open(self):
        self.select_fixture(cached=True, downloaded=True)
        mark = self.mark()
        self.click("Open downloaded pack")
        self.check("cached pack opens from the catalog", self.wait(
            "workspace", since=mark, timeout=120, screen="Connection", loading=False,
            packageLoaded=True, downloadedPackages=1, savedSlots=0, error=False, mode="PopTracker"))
        mark = self.mark()
        self.click("SAVED SLOTS")
        self.wait("workspace", since=mark, screen="SavedSlots", loading=False, savedSlots=0)

    def complete_onboarding(self):
        shown = self.wait("workspace", ready=True, screen="SavedSlots", onboarding=True)
        mark = self.mark()
        self.click("Get started", scroll=True)
        dismissed = self.wait("workspace", since=mark, screen="SavedSlots", onboarding=False)
        self.check("fresh install and onboarding", {"shown": shown, "dismissed": dismissed})

    def restart_saved_slot(self, upgrade_apk=None):
        if upgrade_apk:
            self.upgrade(upgrade_apk)
        else:
            self.adb("shell", "am", "force-stop", self.package)
        # Only a fresh process can prove the slot made it to disk.
        mark = self.mark()
        self.launch()
        # Android reads saved sessions before composing the first screen.
        # Once startup is complete, waiting longer cannot create a missing slot.
        restored = self.wait("workspace", since=mark, timeout=90, ready=True, screen="SavedSlots",
                             loading=False, themeMode="Dark", downloadedPackages=1, onboarding=False)
        count = restored["state"].get("savedSlots")
        if count != 1:
            stage = "APK upgrade" if upgrade_apk else "APK restart"
            raise RuntimeError(f"Expected 1 saved slot after {stage}, observed {count}; see logcat.log")
        return restored

    def run_flows(self, layout_regressions=False, layout_regressions_only=False, layout_case=None, upgrade_apk=None):
        self.complete_onboarding()
        if not upgrade_apk:
            self.check_about_and_licenses()
        mark = self.mark()
        self.click("Menu")
        self.click("Settings")
        self.wait("settings", since=mark, scope="Home")
        self.click("System")
        self.click("Dark")
        self.check("home settings changes appearance", self.wait("appearance", since=mark, mode="Dark"))
        self.click("Close sheet")
        if layout_regressions_only:
            self.run_layout_regressions(saved_slots=0, case=layout_case)
            return
        mark = self.mark()
        source = self.select_fixture()
        if source["state"]["cached"] is not False or source["state"]["downloaded"] is not False:
            raise RuntimeError("Fresh emulator unexpectedly has a cached fixture pack")
        self.click("Download PopTracker pack", scroll=True)
        if upgrade_apk:
            # Older APKs start loading immediately. Newer baselines require confirmation.
            deadline = time.monotonic() + 45
            while time.monotonic() < deadline:
                with self.lock:
                    events = self.events[mark:]
                if any(e["event"] == "catalog_review" for e in events):
                    self.wait("catalog_review", since=mark, source=SOURCE, ready=True)
                    self.click("Download from GitHub")
                    break
                if any(e["event"] == "workspace" and (e["state"].get("loading") or
                       e["state"].get("packageLoaded")) for e in events):
                    break
                time.sleep(0.2)
        else:
            self.wait("catalog_review", since=mark, source=SOURCE)
            self.click("Dismiss")
            self.wait_visible_text("Download PopTracker pack", absent=("Download from GitHub",))
            mark = self.mark()
            self.click("Download PopTracker pack", scroll=True)
            self.check("review before downloading", self.wait(
                "catalog_review", since=mark, source=SOURCE, ready=True))
            self.click("Download from GitHub")
        loaded = self.wait("workspace", since=mark, timeout=180, screen="Connection", loading=False,
                           packageLoaded=True, downloadedPackages=1, error=False, mode="PopTracker")
        self.check("real catalog pack download and setup", loaded)
        mark = self.mark()
        self.click("Start offline", scroll=True)
        self.wait("workspace", since=mark, screen="Runtime", offline=True, savedSlots=1,
                  downloadedPackages=1, error=False)
        if upgrade_apk:
            # The in-memory count can precede the old APK's asynchronous
            # preferences write. Leave the runtime normally before stopping it.
            self.exit_runtime()
            self.check("previous APK saves an offline slot", self.restart_saved_slot())
        else:
            rendered = self.wait("runtime", since=mark, timeout=120, panel="Map", mapImageReady=True,
                                 connected=False, loading=False, error=False, hasItems=True)
            self.check("offline PopTracker map loads", rendered)
            self.check_offline_items()
            self.check("runtime settings and return to saved slots", self.exit_runtime())
        self.check("saved slot and appearance survive APK upgrade" if upgrade_apk
                   else "saved slot and appearance survive restart", self.restart_saved_slot(upgrade_apk))
        if upgrade_apk:
            self.check_about_and_licenses()
        self.check_saved_slot_rename()
        mark = self.mark()
        self.click(RENAMED_SLOT, scroll=True)
        self.click("Open slot", scroll=True)
        self.wait("workspace", since=mark, timeout=120, screen="Runtime", offline=True, loading=False, error=False)
        self.check("saved offline slot opens directly", self.wait("runtime", since=mark,
                   timeout=120, panel="Map", mapImageReady=True, connected=False,
                   hasItems=True, loading=False, error=False))
        # Check this handoff never exposes game selection (the original saved-slot regression).
        with self.lock:
            if any(e["event"] == "workspace" and e["state"]["screen"] in ("Tracker", "Connection")
                   for e in self.events[mark:]):
                raise RuntimeError("Saved offline slot exposed setup instead of opening directly")
        if upgrade_apk:
            self.check_offline_items()
            self.check("runtime settings and return to saved slots", self.exit_runtime())
        else:
            self.exit_runtime()
        self.check_saved_slot_deletion()
        self.check_cached_pack_open()
        self.select_fixture(cached=True, downloaded=True)
        mark = self.mark()
        self.click("Delete")
        self.wait("catalog", since=mark, deleteConfirmation=True)
        mark = self.mark()
        self.click("Delete")
        uncached = self.wait("catalog_source", since=mark, source=SOURCE, cached=False, downloaded=False)
        self.wait("workspace", since=mark, downloadedPackages=0, error=False)
        self.check("delete stored pack clears inventory and cache", uncached)
        # Restart and revisit: this proves deletion was persisted, not only an optimistic UI change.
        mark = self.mark()
        self.adb("shell", "am", "force-stop", self.package)
        self.launch()
        self.wait("workspace", since=mark, timeout=90, ready=True, downloadedPackages=0,
                  savedSlots=0, screen="SavedSlots")
        self.check("pack deletion survives restart", self.select_fixture(cached=False, downloaded=False))
        if layout_regressions:
            mark = self.mark()
            self.back()
            self.wait("workspace", since=mark, screen="SavedSlots", loading=False)
            self.run_layout_regressions(saved_slots=0, case=layout_case)
        with self.lock:
            if self.fatals:
                raise RuntimeError(self.fatals[0])

    def run_layout_regressions(self, saved_slots=1, case=None):
        cases = [
            ("Final Fantasy 12 Open World", "silasary/ffxii-poptracker", None, 13),
            ("Star Fox 64", "fouton/starfox64tracker", None, 25),
            ("Celeste (Open World)", "zeeveez/celesteopenworldpoptracker", "Zeeveez/CelesteOpenWorldPoptracker", 0),
        ]
        if case:
            cases = [cases[{"ffxii": 0, "starfox": 1, "celeste": 2}[case]]]
        for number, (game, source, heading, canvas_cells) in enumerate(cases, start=saved_slots + 1):
            mark = self.mark()
            # The catalog groups both trackers under Celeste. Saved slots use the pack's game name.
            catalog_name = "Celeste" if game == "Celeste (Open World)" else game
            self.select_fixture(catalog_name, source)
            if heading:
                self.click_action_below_heading(heading, "Download PopTracker pack")
            else:
                self.click("Download PopTracker pack", scroll=True)
            self.wait("catalog_review", since=mark, source=source, ready=True)
            self.click("Download from GitHub")
            self.wait("workspace", since=mark, timeout=180, screen="Connection", loading=False,
                      packageLoaded=True, error=False, mode="PopTracker")
            if heading:
                self.click("Variant: Map Tracker", scroll=True)
                variant_mark = self.mark()
                self.click("Map Tracker with Logic Directory", scroll=True, prefix=True)
                self.wait("workspace", since=variant_mark, timeout=180, screen="Connection",
                          loading=False, packageLoaded=True, error=False, mode="PopTracker")
            mark = self.mark()
            self.click("Start offline", scroll=True)
            self.wait("workspace", since=mark, timeout=120, screen="Runtime", offline=True, error=False)
            self.wait("runtime", since=mark, timeout=120, loading=False, error=False)
            mark = self.mark()
            self.click("Items")
            if canvas_cells:
                self.click("Espers" if canvas_cells == 13 else "Paths", scroll=True)
                size = self.adb("shell", "wm", "size").decode()
                width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
                self.adb("shell", "input", "swipe", str(width//2), str(height*3//4), str(width//2), str(height//3), "350")
                event = self.wait("item_presentation", since=mark, timeout=120,
                                  canvasCells=canvas_cells, canvasImagesReady=True)
            else:
                # Some releases initially select the directory. Its fresh Items event is
                # sufficient; a no-op selection need not emit another identical state.
                event = self.wait("item_presentation", since=mark, timeout=90)
                if event["state"]["pageSelectors"] < 4:
                    mark = self.mark()
                    self.click("Logic Directory", scroll=True)
                    event = self.wait("item_presentation", since=mark, timeout=90, visiblePageGroups=1)
                state = event["state"]
                if state["visiblePageGroups"] != 1 or state["pageSelectors"] < 4 or state["cardItems"] > 300 or state["gridCells"] > 300:
                    raise RuntimeError(f"Celeste reference navigation or inventory regressed: {state}")
                self.click("Prologue", scroll=True)
            self.check(f"{game} layout regression", event)
            (self.report / f"layout-{number}.png").write_bytes(self.adb("exec-out", "screencap", "-p"))
            self.exit_runtime(saved_slots=number)
            if heading:
                mark = self.mark()
                self.adb("shell", "am", "force-stop", self.package)
                self.launch()
                self.wait("workspace", since=mark, timeout=90, ready=True, screen="SavedSlots",
                          savedSlots=number, themeMode="Dark", onboarding=False)
                self.click(game, scroll=True)
                self.click("Open slot", scroll=True)
                self.wait("workspace", since=mark, timeout=180, screen="Runtime", offline=True, loading=False, error=False)
                self.wait("runtime", since=mark, timeout=120, loading=False, error=False, hasItems=True)
                with self.lock:
                    if any(e["event"] == "workspace" and e["state"]["screen"] in ("Tracker", "Connection") for e in self.events[mark:]):
                        raise RuntimeError("Saved Celeste slot exposed setup during restoration")
                mark = self.mark()
                self.click("Items")
                reopened = self.wait("item_presentation", since=mark, timeout=120)
                if reopened["state"]["pageSelectors"] < 4 or reopened["state"]["visiblePageGroups"] != 1:
                    raise RuntimeError(f"Saved Celeste logic variant was not restored: {reopened}")
                self.check("Celeste logic variant survives restart and direct reopen", reopened)
                self.exit_runtime(saved_slots=number)

    def click_action_below_heading(self, heading, action):
        # Duplicate download buttons are located relative to their public source title.
        deadline = time.monotonic() + 45
        while time.monotonic() < deadline:
            bounds = action_below_heading(self.tree(), heading, action)
            if bounds:
                self.adb("shell", "input", "tap", str((bounds[0]+bounds[2])//2),
                         str((bounds[1]+bounds[3])//2))
                return
            size = self.adb("shell", "wm", "size").decode()
            width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
            self.adb("shell", "input", "swipe", str(width//2), str(height*3//4),
                     str(width//2), str(height//3), "350")
            time.sleep(0.3)
        raise RuntimeError(f"Could not locate {action} below {heading}")

    def close(self):
        if self.channel:
            self.channel.close()
        if self.driver:
            try:
                self.driver.wait(timeout=5)
            except subprocess.TimeoutExpired:
                self.driver.kill()
                self.driver.wait()
        if self.logcat:
            self.logcat.terminate()
            try:
                self.logcat.wait(timeout=5)
            except subprocess.TimeoutExpired:
                self.logcat.kill()
                self.logcat.wait()
            self.reader.join(timeout=5)
        if self.emulator:
            # Only the process and serial created by this object are ever stopped.
            if self.emulator.poll() is None:
                try:
                    self.adb("emu", "kill", timeout=10)
                    self.emulator.wait(timeout=20)
                except (RuntimeError, subprocess.TimeoutExpired):
                    self.emulator.terminate()
                    try:
                        self.emulator.wait(timeout=10)
                    except subprocess.TimeoutExpired:
                        self.emulator.kill()
                        self.emulator.wait()
            self.emulator_output.close()
        if self.port_lock:
            self.port_lock.close()
        if self.adb_server_port:
            # Never stop the shared/default adb server.
            command([self.adb_path, "-P", str(self.adb_server_port), "kill-server"], timeout=10)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--driver-built", action="store_true", help="Use the driver built by the release matrix")
    parser.add_argument("--offline-pack", action="store_true", help="Import and exercise the local Lua fixture with the emulator offline")
    parser.add_argument("--layout-regressions", action="store_true", help="Also download and check Celeste, FFXII and Star Fox item layouts")
    parser.add_argument("--layout-regressions-only", action="store_true", help="Run onboarding and the three layout cases without the baseline Pseudoregalia flow")
    parser.add_argument("--layout-case", choices=["ffxii", "starfox", "celeste"], help="Run onboarding and one layout regression without the baseline flow")
    parser.add_argument("--upgrade-from", type=Path, help="Seed baseline on this previous APK, then update to --apk without clearing data")
    parser.add_argument("--apk", type=Path, help="Test this exact APK; skips the debug build")
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_SDK_ROOT") or
                        os.environ.get("ANDROID_HOME") or str(Path.home()/"Library/Android/sdk"))
    parser.add_argument("--system-image", help="Installed image package; default: API 34, host ABI")
    parser.add_argument("--output", type=Path, help="Evidence directory; default: build/android-smoke/<timestamp>")
    args = parser.parse_args()
    if args.offline_pack:
        try:
            from websockets.sync.server import serve
        except ImportError:
            parser.error("Install the offline smoke dependencies with python3 -m pip install -r scripts/requirements-smoke.txt")
    if args.offline_pack and (args.layout_regressions or args.layout_regressions_only or args.layout_case or args.upgrade_from):
        parser.error("--offline-pack runs independently of catalog layout and upgrade flows")
    if args.upgrade_from and (not args.apk or args.layout_regressions_only or args.layout_case):
        parser.error("--upgrade-from requires --apk and the full baseline flow")
    args.sdk = Path(args.sdk).expanduser().resolve()
    image = args.system_image or "system-images;android-34;default;" + (
        "arm64-v8a" if platform.machine() in ("arm64", "aarch64") else "x86_64")
    report = args.output or ROOT / "build/android-smoke" / time.strftime("%Y%m%d-%H%M%S")
    report = report.resolve()
    report.mkdir(parents=True, exist_ok=False)
    result = {"status": "failed", "fixture": {"game": GAME, "source": SOURCE}, "systemImage": image, "layoutRegressions": args.layout_regressions or args.layout_regressions_only or bool(args.layout_case), "layoutRegressionsOnly": args.layout_regressions_only or bool(args.layout_case), "layoutCase": args.layout_case}
    if args.offline_pack:
        result["fixture"] = {"path": str(OFFLINE_PACK.relative_to(ROOT))}
    smoke = Smoke(args.sdk, report)
    try:
        if not (args.sdk / Path(*image.split(";")) / "package.xml").exists():
            raise RuntimeError(f"Install {image} with sdkmanager, or supply --system-image")
        if args.apk is None:
            print("Building debug APK…", flush=True)
            with (report / "build.log").open("wb") as log:
                completed = subprocess.run([str(ROOT/"gradlew"), ":androidApp:assembleDebug"],
                                           cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, timeout=1200)
                if completed.returncode:
                    raise RuntimeError("Build failed; see build.log")
            args.apk = ROOT / "androidApp/build/outputs/apk/debug/androidApp-debug.apk"
        apk = args.apk.expanduser().resolve()
        result.update(apk=str(apk), apkSha256=hashlib.sha256(apk.read_bytes()).hexdigest(),
                      gitCommit=command(["git", "rev-parse", "HEAD"], cwd=ROOT).decode().strip(),
                      worktreeDirty=bool(command(["git", "status", "--porcelain"], cwd=ROOT).strip()),
                      buildKind="supplied APK" if "build.log" not in [p.name for p in report.iterdir()] else "debug")
        if args.upgrade_from:
            args.upgrade_from = args.upgrade_from.expanduser().resolve()
            result["upgradeFrom"] = {"apk": str(args.upgrade_from), "sha256": hashlib.sha256(args.upgrade_from.read_bytes()).hexdigest()}
        if not args.driver_built:
            command([ROOT / "gradlew", ":smokeDriver:assembleDebug", ":smokeDriver:assembleDebugAndroidTest"],
                    cwd=ROOT, timeout=600)
        print("Starting a disposable emulator…", flush=True)
        with tempfile.TemporaryDirectory(prefix="waystone-smoke-avd-") as avd:
            try:
                smoke.boot(Path(avd), image)
                result.update(androidApi=smoke.device_api, serial=smoke.serial, adbServerPort=smoke.adb_server_port)
                if args.offline_pack:
                    smoke.adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
                    smoke.adb("shell", "svc", "wifi", "disable")
                smoke.start_driver()
                smoke.install(args.upgrade_from or apk)
                result["package"] = smoke.package
                if args.offline_pack:
                    smoke.run_offline_pack()
                else:
                    smoke.run_flows(layout_regressions=args.layout_regressions, layout_regressions_only=args.layout_regressions_only or bool(args.layout_case), layout_case=args.layout_case, upgrade_apk=apk if args.upgrade_from else None)
                smoke.finish_driver()
                result["status"] = "passed"
            except Exception:
                if smoke.package and smoke.emulator and smoke.emulator.poll() is None:
                    try:
                        (report/"failure.png").write_bytes(smoke.adb("exec-out", "screencap", "-p"))
                        smoke.tree()
                    except Exception:
                        pass
                raise
            finally:
                smoke.close()
    except (Exception, KeyboardInterrupt) as error:
        result["error"] = str(error) or type(error).__name__
        print("FAIL " + result["error"], file=sys.stderr)
    finally:
        result["checks"] = smoke.checks
        result["events"] = smoke.events
        if smoke.fatals:
            result.update(status="failed", error=smoke.fatals[0])
        result["fatalLogs"] = smoke.fatals
        (report/"report.json").write_text(json.dumps(result, indent=2)+"\n")
        print(f"Evidence: {report}", flush=True)
    return 0 if result["status"] == "passed" else 1


if __name__ == "__main__":
    sys.exit(main())
