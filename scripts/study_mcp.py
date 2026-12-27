#!/usr/bin/env python3
"""Call the Study Timer test package via a loopback ADB forward. Python standard library only."""
import argparse
import http.client
import json
import sys
from contextlib import contextmanager

from adb_target import AdbDevice, SingleTarget, devices


class McpError(RuntimeError):
    pass


class Client:
    def __init__(self, port=18787):
        self.port = port
        self.seq = 0
        hello = self.rpc("initialize", {
            "protocolVersion": "2025-11-25", "capabilities": {},
            "clientInfo": {"name": "study-timer-check", "version": "1"},
        })
        info = hello.get("serverInfo")
        if not isinstance(info, dict) or info.get("name") != "study-timer":
            raise McpError("Forwarded port is not Study Timer")
        self.rpc("notifications/initialized", notification=True)
        server = self.call("mcp_get_server_info")
        if not isinstance(server, dict) or not server.get("instanceId"):
            raise McpError("Missing Study Timer instance ID")
        self.instance = server["instanceId"]

    def rpc(self, method, params=None, *, notification=False):
        self.seq += 1
        data = {"jsonrpc": "2.0", "method": method, "params": params or {}}
        if not notification:
            data["id"] = self.seq
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=8)
        try:
            conn.request("POST", "/mcp", json.dumps(data), {
                "Content-Type": "application/json", "Accept": "application/json, text/event-stream",
            })
            response = conn.getresponse()
            payload = response.read()
        finally:
            conn.close()
        if notification and response.status == 202:
            return
        if response.status != 200:
            raise McpError(f"HTTP {response.status} during {method}")
        result = json.loads(payload)
        if (not isinstance(result, dict) or result.get("id") != self.seq
                or not isinstance(result.get("result"), dict)):
            raise McpError(f"Invalid JSON-RPC response to {method}")
        return result["result"]

    def tools(self):
        return [t["name"] for t in self.rpc("tools/list")["tools"]]

    def call(self, tool, **args):
        if tool != "mcp_get_server_info":
            args.setdefault("instance_id", self.instance)
        result = self.rpc("tools/call", {"name": tool, "arguments": args})
        try:
            message = result["content"][0]["text"]
        except (KeyError, TypeError, IndexError) as exc:
            raise McpError(f"Invalid content from {tool}") from exc
        if not isinstance(message, str):
            raise McpError(f"Expected text from {tool}")
        if result.get("isError"):
            raise McpError(message)
        try:
            return json.loads(message)
        except json.JSONDecodeError:
            return message  # Some built-in tools return plain text.


def demo(client):
    """Keep the process ID pinned while a tester interacts with the visible app."""
    call = client.call
    checkpoints = call("state_list_snapshots")
    names = {entry["name"] for entry in checkpoints["snapshots"]}
    if "manual" not in names:
        if checkpoints["snapshotCount"] == checkpoints["maxSnapshots"]:
            raise McpError("먼저 체크포인트 슬롯을 하나 비워 주세요.")
        call("state_snapshot", name="manual", overwrite=False)
        print("현재 게스트 기록과 지갑을 manual에 저장했습니다.")
    print("1 상태 확인   2 상점 5P   3 자정 기록   4 다음 업로드 한 번 실패")
    print("5 다음 업로드 보류   6 보류 해제(503)   7 manual로 복원   0 종료")
    print("복원하면 저장 이후의 게스트 기록과 구매가 사라집니다. 서버 기록은 유지됩니다.")
    while True:
        try:
            key = input("선택 > ").strip()
            if key == "0":
                return
            if key in ("2", "3"):
                call("study_fixture", scenario="shop" if key == "2" else "midnight")
            elif key in ("4", "5"):
                call("api_set_mock", path="/sessions/{id}", method="PUT",
                     statusCode=503, times=1, hold=key == "5")
                print("다음 게스트 집중이 끝나면 적용됩니다. 보류 한도는 30초입니다.")
                continue
            elif key == "6":
                held = call("api_list_held")
                if not held:
                    print("보류된 요청이 없습니다.")
                    continue
                call("api_release_held", holdId=held[0]["holdId"], statusCode=503)
            elif key == "7":
                call("state_restore", name="manual")
            elif key != "1":
                continue
            print(json.dumps(call("study_status"), ensure_ascii=False, indent=2))
        except (EOFError, KeyboardInterrupt):
            return
        except McpError as error:
            if "Instance ID mismatch" in str(error):
                raise McpError("앱 프로세스가 바뀌었습니다. 메뉴를 다시 실행해 주세요.") from error
            print(error)


ERRORS = (McpError, OSError, http.client.HTTPException, ValueError)


@contextmanager
def on_device(serial):
    with AdbDevice(serial).tunnel("forward", "tcp:0", "tcp:8787") as port:
        yield Client(port)


def overview():
    results = {}
    for serial, state in sorted(devices().items()):
        if not serial.startswith("emulator-"):
            continue
        if state != "device":
            results[serial] = {"error": state}
            continue
        try:
            with on_device(serial) as client:
                status = client.call("study_status")
            results[serial] = {"instanceId": client.instance, "status": status}
        except ERRORS as error:
            results[serial] = {"error": str(error)}
    print(json.dumps(results, ensure_ascii=False, indent=2))
    return int(not results or any("error" in row for row in results.values()))


def run(client, args):
    if args.tool == "demo":
        return demo(client)
    result = client.tools() if args.tool == "list" else client.call(args.tool, **args.arguments)
    print(json.dumps(result, ensure_ascii=False, indent=2))


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    target = parser.add_mutually_exclusive_group()
    target.add_argument("--port", type=int, action=SingleTarget,
                        help="Existing host forward (default 18787 for a single device)")
    target.add_argument("--device", metavar="SERIAL", action=SingleTarget,
                        help="Create a temporary forward to one device")
    target.add_argument("--all", action="store_true", help="Read study_status on every emulator")
    parser.add_argument("tool", nargs="?", default="study_status", help="Tool name, list, or demo (interactive)")
    parser.add_argument("arguments", nargs="?", default="{}", type=json.loads, help="JSON object")
    args = parser.parse_args()
    if not isinstance(args.arguments, dict):
        parser.error("Expected a JSON object")
    if args.all:
        if args.tool != "study_status" or args.arguments:
            parser.error("--all accepts only study_status without arguments")
        return overview()
    if args.device is not None:
        if devices().get(args.device) != "device":
            parser.error("Specify an online device from adb devices")
        with on_device(args.device) as client:
            if args.tool == "demo":
                print(f"기기 {args.device} · {client.instance}")
            return run(client, args)
    if args.port is not None and not 1 <= args.port <= 65535:
        parser.error("Port must be between 1 and 65535")
    if args.port is None and len(devices()) > 1:
        parser.error("Multiple devices. Select --device SERIAL, --port PORT or --all for status")
    return run(Client(18787 if args.port is None else args.port), args)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except ERRORS as error:
        sys.exit(f"Study Timer MCP failed — {error}")
