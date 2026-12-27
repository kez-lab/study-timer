# Android verification · 2026-12-27

[ST-20261227 observations](../../raw/verification/2026-12-27-study-timer/README.md) · [Plan](../../specs/study-timer/tasks.md) · [Full walkthrough](../../docs/verification.md)

At `ce8d134` all nine acceptance objects matched. The JVM suite passed 31 tests, the HTTP suite passed 17, both graphs matched and the APK signature verified. An independent extraction using a clean project-local Afsm build produced an identical results file. Two optional dependency upgrades remain.

Two isolated API 36 emulator instances exercised different accounts against one loopback service. They covered the 0.1 upgrade, interrupted focus, local rest, loss of an upload response, account separation, friend permissions, state expiry, completed time, unlocks, purchase, selection and recovery. Durations on the monthly calendar illustration come from explicit test inputs. Five-minute reward runs used the unmodified clock.

The mobile-sdd proposal remains a proposal needing human review. The local checker evaluates this repository's Android contract. It supplies neither a human signature nor an iOS result. No public endpoint, physical device or commercial economy was evaluated.
