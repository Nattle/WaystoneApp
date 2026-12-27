"""Build the shared offline PopTracker fixture for both mobile smoke suites."""
import base64
from pathlib import Path
import sys
import zipfile

OFFLINE_PACK = Path(__file__).resolve().parent / "fixtures/pack-runtime-smoke"
CLOCK_PACK = OFFLINE_PACK.with_name("clock-tower")


def build_smoke_pack(archive, source=OFFLINE_PACK):
    with zipfile.ZipFile(archive, "w") as pack:
        for path in sorted(source.rglob("*")):
            if path.is_file():
                name = path.relative_to(source)
                contents = path.read_bytes()
                if name.suffix == ".b64":
                    name = name.with_suffix("")
                    contents = base64.b64decode(contents.strip(), validate=True)
                pack.writestr(zipfile.ZipInfo(name.as_posix()), contents)


if __name__ == "__main__":
    build_smoke_pack(sys.argv[1])
    build_smoke_pack(sys.argv[2], CLOCK_PACK)
