# 공부 타이머

[Afsm](https://github.com/kez-lab/afsm)으로 만든 Kotlin·Jetpack Compose 샘플 앱입니다. 집중과 휴식을 번갈아 재고, 오늘 마친 집중 시간과 횟수를 확인할 수 있습니다. 서버를 켜지 않아도 타이머와 기록은 그대로 동작합니다.

<p>
  <img src="docs/screenshots/focus.png" width="31%" alt="25분 집중 준비 화면">
  <img src="docs/screenshots/break.png" width="31%" alt="5분 휴식 준비 화면">
  <img src="docs/screenshots/retry.png" width="31%" alt="기기에 저장한 집중 기록 다시 보내기">
</p>

## 10초 체험

1. 분 단위 버튼 오른쪽의 조절 아이콘을 누르고 **10초로 체험하기**를 선택합니다.
2. **집중 시작**을 누릅니다. 시간이 다 되면 **오늘의 집중**에 10초 한 건이 쌓입니다.
3. **기록**을 엽니다. 서버가 꺼져 있었다면 나중에 연결하고 **다시 보내기**를 누르면 됩니다.

기본값은 집중 25분과 휴식 5분입니다. 각각 1~99분 사이로 바꿀 수 있습니다. 일시정지한 시간은 집중에 포함되지 않습니다. 휴식과 중간에 초기화한 구간은 집계에서 빠집니다.

## 앱 실행

Android SDK Platform 36(Afsm 빌드용)과 37.0(앱 빌드용), JDK 17 이상, Android 8.0 이상 기기 또는 에뮬레이터가 필요합니다. `ANDROID_HOME` 또는 `local.properties`의 `sdk.dir`에 SDK 경로를 지정합니다.

Afsm은 [검증한 커밋](https://github.com/kez-lab/afsm/commit/e5999d258b60437a68b79d3b9b8969fe9f63ef7a)의 `0.1.0`을 씁니다. 해당 커밋이 있는 Git 저장소를 준비하고 StudyTimer 루트에서 실행합니다.

```sh
# 옆 디렉터리에 Afsm이 없을 때만 실행
git clone https://github.com/kez-lab/afsm.git ../Afsm

./scripts/prepare-afsm.sh ../Afsm
./gradlew :app:assembleDebug
```

스크립트는 지정한 커밋을 임시 폴더에 풀고 라이브러리와 그래프 플러그인을 이 프로젝트의 `.local/m2`에 빌드합니다. Afsm 작업 폴더와 사용자 Maven 저장소를 수정하지 않습니다. 이후 Android Studio에서 StudyTimer를 열어 `app`을 실행합니다. 디버그 APK는 `app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다.

## 로컬 모의 서버

Python 3 표준 라이브러리와 SQLite를 사용합니다. 기기 한 대를 연결하고 StudyTimer 루트에서 실행합니다.

```sh
adb reverse tcp:8765 tcp:8765
python3 mock-server/server.py --fault drop-once
```

`drop-once`는 첫 요청에서 DB에 저장한 직후 연결을 끊습니다. 앱에서 **기록 → 다시 보내기**를 누르기 전과 후에 다른 터미널에서 목록을 조회해 보세요. 똑같은 ID로 재전송하므로 서버에는 한 건만 남습니다.

```sh
curl -s http://127.0.0.1:8765/sessions
```

- 정상 실행은 `--fault` 없이 시작합니다. `--fault fail-once`는 처음 한 번 저장 전에 503을 반환합니다.
- `--latency-ms 1200`은 저장 중 화면을 확인할 때 씁니다. `--db PATH`로 기본 파일 `mock-server/sessions.sqlite`를 변경할 수 있습니다.
- 서버는 컴퓨터의 `127.0.0.1`에만 바인딩합니다. 여러 기기가 있으면 `adb -s SERIAL reverse tcp:8765 tcp:8765`를 사용합니다.
- 종료할 때는 서버 터미널에서 Ctrl+C를 누르고 `adb reverse --remove tcp:8765`를 실행합니다.

## Afsm 코드 읽는 순서

| 파일 | 확인할 동작 |
| --- | --- |
| [TimerMachine.kt](app/src/main/kotlin/io/github/kezlab/studytimer/TimerMachine.kt) · [생성 그래프](app/afsm-graph/Timer.mmd) | 진행 상태 진입 시 종료 대기를 시작하고 이탈 시 취소합니다. 종료 시각을 지났을 때만 집중 기록을 만듭니다. |
| [TimerViewModel.kt](app/src/main/kotlin/io/github/kezlab/studytimer/TimerViewModel.kt) | 두 개의 `afsmHost`를 연결합니다. 실행 중이던 구간은 `Restore` 이벤트로 남은 시간을 다시 예약합니다. |
| [SyncMachine.kt](app/src/main/kotlin/io/github/kezlab/studytimer/SyncMachine.kt) · [생성 그래프](app/afsm-graph/Sync.mmd) | 미전송 기록을 순서대로 보냅니다. 실패해도 새 타이머를 시작할 수 있습니다. |
| [테스트](app/src/test/kotlin/io/github/kezlab/studytimer) | 순수 상태 전이, 가상 시간, 복구, 지연된 응답과 재시도를 확인합니다. |

```sh
./gradlew :app:check :app:verifyAfsmMmd
python3 -m unittest discover -s mock-server -v
```

상태 전이를 바꾸면 `./gradlew :app:updateAfsmMmd`로 그래프를 갱신하고 변경분을 검토합니다.

[동작 기준과 API](docs/behavior.md) · [실행 검증](docs/verification.md)
