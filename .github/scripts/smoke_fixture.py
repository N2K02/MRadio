"""Deterministic, non-musical HTTP audio and ordinary mRadio backup for release smoke."""
import contextlib
import io
import math
import re
import struct
import threading
import wave
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

STATION_ID = "custom:release-smoke"
STATION_NAME = "CI test tone"
BACKUP_NAME = "mradio-ci-backup.json"


def tone_wav(seconds=180, sample_rate=44100):
    # One quiet, constant sine wave (not music or a recorded station).
    unit = b"".join(struct.pack("<h", int(1200 * math.sin(2 * math.pi * 220 * n / sample_rate)))
                    for n in range(sample_rate))
    output = io.BytesIO()
    with wave.open(output, "wb") as writer:
        writer.setnchannels(1)
        writer.setsampwidth(2)
        writer.setframerate(sample_rate)
        writer.writeframes(unit * seconds)
    return output.getvalue()


def backup(port):
    return {
        "format": "mradio-backup", "schema": 1,
        "stations": [{"id": STATION_ID, "name": STATION_NAME,
                      "streams": [f"http://10.0.2.2:{port}/tone.wav"],
                      "tags": "synthetic test fixture", "country": "MU"}],
        "favorites": [STATION_ID], "pinned": [], "hidden": {}, "recent": [],
        "place": "MU", "autoPlayPhone": False, "autoPlayAuto": False,
    }


def range_bounds(header, length):
    """Inclusive byte bounds, or None for an unsatisfiable/unsupported Range."""
    if not header:
        return 0, length - 1
    match = re.fullmatch(r"bytes=(\d+)-(\d*)", header)
    if match is None:
        return None
    first = int(match[1])
    last = min(int(match[2]), length - 1) if match[2] else length - 1
    return (first, last) if first <= last else None


def fixture_metadata_selected(dump):
    # A mere mention in a queue, logs, or a previous media-button receiver is
    # not proof that the active session metadata names our station.
    return any(STATION_NAME in line and "metadata:" in line.lower()
               for line in dump.splitlines())


class AudioFixture:
    def __init__(self, data=None):
        self.data = tone_wav() if data is None else data
        self.available = threading.Event()
        self.available.set()
        self.lock = threading.Lock()
        self.served = 0
        self.server = None

    def __enter__(self):
        fixture = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *_):
                pass

            def do_HEAD(self):
                self.serve(False)

            def do_GET(self):
                self.serve(True)

            def serve(self, body):
                if self.path != "/tone.wav":
                    self.send_error(404)
                    return
                if not fixture.available.is_set():
                    self.send_error(503)
                    return
                header = self.headers.get("Range")
                bounds = range_bounds(header, len(fixture.data))
                if bounds is None:
                    self.send_response(416)
                    self.send_header("Content-Range", f"bytes */{len(fixture.data)}")
                    self.end_headers()
                    return
                first, last = bounds
                self.send_response(206 if header else 200)
                self.send_header("Content-Type", "audio/wav")
                self.send_header("Content-Length", str(last - first + 1))
                self.send_header("Accept-Ranges", "bytes")
                if header:
                    self.send_header("Content-Range", f"bytes {first}-{last}/{len(fixture.data)}")
                self.end_headers()
                if body:
                    counted = False
                    with contextlib.suppress(BrokenPipeError, ConnectionResetError):
                        for offset in range(first, last + 1, 65536):
                            if not fixture.available.is_set():
                                return
                            self.wfile.write(fixture.data[offset:min(offset + 65536, last + 1)])
                            if not counted:
                                with fixture.lock:
                                    fixture.served += 1
                                counted = True

        # The Android emulator reaches the host's loopback as 10.0.2.2.
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.server.daemon_threads = True
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        return self

    @property
    def port(self):
        return self.server.server_port

    def requests(self):
        with self.lock:
            return self.served

    def set_available(self, available):
        if available:
            self.available.set()
        else:
            self.available.clear()

    def __exit__(self, *_):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
