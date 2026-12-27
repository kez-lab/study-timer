# ST-20261227 · Sanitized observations

Recorded 2026-12-27 KST. Source for the [QA report](../../../wiki/05-qa/verification-report-2026-12-27.md). Android CLI screenshots, accessibility trees, SQLite counts and loopback responses were observed locally. This register includes aggregate measurements and links to individually reviewed [captures](../../../docs/screenshots/v0.2). No private account or device data is required for reproduction.

| Input | Observed |
| --- | --- |
| Original `7194ae9` | JVM 15 and HTTP 7 passed. Installed application retained package ID, a muted preference and a pending 10-second focus across update. |
| `ce8d134` with pinned Afsm `a5dd8f6` | JVM 31, HTTP 17, acceptance values 9/9. APK v2 signature verified, target 37, minimum 26. Lint 0 errors and 2 dependency notices. |
| Two Android 16 emulators, KST | Guest replay left 1 row for a 10-second record. Authenticated paused focus stored 2086 + 7914 milliseconds. Completed rest contributed 0 points. |
| Separate calendar fixture | 17 dates, 19 records, 615 minutes. December 23 had 50 + 25 + 45 = 120 minutes. |
| Repeated live run with fresh test accounts | Completed focus rows of 10 and 300 seconds, one otter purchase costing 5, balance 0, two companions owned. A third idle client saw the active rest three times. |
| Connectivity | An unreachable server hid the previous board. The peer was offline on the next check beyond the 25-second heartbeat lifetime. Re-login restored the equipped otter and active break. |
| Display | Inspected 390×844dp, 320×640dp at 150% font scale, 844×390dp and dark mode. Reviewed focus, rest, requests, rankings, shop, offline states and history. |

Two targeted regressions failed before `7b1d5d9` and passed afterward. The first collapsed an earlier gap on a zero-delay resume. The second selected a newer idle client while another device was studying. No production service was contacted.

## Follow-up · 12:55 KST

The previously running 25-minute timer added exactly one 1500-second row. The first account now led with 25 minutes and 10 seconds. Selecting the owl charged 25 points exactly once and left a 50-second wait until the next point. A new run showed the owl reading. Resetting it left the previous three focus rows intact.
