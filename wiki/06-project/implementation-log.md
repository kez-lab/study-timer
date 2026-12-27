# Implementation log

## 2026-12-27 · Study Timer 0.2

| Revision | Outcome |
| --- | --- |
| `0f9beb2` | Recorded the source, rules, scenarios and initial acceptance plan before implementation. |
| `3575479` | Added local accounts, private ledgers, bilateral requests, status, comparisons and transactional purchases. |
| `f2488f4` | Recorded pause-aware focus intervals and local breaks. Split days and retained pending guest history. |
| `abff774` | Bound service calls and state machines to the initiating account. Protected saved credentials. |
| `cd509b9` | Added the calendar, timeline, account, friends and shop to the Android app. Drew four companions and adjusted large-text layouts after review. |
| `b695d46` → `1956144` | Specified and added an optional HTTPS account origin while retaining guest loopback. |
| `19cb55f` → `7b1d5d9` | Reproduced and fixed idle devices obscuring an active timer and immediate resume erasing a prior pause. Used numeric dummy login inputs. |
| `ce8d134` | Matched measured values to the [nine acceptance objects](../study-timer.md). [Results](../05-qa/verification-report-2026-12-27.md) include separate device checks. |

## InApp MCP experiment · 2026-12-27

| Commit | Change |
| --- | --- |
| `eb586f8` | Set the contract, comparison and exclusions before changing the app. |
| `c16179f` | Added a separate test package, guarded guest snapshots and error interception. Checked ordinary APK isolation. |
| `fc64de7` | Added the JSON-RPC client, interactive menu and disposable device smoke test. |
| `4e8b013` | Connected AC-10 to measured JVM and artifact results. [Device observations](../05-qa/inapp-mcp.md) remain separate. |

M07 uses the private Activity delegate and an existing-model-only lookup. See the [lifecycle check](../05-qa/inapp-mcp.md).

M08 shares serial-specific ADB tunnels between the interactive client and smoke check. The [two-emulator check](../05-qa/inapp-mcp.md#m08--같은-포트에서-두-기기-구분) covers partial failure, isolated writes and cleanup.
