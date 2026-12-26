# Decisions

## 2026-12-27 · ST-20261227

- Keep Android identity, the existing dial and Afsm integration. Rename the GitHub repository to `study-timer`. Future libraries use their own examples in the documentation.
- Separate guest and signed-in data. Extend the included SQLite loopback server to provide shared state for multiple devices. Only accepted peers see summaries.
- Adopt actual active intervals and local calendar boundaries for history. Prior records have duration and end only, so infer a contiguous interval.
- Adopt the [companion concept](../01-product/companion.md) as a reversible product experiment. Defer any payments and subsequent library integration.

## 2026-12-27 · Connecting separate devices

The first two-emulator walk-through used a single loopback service through two reverse tunnels. For AC-04–07 also support a developer-supplied HTTPS origin for account endpoints. Keep guest demo traffic on loopback and credentials isolated by origin. Hosting, exposure of the test service to the internet and operational hardening are out of scope.
