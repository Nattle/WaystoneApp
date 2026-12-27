"""Check that both mobile clients see the same room and distinct game fixtures."""
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

from smoke_pack import build_smoke_pack, CLOCK_PACK, OFFLINE_PACK
from smoke_room import SmokeRoom


class Socket:
    def __init__(self, name="Smoke"):
        self.name = name
        self.sent = []

    def __iter__(self):
        yield json.dumps([{"cmd": "Connect", "name": self.name}])

    def send(self, message):
        self.sent.extend(json.loads(message))


class SmokeRoomTests(unittest.TestCase):
    def test_room_matches_the_pack_and_rejects_extra_connects(self):
        game = json.loads((OFFLINE_PACK / "manifest.json").read_text())["game_name"]
        room = SmokeRoom()
        for count in (1, 2):
            socket = Socket()
            room.handle(socket)
            room.verify(count)
            self.assertEqual([packet["cmd"] for packet in socket.sent],
                             ["RoomInfo", "Connected", "DataPackage", "ReceivedItems"])
            self.assertEqual(socket.sent[0]["games"], [game])
            self.assertEqual(socket.sent[1]["slot_info"]["1"]["game"], game)
            self.assertIn(game, socket.sent[2]["data"]["games"])
        room.handle(Socket())
        with self.assertRaises(RuntimeError):
            room.verify(2)

    def test_wrong_slot_cannot_pass(self):
        room = SmokeRoom()
        room.handle(Socket("Wrong slot"))
        with self.assertRaisesRegex(RuntimeError, "Unexpected slot"):
            room.verify(1)

    def test_pack_identity_and_map_marker_geometry(self):
        games = set()
        with tempfile.TemporaryDirectory() as folder:
            for source in (OFFLINE_PACK, CLOCK_PACK):
                archive = Path(folder) / "fixture.zip"
                build_smoke_pack(archive, source)
                with zipfile.ZipFile(archive) as pack:
                    manifest = json.loads(pack.read("manifest.json"))
                    games.add(manifest["package_uid"])
                    self.assertIn("scripts/init.lua", pack.namelist())
                    if source == OFFLINE_PACK:
                        marker = json.loads(pack.read("locations.json"))[0]["map_locations"][0]
                        png = pack.read("relay.png")
                        for axis, offset in (("x", 16), ("y", 20)):
                            self.assertEqual(marker[axis] * 2, int.from_bytes(png[offset:offset + 4], "big"))
                    else:
                        self.assertNotIn("maps.json", pack.namelist())
        self.assertEqual(len(games), 2)
