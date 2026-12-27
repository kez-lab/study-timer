# Study Timer · InApp MCP experiment

[ST-MCP-20261227 decision](../../wiki/inapp-mcp.md) follows the completed [0.2 contract](../study-timer/spec.md). This Android implementation contract has no human sign-off. The scoped deferral in 0.2 AC-09 has elapsed. Only the dedicated test application may run MCP.

| ID | Given and action | Expected result |
| --- | --- | --- |
| M01 | Build debug, release and mcp. Inspect class definitions, dependency graphs, IDs and debuggability. | Only debuggable `io.github.kezlab.studytimer.mcp` ships InApp MCP. It uses the loopback service even if an HTTPS origin is configured. Ordinary app identity stays unchanged. |
| M02 | Forward a local port to the test app. Initialize MCP, list tools and read study status during a real focus. Try an Origin header, stale instance ID and a background write. | Live timer, sync, history and wallet summary agree with UI. Reject all three unsafe calls. Never expose credentials, raw storage or identifiers through app tools and captured network logs. |
| M03 | Complete a real 10 s guest focus under one 503, then retry from History. Repeat with a held response. | Show Sending until release, then Offline with one pending row and no server write. Retry reaches Idle with one server row. Scoped errors never forge a successful upload. |
| M04 | Snapshot an empty guest, seed 300 s of completed focus, buy the 5 P companion via UI and restore. | Derive 5 P through existing accounting. Charge once. Restore the original notebook and wallet live in the same process. No service writes. Clear unused mocks on restore. |
| M05 | Seed focus across local midnight with a pause and a rest. Attempt writes while signed in, busy, active, paused or unsynced. | Clip active intervals at local midnight. Exclude pause and rest from points. Protect active work, account data and pending rows. No raw input for creating history. |
| M06 | Compare an installed ordinary app with the isolated app on a disposable device. | Record measured duration and reproducibility of reaching the same shop precondition and recovering from a single fault. Report synthetic versus real work, connection overhead and limitations. |
| M07 | Register once. Read before the UI creates its model, with owner A, after its store is cleared, and with owner B in the same process. | Missing targets return a tool error. Lookup creates nothing. The same tool reads B's data. Background reads and writes cannot touch a stale model. Keep the Activity property private and preserve the tool names and result fields. |
| M08 | Use two emulators on the same device port. Query both, then change a single guest or mock. Disconnect one endpoint. | Report results by serial. Reject ambiguous selection and broadcast writes. The second device and earlier tunnels stay unchanged. Working peers remain visible on partial failure. |

AC-10 in the [Android acceptance matrix](../../wiki/study-timer.md) covers the package, fixed guest restore and per-process one-shot retry. M02–M06 also require the separate emulator evidence below the automated layer.

No mocking of account creation or credentials. Named checkpoints cover the local guest notebook and wallet only. They cannot roll back SQLite on the host, device time, UI navigation or a process restart. A green JVM suite alone cannot establish device results.
