"""Local HTTP fixture for StudyTimer. No third-party dependencies."""
import argparse
import json
import re
import sqlite3
import threading
import time
from contextlib import closing
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from accounts import Problem, initialize
from community import FOCUS_PATH, route

SESSION = re.compile(r"/sessions/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")
COLUMNS = "id, endedAtMs, seconds"


class TimerHandler(BaseHTTPRequestHandler):
    def reply(self, code, body):
        payload = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(payload)

    def fault_for_upload(self):
        with self.server.lock:
            fault, self.server.fault = self.server.fault, None
        time.sleep(self.server.latency_ms / 1000)
        return fault

    def authenticated(self):
        try:
            data = {}
            if self.command != "GET":
                size = int(self.headers.get("Content-Length", "0"))
                if not 0 < size <= 65536 or self.headers.get_content_type() != "application/json":
                    raise ValueError
                data = json.loads(self.rfile.read(size))
            upload = self.command == "PUT" and FOCUS_PATH.fullmatch(self.path)
            fault = self.fault_for_upload() if upload else None
            if fault == "fail-once":
                return self.reply(503, {"error": "simulated_unavailable"})
            code, body = route(self.server, self.headers.get("Authorization", ""),
                               self.command, self.path, data)
            if fault == "drop-once":
                self.close_connection = True
                return
            self.reply(code, body)
        except (ValueError, RecursionError):
            self.reply(400, {"error": "invalid_request"})
        except Problem as exc:
            self.reply(exc.status, {"error": exc.error})

    def do_POST(self):
        self.authenticated()

    def do_GET(self):
        if self.path.startswith("/v1/"):
            return self.authenticated()
        with closing(sqlite3.connect(self.server.db)) as db:
            db.row_factory = sqlite3.Row
            if self.path == "/sessions":
                rows = db.execute(f"SELECT {COLUMNS} FROM sessions ORDER BY endedAtMs DESC")
                return self.reply(200, [dict(row) for row in rows])
            match = SESSION.fullmatch(self.path)
            if match:
                row = db.execute(f"SELECT {COLUMNS} FROM sessions WHERE id=?", match.groups()).fetchone()
                if row:
                    return self.reply(200, dict(row))
            return self.reply(404, {"error": "not_found"})

    def do_PUT(self):
        if self.path.startswith("/v1/"):
            return self.authenticated()
        match = SESSION.fullmatch(self.path)
        if not match:
            return self.reply(404, {"error": "invalid_session_path"})
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= 1024:
                raise ValueError
            data = json.loads(self.rfile.read(size))
            if (not isinstance(data, dict) or set(data) != {"seconds", "endedAtMs"}
                    or any(type(v) is not int for v in data.values())
                    or not 1 <= data["seconds"] <= 5940
                    or not 0 < data["endedAtMs"] < 2**63):
                raise ValueError
        except ValueError:
            return self.reply(400, {"error": "invalid_session"})

        fault = self.fault_for_upload()
        if fault == "fail-once":
            return self.reply(503, {"error": "simulated_unavailable"})

        session = {"id": match[1], **data}
        with closing(sqlite3.connect(self.server.db)) as db, db:
            db.row_factory = sqlite3.Row
            created = db.execute(
                f"INSERT OR IGNORE INTO sessions ({COLUMNS}) VALUES (:id,:endedAtMs,:seconds)",
                session,
            ).rowcount
            saved = db.execute(f"SELECT {COLUMNS} FROM sessions WHERE id=?", match.groups()).fetchone()
        if dict(saved) != session:
            return self.reply(409, {"error": "id_reused_with_different_data"})
        if fault == "drop-once":
            self.log_message("dropped response after commit")
            self.close_connection = True
            return
        self.reply(201 if created else 200, session)


def make_server(port, db, fault=None, latency_ms=0, clock=None):
    with closing(sqlite3.connect(db)) as connection:
        initialize(connection)
        connection.execute(
            "CREATE TABLE IF NOT EXISTS sessions "
            "(id TEXT PRIMARY KEY, endedAtMs INTEGER NOT NULL, seconds INTEGER NOT NULL)"
        )
    server = ThreadingHTTPServer(("127.0.0.1", port), TimerHandler)
    server.db, server.fault, server.latency_ms = db, fault, latency_ms
    server.clock = clock or (lambda: time.time_ns() // 1_000_000)
    server.lock = threading.Lock()
    return server


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--db", type=Path, default=Path(__file__).with_name("sessions.sqlite"))
    parser.add_argument("--fault", choices=["fail-once", "drop-once"])
    parser.add_argument("--latency-ms", type=int, default=0)
    args = parser.parse_args()
    if args.latency_ms < 0:
        parser.error("--latency-ms must be nonnegative")
    with make_server(**vars(args)) as server:
        print(f"StudyTimer mock at http://127.0.0.1:{server.server_port}/sessions", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
