"""One isolated desktop process per Universal Tracker session."""

import json
import os
from pathlib import Path
import struct
import sys

MAX_FRAME = 64 * 1024 * 1024


def read_frame(stream):
    header = stream.read(4)
    if not header:
        return None
    if len(header) != 4:
        raise EOFError("Incomplete request header")
    size = struct.unpack(">I", header)[0]
    if not 0 < size <= MAX_FRAME:
        raise ValueError("Invalid request size")
    body = stream.read(size)
    if len(body) != size:
        raise EOFError("Incomplete request")
    return json.loads(body)


def write_frame(stream, response):
    data = json.dumps(response, ensure_ascii=False).encode("utf-8")
    if len(data) > MAX_FRAME:
        data = b'{"error":"Universal Tracker result exceeded the frame limit"}'
    stream.write(struct.pack(">I", len(data)))
    stream.write(data)
    stream.flush()


def main():
    # The adapter and worlds can print. Reserve the original stdout exclusively for IPC,
    # including when a native extension writes directly to file descriptor 1.
    output = os.fdopen(os.dup(sys.stdout.fileno()), "wb")
    os.dup2(sys.stderr.fileno(), sys.stdout.fileno())
    runtime = Path(__file__).resolve().parent
    metadata = json.loads((runtime / "runtime.json").read_text(encoding="utf-8"))
    if ".".join(map(str, sys.version_info[:3])) != metadata["cpythonVersion"]:
        raise RuntimeError("The packaged CPython version does not match the runtime")
    sys.path.insert(0, str(runtime / "modules"))
    import packsanity_ut_adapter as adapter

    operations = {
        "loadTrackerPackage": adapter.load_tracker_package,
        "loadWorld": adapter.load_world,
        "initializeTracker": adapter.initialize_runtime,
        "updateState": adapter.update_state,
    }
    try:
        write_frame(output, {"ready": metadata["runtimeId"]})
        while (request := read_frame(sys.stdin.buffer)) is not None:
            try:
                result = operations[request["operation"]](request["json"])
                write_frame(output, {"json": result})
            except Exception as error:
                write_frame(output, {"error": str(error) or type(error).__name__})
    finally:
        try:
            adapter.shutdown_tracker()
        finally:
            output.close()


if __name__ == "__main__":
    main()
