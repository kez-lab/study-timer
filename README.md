<p align="center">
  <img src="docs/assets/study-timer.svg" width="100%" alt="Study Timer">
</p>

<p align="center">
  <strong>English</strong> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a>
</p>

**Study Timer** is an Android app for focused work and breaks. Start offline, revisit a day on the calendar, or invite a friend to compare study time. Your companion reads while you focus and takes a break with you.

<p align="center">
  <a href="docs/screenshots/v0.2/focus.png"><img width="23%" src="docs/screenshots/v0.2/focus.png" alt="Reading during focus"></a>
  <a href="docs/screenshots/v0.2/calendar.png"><img width="23%" src="docs/screenshots/v0.2/calendar.png" alt="Study days and a daily timeline"></a>
  <a href="docs/screenshots/v0.2/friends.png"><img width="23%" src="docs/screenshots/v0.2/friends.png" alt="Daily standings with study and break status"></a>
  <a href="docs/screenshots/v0.2/shop.png"><img width="23%" src="docs/screenshots/v0.2/shop.png" alt="Four study companions"></a>
</p>

[Daily timeline](docs/screenshots/v0.2/timeline.png) · [An otter on a break](docs/screenshots/v0.2/rest.png) · [Dark mode](docs/screenshots/v0.2/night.png) · [Emulator evidence](docs/verification.md)

## Quick start

Use JDK 17 or newer, Android SDK Platforms 36 and 37.1, and an Android 8.0+ device or emulator. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```sh
git clone https://github.com/kez-lab/study-timer.git
cd study-timer
./scripts/prepare-afsm.sh
./gradlew :app:assembleDebug
```

Run **app** from Android Studio. The interface is in Korean. The default is 25 minutes of focus and 5 minutes of rest. For a quick trial, tap the sliders, choose **10초로 체험하기** (10-second demo), then **집중 시작** (Start focus).

- **계획** (Plan) manages study goals and expandable subject checklists synced live with the focus timer.
- **기록** (History) marks study dates. Tap a date to see the active intervals, breaks, count and total. Pauses leave gaps.
- **상점** (Shop) awards one point per accumulated minute of completed focus. At five points, preview and buy 두리 the otter. Pick a companion or switch back to the book and cup.
- Guest progress stays on the device. Signing in opens a separate account history and collection. Completed breaks always stay on the device.

## Study with a friend

Connect two devices to the same local service. Replace the example serials below with the ones from `adb devices`. Use Python 3.9+ with `hashlib.scrypt` and time zone data.

```sh
adb devices
adb -s emulator-5554 reverse tcp:8765 tcp:8765
adb -s emulator-5556 reverse tcp:8765 tcp:8765
python3 mock-server/server.py
```

1. On each device, choose **친구 → 로그인 · 회원가입 → 처음이라면 회원가입**. Pick different login IDs, a nickname and a disposable test password.
2. Choose **친구 추가** (Add friend) and enter the other device's eight-digit code. The recipient taps **수락** (Accept) to enable sharing.
3. Start focus or rest on one device and watch the other. **오늘** (Today) and **이번 주** (This week) compare completed, synced focus. An active timer changes presence before it adds time.
4. Use **내 계정** (Account) to change the nickname or sign out. Tap a friend to remove them.

The default app connects to device loopback at `127.0.0.1:8765`. No hosted service comes with the APK. See the [local API, HTTPS build option and cleanup](mock-server/README.md).

## Try a lost response

Stop the service and restart with `python3 mock-server/server.py --fault drop-once`. Finish a guest focus session. The first upload commits before the connection closes. Check `curl -s http://127.0.0.1:8765/sessions`, tap **기록 → 다시 보내기** (Retry), and check again. The server keeps one row per ID.

## Library examples

Study Timer shows how Kotlin libraries work in a Compose app. [Afsm](https://github.com/kez-lab/afsm) runs two independent state machines.

- [TimerMachine](app/src/main/kotlin/io/github/kezlab/studytimer/TimerMachine.kt) owns the cancellable deadline, pause and recovery. [Timer graph](app/afsm-graph/Timer.mmd)
- [SyncMachine](app/src/main/kotlin/io/github/kezlab/studytimer/SyncMachine.kt) keeps the oldest pending focus at the front of the queue. [Sync graph](app/afsm-graph/Sync.mmd)
- [TimerViewModel](app/src/main/kotlin/io/github/kezlab/studytimer/TimerViewModel.kt) persists a completion before sending it. [StudyModel](app/src/main/kotlin/io/github/kezlab/studytimer/StudyModel.kt) binds both machines to one account at a time.

The [setup script](scripts/prepare-afsm.sh) builds [Afsm at `a5dd8f6`](https://github.com/kez-lab/afsm/commit/a5dd8f6ccf3d333c2bf069df3b7d489f1aaced4d) and its graph plugin into `.local/m2`. Use `./scripts/prepare-afsm.sh ../Afsm` to start from a local checkout.

For Compose recomposition profiling on the **계획** (Plan) tab, compare [`before-unoptimized`](https://github.com/kez-lab/study-timer/tree/before-unoptimized) and [`after-optimized`](https://github.com/kez-lab/study-timer/tree/after-optimized) ([diff](https://github.com/kez-lab/study-timer/compare/before-unoptimized...after-optimized)).

## Try InApp MCP

The optional [InApp MCP](https://github.com/kez-lab/inapp-mcp) 0.3.0 example uses its own debuggable package, `io.github.kezlab.studytimer.mcp`. Ordinary debug and release builds contain no MCP runtime. Use a disposable emulator, Android CLI, ADB and Python 3 after the build setup above.

```sh
./gradlew :app:assembleMcp
device=emulator-5554
android run --device="$device" --apks=app/build/outputs/apk/mcp/app-mcp.apk --activity=io.github.kezlab.studytimer.MainActivity
python3 scripts/check-mcp-device.py --device "$device"
```

Run this on the empty guest timer before setting up manual tunnels. The script starts a temporary server, checks a 5 P purchase and restore, then holds a real ten-second guest upload, releases a 503 and verifies the UI retry against SQLite. It removes its tunnels on exit.

With [multiple emulators](docs/inapp-mcp.md#여러-에뮬레이터에서-확인하기), run `python3 scripts/study_mcp.py --all` to compare timer states or `python3 scripts/study_mcp.py --device emulator-5556 demo` for a single guest. The client creates temporary forwards.

For interactive use, [connect the two ports and open the menu](docs/inapp-mcp.md#직접-조작하기). The [HTTP adapter](app/src/mcp/kotlin/io/github/kezlab/studytimer/StudyNetwork.kt) exposes guest upload and dashboard faults with metadata-only logs. [Guest checkpoints](app/src/mcp/kotlin/io/github/kezlab/studytimer/GuestCheckpoints.kt) stay in the app process. [Device measurements and screenshots](wiki/05-qa/inapp-mcp.md) separate setup savings from real elapsed time.

## Verification

```sh
python3 scripts/check-study-timer.py
```

The checker runs Android and server tests, verifies the graphs, and checks variant isolation in runtime dependencies and all three APKs. It compares measured values with the [sourced scenarios](wiki/study-timer.md) and writes `build/reports/study-timer.json`. After changing a transition, run `./gradlew :app:updateAfsmMmd` and review the diff.

[Acceptance criteria](specs/study-timer/spec.md) · [Behavior](docs/behavior.md) · [Device walkthrough](docs/verification.md) · [Companion design](wiki/01-product/companion.md)
