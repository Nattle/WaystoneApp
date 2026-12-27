"""Local Archipelago handshake peer for the disposable Android emulator."""
import json
from pathlib import Path
import threading


class SmokeRoom:
    def __init__(self):
        self.packets = json.loads((Path(__file__).parent / "fixtures/smoke-room.json").read_text())
        self.sessions = []
        self.errors = []

    def __enter__(self):
        from websockets.sync.server import serve

        self.server = serve(self.handle, "127.0.0.1", 0, compression=None, close_timeout=2)
        self.port = self.server.socket.getsockname()[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        return self

    def handle(self, socket):
        try:
            socket.send(json.dumps(self.packets["hello"]))
            for message in socket:
                for packet in json.loads(message):
                    if packet["cmd"] == "Connect":
                        if packet["name"] != "Smoke":
                            raise ValueError("Unexpected slot")
                        self.sessions.append(socket)
                        socket.send(json.dumps(self.packets["accept"]))
        except Exception as error:
            self.errors.append(str(error))

    def disconnect(self):
        self.verify(1)
        self.sessions[0].close()

    def verify(self, count):
        if self.errors or len(self.sessions) != count:
            raise RuntimeError(f"Expected {count} Connect packets, got {len(self.sessions)}: {self.errors}")

    def __exit__(self, *args):
        self.server.shutdown()
        for socket in self.sessions:
            socket.close()
        self.thread.join(timeout=5)
