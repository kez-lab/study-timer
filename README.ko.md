<p align="center">
  <img src="docs/assets/study-timer.svg" width="100%" alt="Study Timer">
</p>

<p align="center">
  <a href="README.md">English</a> &nbsp;·&nbsp; <strong>한국어</strong>
</p>

**공부 타이머**는 집중과 휴식을 번갈아 기록하는 Android 앱입니다. 혼자 쓸 때는 로그인 없이 시작할 수 있습니다. 친구를 추가하면 오늘과 이번 주에 얼마나 공부했는지, 지금 책을 펴고 있는지 함께 볼 수 있습니다.

<p align="center">
  <a href="docs/screenshots/v0.2/focus.png"><img width="23%" src="docs/screenshots/v0.2/focus.png" alt="집중 중 책을 읽는 모아"></a>
  <a href="docs/screenshots/v0.2/calendar.png"><img width="23%" src="docs/screenshots/v0.2/calendar.png" alt="공부한 날과 하루 타임라인"></a>
  <a href="docs/screenshots/v0.2/friends.png"><img width="23%" src="docs/screenshots/v0.2/friends.png" alt="오늘의 집중 시간과 공부 중, 휴식 중 상태"></a>
  <a href="docs/screenshots/v0.2/shop.png"><img width="23%" src="docs/screenshots/v0.2/shop.png" alt="공부 친구 네 명을 만나는 상점"></a>
</p>

[하루 기록](docs/screenshots/v0.2/timeline.png) · [수달 두리의 휴식](docs/screenshots/v0.2/rest.png) · [야간 모드](docs/screenshots/v0.2/night.png) · [화면과 검증 범위](docs/verification.md)

## 바로 시작하기

JDK 17 이상과 Android SDK 플랫폼 36 및 37.1을 설치하고 `ANDROID_HOME` 또는 `local.properties`의 `sdk.dir`을 설정합니다. 앱은 Android 8.0 이상에서 동작합니다.

```sh
git clone https://github.com/kez-lab/study-timer.git
cd study-timer
./scripts/prepare-afsm.sh
./gradlew :app:assembleDebug
```

Android Studio에서 **app**을 실행합니다. 처음에는 25분 집중과 5분 휴식으로 시작합니다. 바로 동작을 보려면 시간 버튼 옆의 슬라이더 아이콘에서 **10초로 체험하기 → 집중 시작**을 누릅니다.

- **계획**에서는 과목별 체크리스트와 학습 목표를 관리하고, 카드를 펼쳐 해당 시간으로 바로 집중 타이머를 시작할 수 있습니다.
- **기록**에서 파란 점이 찍힌 날을 누르면 그날의 집중과 휴식이 시간순으로 펼쳐집니다. 일시정지한 시간은 빠집니다.
- **상점**에서는 완료한 집중 1분마다 1P를 받습니다. 5P가 모이면 수달 두리를 미리 보고 구매한 뒤 함께할 수 있습니다. 캐릭터는 집중할 때 책을 읽고 쉴 때 컵을 듭니다. 표시를 끄면 책과 컵만 남습니다.
- 게스트 기록과 캐릭터는 기기에 남습니다. 로그인하면 해당 계정의 기록과 보유 목록을 따로 불러옵니다. 휴식 기록은 항상 해당 기기에만 남습니다.

## 두 기기로 공부하기

동일한 개발 서버를 사용합니다. 아래 기기 번호를 `adb devices` 결과에 맞게 바꿉니다. 서버에는 `scrypt`와 시간대 데이터가 있는 Python 3.9 이상이 필요합니다.

```sh
adb devices
adb -s emulator-5554 reverse tcp:8765 tcp:8765
adb -s emulator-5556 reverse tcp:8765 tcp:8765
python3 mock-server/server.py
```

1. 양쪽에서 **친구 → 로그인 · 회원가입 → 처음이라면 회원가입**으로 각각 다른 아이디와 닉네임을 만듭니다. 개발용 서버이므로 테스트 전용 비밀번호를 사용하세요.
2. 한쪽에서 **친구 추가**를 누르고 상대의 8자리 코드를 입력합니다. 상대가 **수락**하면 서로의 공부 시간과 상태가 보입니다.
3. 한 기기에서 집중을 시작하고 다른 기기에서 확인합니다. **오늘**과 **이번 주** 순위는 동기화한 집중 시간으로 계산합니다. 진행 중인 시간은 완료 후 반영됩니다.
4. 오른쪽 위 **내 계정**에서 닉네임을 바꾸거나 로그아웃합니다. 친구를 누르면 삭제할 수 있습니다.

기본 APK는 기기 내부의 `127.0.0.1:8765`로 연결됩니다. 별도 서비스에서 계정 기능을 쓰려면 [HTTPS 빌드 설정과 API 계약](mock-server/README.md)을 확인하세요. 이 저장소에서 운영 서버를 제공하지는 않습니다.

## 응답 유실 재현하기

위 서버를 종료하고 `python3 mock-server/server.py --fault drop-once`로 다시 시작합니다. 게스트로 집중을 마치면 서버가 첫 기록을 저장한 뒤 응답을 끊습니다. `curl -s http://127.0.0.1:8765/sessions`로 확인하고 **기록 → 다시 보내기**를 누릅니다. 같은 ID로 다시 전송해도 해당 기록은 한 건입니다. [동작 기준](docs/behavior.md)

## InApp MCP로 테스트하기

[InApp MCP](https://github.com/kez-lab/inapp-mcp) 0.3.0을 별도 `mcp` 빌드에 연결했습니다. 기존 앱과 나란히 설치하며 일반 디버그·릴리스에는 MCP가 들어가지 않습니다. 위 빌드 준비를 마치고 빈 테스트 에뮬레이터를 사용합니다.

```sh
./gradlew :app:assembleMcp
device=emulator-5554
android run --device="$device" --apks=app/build/outputs/apk/mcp/app-mcp.apk --activity=io.github.kezlab.studytimer.MainActivity
python3 scripts/check-mcp-device.py --device "$device"
```

이 검사는 임시 서버와 터널을 직접 준비합니다. 상점 5P 구매와 복원, 자정 기록, 10초 집중 후 전송 보류·실패·재시도를 한 번에 확인합니다. 수동으로 서버에 연결하기 전에 실행하세요.

[에뮬레이터가 여러 대라면](docs/inapp-mcp.md#여러-에뮬레이터에서-확인하기) `python3 scripts/study_mcp.py --all`로 타이머 상태를 비교하세요. `python3 scripts/study_mcp.py --device emulator-5556 demo`는 한 기기에서만 메뉴를 엽니다. 두 명령 모두 임시 포워딩을 자동으로 정리합니다.

[직접 조작하기](docs/inapp-mcp.md#직접-조작하기)의 연결을 마치면 `python3 scripts/study_mcp.py demo`에서 숫자로 테스트 조건을 바꿀 수 있습니다. [실측 결과와 스크린샷](wiki/05-qa/inapp-mcp.md)도 확인해 보세요.

## 라이브러리 사용 예와 검증

이 앱은 Kotlin 라이브러리와 Compose 최적화를 실제 기능에 적용하는 예제이기도 합니다. [Afsm](https://github.com/kez-lab/afsm)은 [타이머](app/afsm-graph/Timer.mmd)와 [전송](app/afsm-graph/Sync.mmd) 상태를 따로 관리합니다. [준비 스크립트](scripts/prepare-afsm.sh)가 [지정된 커밋](https://github.com/kez-lab/afsm/commit/a5dd8f6ccf3d333c2bf069df3b7d489f1aaced4d)을 프로젝트 안의 `.local/m2`에 빌드합니다. 기존 체크아웃이 있다면 `./scripts/prepare-afsm.sh ../Afsm`도 가능합니다.

- **계획 탭 Compose 리컴포지션 비교**: [`before-unoptimized`](https://github.com/kez-lab/study-timer/tree/before-unoptimized)와 [`after-optimized`](https://github.com/kez-lab/study-timer/tree/after-optimized) 태그([변경 비교](https://github.com/kez-lab/study-timer/compare/before-unoptimized...after-optimized))에서 50ms 타이머 스트림 분리, `computedStateOf`, `drawWithCache`, `Modifier.Node` 적용 전후 코드를 비교할 수 있습니다.

```sh
python3 scripts/check-study-timer.py
```

[인수 조건](specs/study-timer/spec.md)과 실제 결과를 비교하고 앱 검사, APK 생성, 상태 그래프와 서버 테스트를 실행합니다. 결과는 `build/reports/study-timer.json`에 저장됩니다. [기기 검증](docs/verification.md)은 따로 기록합니다.
