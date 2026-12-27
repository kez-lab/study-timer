# Decisions

## 2026-12-27 · ST-20261227

- Keep Android identity, the existing dial and Afsm integration. Rename the GitHub repository to `study-timer`. Future libraries use their own examples in the documentation.
- Separate guest and signed-in data. Extend the included SQLite loopback server to provide shared state for multiple devices. Only accepted peers see summaries.
- Adopt actual active intervals and local calendar boundaries for history. Prior records have duration and end only, so infer a contiguous interval.
- Adopt the [companion concept](../01-product/companion.md) as a reversible product experiment. Defer any payments and subsequent library integration.

## 2026-12-27 · Connecting separate devices

The first two-emulator walk-through used a single loopback service through two reverse tunnels. For AC-04–07 also support a developer-supplied HTTPS origin for account endpoints. Keep guest demo traffic on loopback and credentials isolated by origin. Hosting, exposure of the test service to the internet and operational hardening are out of scope.

## 2026-12-27 · Test data and overlapping clients

- Use unmistakable numeric dummy inputs for passwords in isolated tests. Keep the service's eight-character minimum. Use invented nicknames and discard temporary databases and device accounts. Never record a password, usable token or live invitation in shared QA evidence.
- Assumption for multiple devices. A running timer on one device wins over another device merely viewing the account. Among simultaneous runs, show the most recently reported active one. Each device retains its own expiry and logout.
- Adjacent active spans can join. Preserve earlier pause gaps when that happens.
- Verify acceptance values against the Android and service results for the documented scenarios. A green test with an unrelated name or expected value cannot prove the contract.

## 2026-12-27 · Testability experiment after 0.2

[ST-MCP-20261227](../inapp-mcp.md) opens the previously deferred integration. Restrict it to a separate loopback-only debug package. AC-09 continues to protect exactly-once delivery and now checks the actual ordinary APKs. Keep the earlier 0.2 observations as historical evidence.

## 2026-12-27 · ST-MCP-LIFETIME

The integration review chose explicit registration once at application startup. A registered tool outlives the screen and resolves its target at invocation time. Report an unavailable screen as a tool error. Keep the UI's ViewModel property private. This supersedes the direct Activity property access in the initial MCP experiment. No new core API, per-screen registration, generated module list or state subscription is required.

## 2026-12-27 · ST-MCP-MULTI

Use serial-specific, temporary ADB forwards in the host CLI. Existing explicit port users keep their paths. Require a target when multiple devices are online. Only the status overview can read multiple emulators in one command. Leave each device's backend connection under the tester's control.
