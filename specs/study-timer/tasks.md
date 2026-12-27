# Verification plan

Complete each item with executable checks or named observations. The source contract precedes implementation in Git. A test's existence alone cannot establish a pass.

| AC | Planned checks |
| --- | --- |
| 01 | Verify repository ID, remote, application ID and upgrade from a legacy notebook |
| 02 | Unit tests for midnight, leap month and DST. Device month navigation, today, nonempty and empty dates |
| 03 | Pause, process recovery, rest exclusion, chronological clipping, offline retry |
| 04 | Two accounts, self, duplicate, pending visibility, decline, accept, removal |
| 05 | Required nickname, credentials, session persistence, logout, 401, switching owners |
| 06 | Daily and weekly order, ties, previous week exclusion, time zones, non-friends |
| 07 | Study, pause, break, stale expiry, logout and offline display |
| 08 | Fractional minutes, insufficient funds, duplicate and simultaneous purchases, equip and restore, both poses |
| 09 | Pinned Afsm, unit tests, lint, graphs, loopback faults, APK, two isolated emulator clients and branch review |
| 10 | [Isolated InApp MCP experiment](../inapp-mcp/tasks.md) after 0.2 |

## Results · 0.2 on 2026-12-27

Run [the checker](../../scripts/check-study-timer.py) after preparing Afsm. It checks source locators, requires named tests to pass, and compares measured fields to the [acceptance objects](../../wiki/study-timer.md). The [device log](../../docs/verification.md) covers separate UI operations and limitations.

| AC | Observed automated result | Complementary check |
| --- | --- | --- |
| 01 | Application ID unchanged and legacy guest retained | Repository ID 1505567322 unchanged. Upgrade retained muted sound and a pending record. |
| 02 | Two dates, 600 seconds total | 17 study days, month movement and today |
| 03 | 600 seconds focus, 60 seconds rest, three segments | Two active parts survived pause and restart. Separate rest remained local. |
| 04 | Peer hidden, visible after acceptance, hidden after removal | Two devices exercised decline and cancellation too. |
| 05 | Logged-out token returned 401. Other user's history contained zero entries. | Sign-up, rename, restore, switch, logout, offline logout and origin separation |
| 06 | Two members with 1500 and 600 seconds | Live 5-minute and 10-second totals in daily and weekly views |
| 07 | Studying, resting, then offline after expiry | Separate idle login did not obscure an active timer. |
| 08 | 5 points spent, zero duplicate cost, reading pose | Real 5-minute finish, preview, purchase, equip, hide and restore |
| 09 | One row after retry, no InApp MCP dependency declared | Clean-source build, lint, graph and signature checks. Publish through a separate branch and PR. |

The Android contract is project-owned. The structured mobile-sdd proposal is unsigned. Its proposal result is separate from these checks.

The [follow-up evaluation](../../wiki/05-qa/inapp-mcp.md) extends the Android matrix to ten cases. AC-09 checks ordinary APKs. AC-10 compares the separate package, fixture upload count, restored points and HTTP statuses with observations.
