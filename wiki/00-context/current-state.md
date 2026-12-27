# Current state

Study Timer 0.2.0 is a Kotlin/Compose Android app and a home for library examples. The repository is [kez-lab/study-timer](https://github.com/kez-lab/study-timer). It preserves the application ID and guest notebook from `7194ae9`. The two existing Afsm machines still own timing and retry.

- [Calendar and timeline](../../docs/behavior.md) use completed active intervals and local day boundaries. Breaks stay on the device.
- [Account service](../../mock-server/README.md) provides mutual friendships, current status, day and week comparisons and a points wallet. Use loopback or configure a separate HTTPS origin for accounts.
- [Study companions](../01-product/companion.md) are optional. Their names, designs and prices remain product assumptions.
- [Verification](../05-qa/verification-report-2026-12-27.md) covers the nine Android acceptance objects and two emulators. Hosting, a commercial launch and InApp MCP are separate decisions. See [open questions](open-questions.md).
