# InApp MCP evaluation

Source ST-MCP-20261227, [public summary](../raw/inapp-mcp.md), lines 1–2. The new request takes up the deferred integration in [W-9](study-timer.md) after Study Timer 0.2 shipped. Preserve the 0.2 source and results. The ordinary debug and release apps still have no InApp MCP runtime.

## Engineering decisions

- Build a separate `mcp` debug application with its own package, data, loopback API and an in-process MCP server. Keep the usual Afsm machines, Compose screens, HTTP client and SQLite reference service.
- Use InApp MCP core for protocol discovery, per-process rules, held responses, metadata-only logs and named snapshots. Expose a small state summary. Restrict network experiments to guest uploads and dashboard errors. Never collect authentication traffic, bodies, headers, user or session identifiers. Never expose raw preferences.
- Allow only fixed local guest scenarios and checkpoint restoration on a quiescent guest. Do not change account balances, create server history or silently discard pending uploads. The clock must still run for actual timer tests.
- Compare a real five-minute guest shop precondition against a seeded equivalent. Compare the same real ten-second failed upload and retry with a service-side fault versus an in-process fault. Check device UI and SQLite independently. Keep the existing lost-reply test on the real service.

## Evaluation

Assumption — reaching a costly starting state, reusing it and controlling the precise point of failure are the likely gains. Measure elapsed setup separately from genuine timers and build time. Include the work required to connect, the limits of synthetic data and a case where the old workflow remains appropriate. Record observed results before recommending adoption.

## Register once, read the current screen

[ST-MCP-LIFETIME](06-project/decision-log.md#2026-12-27--st-mcp-lifetime) applies to the test build only. The application composes the tool definitions before it starts one server. Each request uses the resumed Activity's existing StudyModel on the main thread. The lookup must refuse to create a model, retain a detached model or reuse an old timer after a notebook switch. The UI remains the sole creator. The missing-owner case is observable without an Android screen through the same MCP tool result.

## Multiple emulators

ST-MCP-MULTI extends the two-device experiment to routine use. Route status reads by emulator serial. Allow a read-only overview across emulators. Pin interactive actions to one selected app process. Never reuse another emulator's API routing or change the running SQLite service.
