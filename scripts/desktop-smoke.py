#!/usr/bin/env python3
"""Launch a packaged Waystone executable and wait for the first rendered UI state."""

import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time


def smoke(launcher: Path, require_universal_tracker: bool) -> None:
    with tempfile.TemporaryDirectory(prefix="waystone-desktop-smoke-") as data_dir:
        ui_log = Path(data_dir) / "ui.log"
        app_log = Path(data_dir) / "launcher.log"
        env = dict(os.environ, WAYSTONE_DATA_DIR=data_dir, WAYSTONE_UI_LOG=str(ui_log))
        with app_log.open("wb") as output:
            process = subprocess.Popen([str(launcher)], env=env, stdout=output, stderr=subprocess.STDOUT)
        deadline = time.monotonic() + 30
        try:
            while process.poll() is None and time.monotonic() < deadline:
                if ui_log.exists():
                    for line in ui_log.read_text().splitlines():
                        if not line.startswith("WAYSTONE_UI ") or not line.endswith("}"):
                            continue
                        state = json.loads(line.removeprefix("WAYSTONE_UI ")).get("state", {})
                        if state.get("screen") == "SavedSlots" and state.get("ready") and not state.get("error"):
                            if require_universal_tracker and not state.get("universalTrackerAvailable"):
                                raise RuntimeError("The packaged app did not detect its Universal Tracker payload.")
                            print("Waystone desktop rendered the Saved slots screen.")
                            return
                time.sleep(0.1)
            raise RuntimeError("Waystone did not render Saved slots.\n" + app_log.read_text(errors="replace"))
        finally:
            if process.poll() is None:
                if sys.platform == "win32":
                    # The packaged launcher starts Java with the inherited log handle.
                    result = subprocess.run(
                        ["taskkill", "/PID", str(process.pid), "/T", "/F"],
                        capture_output=True,
                        text=True,
                        timeout=10,
                    )
                    if result.returncode and process.poll() is None:
                        raise RuntimeError(f"Could not stop the packaged app: {result.stderr.strip()}")
                    process.wait(timeout=5)
                else:
                    process.terminate()
                    try:
                        process.wait(timeout=5)
                    except subprocess.TimeoutExpired:
                        process.kill()
                        process.wait()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("launcher", type=Path, help="Executable inside the desktop app distribution")
    parser.add_argument("--require-universal-tracker", action="store_true",
                        help="Require the app to detect its packaged Universal Tracker payload")
    args = parser.parse_args()
    try:
        smoke(args.launcher.resolve(strict=True), args.require_universal_tracker)
    except (OSError, RuntimeError) as error:
        sys.exit(str(error))
