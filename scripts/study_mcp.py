#!/usr/bin/env python3
"""Call the Study Timer test package via a loopback ADB forward. Python standard library only."""
import argparse
import http.client
import json
import sys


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
        if hello["serverInfo"]["name"] != "study-timer":
            raise McpError("Forwarded port is not Study Timer")
        self.rpc("notifications/initialized", notification=True)
        self.instance = self.call("mcp_get_server_info")["instanceId"]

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
        if result.get("id") != self.seq or "result" not in result:
            raise McpError(f"Invalid JSON-RPC response to {method}")
        return result["result"]

    def tools(self):
        return [t["name"] for t in self.rpc("tools/list")["tools"]]

    def call(self, tool, **args):
        if tool != "mcp_get_server_info":
            args.setdefault("instance_id", self.instance)
        result = self.rpc("tools/call", {"name": tool, "arguments": args})
        message = result["content"][0]["text"]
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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=18787)
    parser.add_argument("tool", nargs="?", default="study_status", help="Tool name, list, or demo (interactive)")
    parser.add_argument("arguments", nargs="?", default="{}", type=json.loads, help="JSON object")
    args = parser.parse_args()
    if not isinstance(args.arguments, dict):
        parser.error("Expected a JSON object")
    client = Client(args.port)
    if args.tool == "demo":
        return demo(client)
    result = client.tools() if args.tool == "list" else client.call(args.tool, **args.arguments)
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    try:
        main()
    except (McpError, OSError, http.client.HTTPException, ValueError) as error:
        sys.exit(f"Study Timer MCP failed — {error}")
