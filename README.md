<p align="center">
  <img src="docs/assets/study-timer.svg" width="100%" alt="Study Timer — An Afsm sample for Jetpack Compose">
</p>

<p align="center">
  <strong>English</strong> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a>
  &nbsp; / &nbsp; <a href="#quick-start">Quick start</a> &nbsp;·&nbsp; <a href="#try-a-lost-response">Mock server</a> &nbsp;·&nbsp; <a href="#inside-the-app">Afsm code</a>
</p>

**Study Timer** is an Android sample built with Jetpack Compose and [Afsm](https://github.com/kez-lab/afsm). Separate state machines run the timer and sync completed sessions. You can finish a focus session offline, start your break, and send the record later.

<p align="center">
  <a href="docs/screenshots/focus.png"><img width="31%" src="docs/screenshots/focus.png" alt="Focus mode with a 25-minute preset"></a>
  <a href="docs/assets/focus-and-retry.gif"><picture><source media="(prefers-reduced-motion: reduce)" srcset="docs/screenshots/running.png"><img width="31%" src="docs/assets/focus-and-retry.gif" alt="A 10-second session finishes, loses the first server response and syncs after a retry"></picture></a>
  <a href="docs/screenshots/break.png"><img width="31%" src="docs/screenshots/break.png" alt="Break mode with a 5-minute preset"></a>
</p>

<p align="center">
  <a href="docs/assets/focus-and-retry.gif?raw=true">10-second focus and retry · Full GIF</a><br>
  <a href="docs/screenshots/night.png">Dark mode</a> &nbsp;·&nbsp; <a href="docs/screenshots/landscape.png">Landscape</a>
</p>

## Quick start

Use JDK 17 or newer, Android SDK Platforms 36 and 37.0, and a device or emulator running Android 8.0+. Set `ANDROID_HOME` or add `sdk.dir` to `local.properties`.

```sh
git clone https://github.com/kez-lab/afsm-study-timer.git
cd afsm-study-timer
./scripts/prepare-afsm.sh
./gradlew :app:assembleDebug
```

Open the project in Android Studio and run **app**. The [setup script](scripts/prepare-afsm.sh) fetches [Afsm at `a5dd8f6`](https://github.com/kez-lab/afsm/commit/a5dd8f6ccf3d333c2bf069df3b7d489f1aaced4d) and builds the library and graph plugin into `.local/m2`. To use an existing checkout, run `./scripts/prepare-afsm.sh ../Afsm` instead.

**Try it in 10 seconds.** The app is in Korean. Tap the sliders next to the presets, choose **10초로 체험하기** (10-second demo), then **집중 시작** (Start focus). Open **기록** (History) to see the result. Only completed focus sessions count.

## Try a lost response

With one Android device connected, run these commands from the project root. The mock server uses Python 3 and SQLite with no extra packages.

```sh
adb reverse tcp:8765 tcp:8765
python3 mock-server/server.py --fault drop-once
```

1. If you tried the demo offline, open **기록** (History) and tap **다시 보내기** (Retry). If nothing is pending, finish a 10-second focus session. The server saves the first request and closes the connection before replying.
2. Run `curl -s http://127.0.0.1:8765/sessions` in another terminal. The saved record is already there.
3. In **기록**, tap **다시 보내기** and repeat the query. The app shows **동기화됨** (Synced) and the server still has one row for that ID.

[Mock API, other failures and cleanup](mock-server/README.md)

## Inside the app

- [TimerMachine](app/src/main/kotlin/io/github/kezlab/studytimer/TimerMachine.kt) starts a cancellable deadline on entry to `Running`. A pause at the deadline counts as completion. [Timer graph](app/afsm-graph/Timer.mmd)
- [SyncMachine](app/src/main/kotlin/io/github/kezlab/studytimer/SyncMachine.kt) sends the oldest pending session first. A failed request keeps its ID and place in the queue. [Sync graph](app/afsm-graph/Sync.mmd)
- [TimerViewModel](app/src/main/kotlin/io/github/kezlab/studytimer/TimerViewModel.kt) connects the two hosts. After process death, `Restore` re-arms the timer or records the original finish time.

The timer keeps the screen awake while running. The end tone works in the foreground. If the app is closed, it catches up on the next launch. There is no background alarm.

## Verification

```sh
./gradlew :app:check :app:verifyAfsmMmd
python3 -m unittest discover -s mock-server -v
```

After changing a transition, run `./gradlew :app:updateAfsmMmd` and review the graph diff. The [app tests](app/src/test/kotlin/io/github/kezlab/studytimer) cover pause and resume, process recovery, slow uploads and response validation. See also the [emulator walkthrough in Korean](docs/verification.md).
