<p align="center">
  <img src="docs/assets/study-timer.svg" width="100%" alt="공부 타이머 — Afsm과 Jetpack Compose로 만든 Android 샘플">
</p>

<p align="center">
  <a href="README.md">English</a> &nbsp;·&nbsp; <strong>한국어</strong>
  &nbsp; / &nbsp; <a href="#앱-실행">앱 실행</a> &nbsp;·&nbsp; <a href="#응답-유실-재현하기">모의 서버</a> &nbsp;·&nbsp; <a href="#afsm-코드-읽기">Afsm 코드</a>
</p>

**공부 타이머**는 Jetpack Compose와 [Afsm](https://github.com/kez-lab/afsm/blob/main/README.ko.md)으로 만든 Android 샘플입니다. 타이머와 기록 전송을 두 개의 상태 머신으로 나눴습니다. 오프라인에서도 집중을 마치고 바로 휴식을 시작할 수 있어요. 기록은 나중에 전송하면 됩니다.

<p align="center">
  <a href="docs/screenshots/focus.png"><img width="31%" src="docs/screenshots/focus.png" alt="25분 집중 준비"></a>
  <a href="docs/assets/focus-and-retry.gif"><picture><source media="(prefers-reduced-motion: reduce)" srcset="docs/screenshots/running.png"><img width="31%" src="docs/assets/focus-and-retry.gif" alt="10초 집중 후 서버 응답이 끊겨 다시 보내기로 동기화하는 과정"></picture></a>
  <a href="docs/screenshots/break.png"><img width="31%" src="docs/screenshots/break.png" alt="5분 휴식 준비"></a>
</p>

<p align="center">
  <a href="docs/assets/focus-and-retry.gif?raw=true">10초 집중과 재전송 크게 보기 (GIF)</a><br>
  <a href="docs/screenshots/night.png">다크 모드</a> &nbsp;·&nbsp; <a href="docs/screenshots/landscape.png">가로 화면</a>
</p>

## 앱 실행

JDK 17 이상, Android SDK Platform 36과 37.0, Android 8.0 이상 기기 또는 에뮬레이터가 필요합니다. `ANDROID_HOME` 또는 `local.properties`의 `sdk.dir`에 SDK 경로를 지정합니다.

```sh
git clone https://github.com/kez-lab/afsm-study-timer.git
cd afsm-study-timer
./scripts/prepare-afsm.sh
./gradlew :app:assembleDebug
```

Android Studio에서 프로젝트를 열고 **app**을 실행합니다. [준비 스크립트](scripts/prepare-afsm.sh)는 [Afsm 커밋 `e5999d2`](https://github.com/kez-lab/afsm/commit/e5999d258b60437a68b79d3b9b8969fe9f63ef7a)를 가져와 라이브러리와 그래프 플러그인을 프로젝트의 `.local/m2`에 빌드합니다. 로컬에 Afsm 저장소가 있으면 `./scripts/prepare-afsm.sh ../Afsm`처럼 경로를 지정할 수 있습니다.

**10초 체험**은 시간 선택 버튼 오른쪽의 조절 아이콘에서 시작합니다. **10초로 체험하기 → 집중 시작**을 누른 뒤 **기록**을 열어 보세요. 집중을 끝까지 마쳤을 때만 기록이 쌓입니다. 기본값은 집중 25분, 휴식 5분이고 각각 1~99분 사이로 바꿀 수 있습니다.

## 응답 유실 재현하기

기기 한 대를 연결하고 프로젝트 루트에서 실행합니다. 모의 서버는 Python 3 표준 라이브러리와 SQLite를 사용합니다.

```sh
adb reverse tcp:8765 tcp:8765
python3 mock-server/server.py --fault drop-once
```

1. 앞에서 오프라인으로 체험했다면 **기록 → 다시 보내기**를 누릅니다. 보낼 기록이 없다면 10초 집중을 한 번 마칩니다. 서버가 첫 요청을 저장하고 응답을 보내기 직전에 연결을 끊습니다.
2. 다른 터미널에서 `curl -s http://127.0.0.1:8765/sessions`를 실행합니다. 앱에 재시도 안내가 떠 있어도 서버에는 이미 기록이 있습니다.
3. **기록 → 다시 보내기**를 누르고 같은 명령으로 다시 조회합니다. 앱에는 **동기화됨**이 표시되고 서버에는 같은 ID의 기록이 한 건만 남습니다.

서버를 끝내려면 Ctrl+C를 누르고 `adb reverse --remove tcp:8765`를 실행합니다. [다른 실패 상황과 서버 옵션](mock-server/README.md)도 확인할 수 있습니다.

## Afsm 코드 읽기

- [TimerMachine](app/src/main/kotlin/io/github/kezlab/studytimer/TimerMachine.kt)은 `Running`에 들어가면 종료 대기를 시작하고 벗어나면 취소합니다. 종료 시각에 일시정지를 눌러도 완료로 처리합니다. [타이머 그래프](app/afsm-graph/Timer.mmd)
- [SyncMachine](app/src/main/kotlin/io/github/kezlab/studytimer/SyncMachine.kt)은 오래된 미전송 기록부터 보냅니다. 실패한 기록은 같은 ID로 대기열 맨 앞에 남습니다. [전송 그래프](app/afsm-graph/Sync.mmd)
- [TimerViewModel](app/src/main/kotlin/io/github/kezlab/studytimer/TimerViewModel.kt)은 두 머신을 연결합니다. 앱을 다시 열면 `Restore`로 남은 시간을 복구하고, 이미 끝났다면 원래 종료 시각으로 기록합니다.

진행 중에는 화면을 켜 두고 앱이 보이는 동안 종료음을 냅니다. 앱을 닫으면 다시 열 때 경과한 시간을 반영합니다. 백그라운드 알람은 예약하지 않습니다.

## 검증

```sh
./gradlew :app:check :app:verifyAfsmMmd
python3 -m unittest discover -s mock-server -v
```

상태 전이를 바꾼 뒤 `./gradlew :app:updateAfsmMmd`로 그래프를 갱신하고 변경분을 검토합니다.

[동작 기준과 API](docs/behavior.md) · [앱 테스트](app/src/test/kotlin/io/github/kezlab/studytimer) · [에뮬레이터 검증 기록](docs/verification.md)
