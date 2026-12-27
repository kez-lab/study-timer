# Operations

## [2026-12-27] planning | Study Timer

- Source — [ST-20261227](../raw/brief.md), baseline `7194ae9`.
- Action — Selected active interval accounting, mutual friendships, expiring presence and deterministic companion unlocks.
- Updated — [Wiki](study-timer.md), [spec](../specs/study-timer/spec.md), [tasks](../specs/study-timer/tasks.md).

## [2026-12-27] verification | Evidence and devices

- Source — [Decisions](06-project/decision-log.md) and the two-device account restore walkthrough.
- Action — Added explicit handling for disposable inputs, adjacent spans and simultaneous presence. Require comparisons with each acceptance object.
- Updated — [Contract](../specs/study-timer/spec.md).

## [2026-12-27] implementation and verification | Study Timer 0.2

- Source — [Implementation log](06-project/implementation-log.md), [sanitized observations](../raw/verification/2026-12-27-study-timer/README.md).
- Action — Preserved the existing Android install, shipped the four app sections in the working tree and verified interval accounting, device isolation, consent and points with two local clients.
- Updated — [Current state](00-context/current-state.md), [acceptance matrix](../specs/study-timer/tasks.md), [QA](05-qa/verification-report-2026-12-27.md), [behavior](../docs/behavior.md) and [API](../mock-server/README.md).

## [2026-12-27] decision and planning | InApp MCP

- Source — [ST-MCP-20261227](../raw/inapp-mcp.md) after the 0.2 release.
- Action — Define the isolated experiment and compare reproducible workflows before changing app code.
- Updated — [Decision](inapp-mcp.md), [spec](../specs/inapp-mcp/spec.md) and [plan](../specs/inapp-mcp/tasks.md).

## [2026-12-27] implementation and verification | InApp MCP

- Source — [ST-MCP-20261227](inapp-mcp.md) and [device samples](../raw/verification/2026-12-27-inapp-mcp/README.md).
- Action — Added the dedicated app and compared both workflows. Verified isolated faults on two clients, guest restoration and HTTP retry. The proposed contract remains unsigned.
- Updated — [Current state](00-context/current-state.md), [implementation log](06-project/implementation-log.md), [checks](../specs/inapp-mcp/tasks.md), [QA results](05-qa/inapp-mcp.md) and [walkthrough](../docs/inapp-mcp.md).

## [2026-12-27] decision | Tool lifetime

- [ST-MCP-LIFETIME](inapp-mcp.md#register-once-read-the-current-screen) scopes the registration and lookup change to the MCP build. [M07](../specs/inapp-mcp/spec.md) adds a lifecycle check to the existing experiment.

## [2026-12-27] verification | M07

[Lifecycle checks](05-qa/inapp-mcp.md) passed on the JVM and Android 16.

## [2026-12-27] implementation and verification | M08

- [ST-MCP-MULTI](inapp-mcp.md#multiple-emulators) adds a read-only overview and explicit device selection. [M08 results](05-qa/inapp-mcp.md#m08--같은-포트에서-두-기기-구분) record the two-emulator exercise.
