#!/usr/bin/env python3
"""Drive a fresh, foreground Study Timer MCP instance on a disposable Android emulator."""
import argparse
import json
import sqlite3
import subprocess
import sys
import tempfile
import threading
import time
from contextlib import closing, contextmanager
from pathlib import Path

from study_mcp import Client, McpError

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "mock-server"))
from server import TimerHandler, make_server

PACKAGE = "io.github.kezlab.studytimer.mcp"
SNAPSHOT = "device-smoke"


def require(ok, message):
    if not ok:
        raise RuntimeError(message)


def wait(read, description, timeout=8):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        result = read()
        if result:
            return result
        time.sleep(.15)
    raise RuntimeError(f"Timed out waiting for {description}")


class Device:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *args):
        return subprocess.check_output(["adb", "-s", self.serial, *args], text=True, timeout=12).strip()

    @contextmanager
    def tunnel(self, direction, local, remote):
        port = self.adb(direction, "--no-rebind", local, remote)
        try:
            yield int(port) if local == "tcp:0" else None
        finally:
            self.adb(direction, "--remove", f"tcp:{port}" if local == "tcp:0" else local)

    def find(self, label):
        def locate():
            raw = subprocess.check_output(["android", "layout", "--flat", "--device=" + self.serial],
                                          text=True, timeout=30)
            try:
                windows = json.loads(raw)
            except json.JSONDecodeError:
                return None  # First use can install the CLI helper before emitting a layout.
            for window in windows:
                if window.get("package") != PACKAGE or not (window.get("active") or window.get("focused")):
                    continue
                for node in reversed(window["content"]):
                    if (node.get("text") or node.get("content-desc")) == label:
                        return json.loads(node["center"])
            return None
        return wait(locate, label)

    def tap(self, *labels):
        for label in labels:
            x, y = self.find(label)
            self.adb("shell", "input", "tap", str(x), str(y))
            time.sleep(.25)


class LocalHandler(TimerHandler):
    def log_message(self, *args):
        pass  # Avoid printing per-session paths in the device report.


@contextmanager
def service(device):
    with tempfile.TemporaryDirectory() as temp:
        db = Path(temp) / "smoke.sqlite"
        with make_server(0, db) as host, device.tunnel("reverse", "tcp:8765", f"tcp:{host.server_port}"):
            host.RequestHandlerClass = LocalHandler
            thread = threading.Thread(target=host.serve_forever, daemon=True)
            thread.start()
            try:
                with closing(sqlite3.connect(db)) as connection:
                    yield lambda: connection.execute("SELECT seconds FROM sessions").fetchall()
            finally:
                host.shutdown()
                thread.join()


def expect_blocked(call, reason):
    try:
        call()
    except McpError as error:
        if reason in str(error):
            return
        raise
    raise RuntimeError(f"Unsafe action accepted despite {reason}")


def smoke(device, client, rows):
    call = client.call
    status = lambda: call("study_status")
    restore = lambda: call("state_restore", name=SNAPSHOT)
    require({"study_status", "study_fixture", "state_restore", "api_set_mock"} <= set(client.tools()),
            "Missing MCP tools")
    start = status()
    require(start["canCheckpoint"] and start["phase"] == "ready" and start["mode"] == "focus"
            and not start["recentDays"] and start["companions"] == 1, "Use an empty guest on the Timer tab")
    device.find("집중 시작")
    device.adb("shell", "input", "keyevent", "KEYCODE_HOME")
    try:
        # The key event returns before Android has paused the Activity.
        def in_background():
            try:
                status()
            except McpError as error:
                if "Resume Study Timer first" in str(error):
                    return True
                raise
            return False
        wait(in_background, "Activity pause")
        expect_blocked(status, "Resume Study Timer first")
        expect_blocked(lambda: call("api_clear_logs"), "Resume Study Timer first")
        require(client.tools().count("study_status") == 1, "Status must stay registered without an owner")
    finally:
        device.adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
                   "-c", "android.intent.category.LAUNCHER", "-f", "0x10200000", "-n",
                   PACKAGE + "/io.github.kezlab.studytimer.MainActivity")
    device.find("집중 시작")
    require(call("mcp_get_server_info")["instanceId"] == client.instance and status() == start,
            "Expected the same running server and the current screen on resume")
    print("PASS · home blocks reads and writes, status resumes on the same server")
    info = call("state_list_snapshots")
    require(info["snapshotCount"] < info["maxSnapshots"] and not call("api_list_mocks")
            and not call("api_list_held"), "Use a free checkpoint slot and clear test rules first")
    expect_blocked(lambda: call("api_clear_logs", instance_id="stale"), "Instance ID mismatch")
    call("state_snapshot", name=SNAPSHOT, overwrite=False)
    try:
        call("study_fixture", scenario="shop")
        device.tap("상점")
        device.find("5 포인트")
        device.tap("두리", "5P로 구매")
        device.find("보유 중")
        paid = status()
        require(paid["points"] == 0 and paid["companions"] == 2 and paid["fixtureRows"] == 1,
                "Unexpected shop balance or history")
        restore()
        device.find("5P")
        require(status() == start, "Guest wallet did not restore")
        call("study_fixture", scenario="midnight")
        days = status()["recentDays"]
        require([(day["focusMs"], day["restMs"]) for day in days] == [(120000, 0), (180000, 60000)],
                "Unexpected local day split")
        restore()
        require(not rows(), "Synthetic history reached the server")
        print("PASS · 5 P purchase, live restore, midnight split and zero synthetic uploads")

        device.tap("타이머", "시간 직접 설정", "10초로 체험하기")
        call("api_set_mock", method="PUT", path="/sessions/{id}", statusCode=503, times=1,
             hold=True, timeoutMs=45000)
        device.tap("집중 시작")
        wait(lambda: status()["phase"] == "running", "running focus")
        expect_blocked(restore, "Timer active")
        holds = wait(lambda: call("api_list_held"), "held upload", timeout=20)
        device.find("서버에 저장 중…")
        require(len(holds) == 1 and status()["sync"] == "sending" and not rows(), "Expected one held upload")
        call("api_release_held", holdId=holds[0]["holdId"])
        device.find("기기에 저장됨 · 1건 재시도")
        require(status()["sync"] == "offline" and status()["pending"] == 1 and not rows(), "Lost pending row")
        expect_blocked(restore, "Upload pending")
        device.tap("기록", "다시 보내기")
        wait(lambda: status()["sync"] == "idle", "successful retry")
        require(rows() == [(10,)] and status()["pending"] == 0 and status()["fixtureRows"] == 0,
                "Expected one real ten-second row")
        device.tap("타이머")
        restore()
        require(status() == start and rows() == [(10,)], "Checkpoints must stay local")
        print("PASS · real 10 s focus, held 503, offline, retry, one SQLite row and local rollback")
    finally:
        if status()["canCheckpoint"]:
            restore()
            call("state_delete_snapshot", name=SNAPSHOT)
        else:
            call("api_clear_mocks", path="/sessions/{id}")
            print("Kept the checkpoint and unfinished work on the test device.", file=sys.stderr)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True, help="Disposable emulator serial, e.g. emulator-5554")
    device = Device(parser.parse_args().device)
    with device.tunnel("forward", "tcp:0", "tcp:8787") as port:
        client = Client(port)
        # A fresh service would not recognize a saved login. Check before changing routing.
        require(not client.call("study_status")["signedIn"], "Sign out before starting a disposable service")
        with service(device) as rows:
            smoke(device, client, rows)


if __name__ == "__main__":
    main()
