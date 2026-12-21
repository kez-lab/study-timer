# Study Timer mock server

A small, single-device HTTP server for exercising [SyncMachine](../app/src/main/kotlin/io/github/kezlab/studytimer/SyncMachine.kt). It listens on `127.0.0.1` and stores completed focus sessions in SQLite. The app reads its own local history. The GET routes let you inspect what the server received.

[App setup](../README.md#quick-start) · [한국어 사용법](../README.ko.md#응답-유실-재현하기) · [API 설명](../docs/behavior.md#모의-api)

## Run from the repository root

```sh
adb reverse tcp:8765 tcp:8765
python3 mock-server/server.py
```

With multiple devices, use `adb -s SERIAL reverse tcp:8765 tcp:8765`. If host port 8765 is busy, use `--port 18765` and `adb reverse tcp:8765 tcp:18765`. Stop the server with Ctrl+C, then run `adb reverse --remove tcp:8765`.

## Exercise the queue

| Option | What the app observes |
| --- | --- |
| `--fault fail-once` | The first valid PUT returns 503 before saving. A retry creates a row. |
| `--fault drop-once` | The first valid PUT saves, then drops the response. A retry returns the existing row. |
| `--latency-ms 1200` | The saving indicator stays visible while you start the next interval. |
| `--db PATH` | Use a separate database for a new experiment. The default is `mock-server/sessions.sqlite`. |

Both faults reset when you restart the server. The database survives a restart. If you have unsent sessions, the app retries the oldest one first.

## Replay a request

Start the server with `--fault drop-once`. Run the PUT twice in another shell. The first call loses its reply. The second returns the saved record with HTTP 200.

```sh
base=http://127.0.0.1:8765
id=683c468f-7b41-4cd1-b018-a9638113359c
curl -i -X PUT "$base/sessions/$id" \
  -H 'Content-Type: application/json' \
  -d '{"seconds":1500,"endedAtMs":1797800000000}'
```

```sh
curl -s "$base/sessions/$id"
curl -s "$base/sessions"
```

A new ID normally returns 201. Reusing that ID with a different duration or finish time returns 409 and preserves the original row. A missing session returns 404. The list is ordered by finish time, newest first.

Each ID must be a lowercase UUID. The body requires exactly two integers, `seconds` from 1 to 5940 and a positive `endedAtMs` in Unix milliseconds. Invalid payloads return 400. There is no authentication. Keep the server local.

## Test

```sh
python3 -m unittest discover -s mock-server -v
```

[The tests](test_server.py) use separate temporary databases and random loopback ports, so the running app and your sample records are unaffected.
