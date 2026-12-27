# Current state

Study Timer 0.2.0 is a Kotlin/Compose Android app and a home for library examples. The repository is [kez-lab/study-timer](https://github.com/kez-lab/study-timer). It preserves the application ID and guest notebook from `7194ae9`. The two existing Afsm machines still own timing and retry.

- [Calendar and timeline](../../docs/behavior.md) use completed active intervals and local day boundaries. Breaks stay on the device.
- [Account service](../../mock-server/README.md) provides mutual friendships, current status, day and week comparisons and a points wallet. Use loopback or configure a separate HTTPS origin for accounts.
- [Study companions](../01-product/companion.md) are optional. Their names, designs and prices remain product assumptions.
- [0.2 verification](../05-qa/verification-report-2026-12-27.md) covers the original nine Android acceptance objects. See [open questions](open-questions.md) for hosting and launch.
- The [InApp MCP follow-up](../inapp-mcp.md) adds AC-10 and a separate test application. [Device results](../05-qa/inapp-mcp.md) cover guest checkpoints, per-device HTTP failures and the cost of preparing test state.
- M07 keeps the tool registrations process-wide and resolves the current StudyModel for each call. The Activity delegate is private.
- M08 adds [read-only comparison and single-device commands](../../docs/inapp-mcp.md#여러-에뮬레이터에서-확인하기) to the host client.
