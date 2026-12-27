# 공부 타이머에서 InApp MCP 써보기

[InApp MCP](https://github.com/kez-lab/inapp-mcp) 코어 0.3.0을 별도의 `mcp` 빌드에 연결했다. 상점 구매 조건을 준비하거나 특정 기기의 업로드를 멈춰서 화면을 확인할 때 유용하다. [실측 결과와 화면](../wiki/05-qa/inapp-mcp.md)에서 기존 방식과 비교할 수 있다.

## 준비

JDK, SDK, Afsm은 [앱 빌드 안내](../README.ko.md#바로-시작하기)를 따른다. Android CLI, `adb`, Python 3이 필요하다. 다른 앱이 없는 테스트용 에뮬레이터에서 실행한다. 예시의 `emulator-5554`를 `adb devices`에 나온 기기 번호로 바꾼다.

```sh
./gradlew :app:assembleMcp
device=emulator-5554
android run --device="$device" --apks=app/build/outputs/apk/mcp/app-mcp.apk \
  --activity=io.github.kezlab.studytimer.MainActivity
```

런처에 **공부 타이머 MCP**가 생긴다. 일반 앱과 패키지, 저장소가 다르다. `studyApiOrigin`을 설정해도 이 빌드의 계정과 게스트 요청은 기기 안의 `127.0.0.1:8765`만 사용한다. 로그인 테스트에는 일회용 계정과 테스트 전용 숫자 비밀번호만 사용한다.

## 한 번에 확인하기

빈 게스트의 **타이머** 탭을 열고 별도의 서버나 터널을 연결하기 전에 실행한다.

```sh
python3 scripts/check-mcp-device.py --device "$device"
```

임시 SQLite 서버와 ADB 터널을 만들어 상점 구매와 복원, 자정 분할, 실제 10초 집중, 전송 보류, 503과 재시도를 검증한다. **다시 보내기**는 화면에서 직접 누른다. 정상 종료 시 원래 게스트 기록과 지갑을 복원하고 임시 서버와 터널을 정리한다. 이미 기기 포트 8765를 쓰고 있으면 기존 연결을 덮어쓰지 않는다. 실행 중에는 다른 조작을 피한다.

## 여러 에뮬레이터에서 확인하기

각 기기에서 위의 `android run`을 실행하고 **공부 타이머 MCP**를 화면에 띄워 둔다. 기기 번호는 `adb devices`로 확인한다. 두 앱 모두 기기 내부 포트 8787을 그대로 사용한다.

```sh
python3 scripts/study_mcp.py --all
python3 scripts/study_mcp.py --device emulator-5556 study_status
python3 scripts/study_mcp.py --device emulator-5556 demo
```

- `--all`은 에뮬레이터별로 `instanceId`와 `status`를 보여 준다. 앱이 닫혔거나 오프라인인 기기에는 `error`를 표시하고 나머지 결과도 출력한다. 대상이 없거나 하나라도 실패하면 종료 코드는 1이다. 변경 작업은 허용하지 않는다.
- `--device`는 선택한 기기에만 임시 포워딩을 연다. 메뉴에서 **2**를 선택하고 다른 터미널에서 `--all`을 실행하면 해당 게스트의 포인트만 5가 된다. **7**로 복원한 후 **0**으로 닫는다. 앱이 재시작되면 메뉴도 다시 연다.
- 기기가 여러 대일 때 개별 명령에는 `--device` 또는 기존 호스트 포트인 `--port 18787`을 하나만 지정한다. 기기 한 대에서는 기존 기본 포트 18787을 쓸 수 있다.
- 상태 확인과 게스트 기록 주입에는 API 서버가 필요 없다. 로그인이나 업로드를 비교하려면 아래 서버를 한 번 실행하고 각 기기에 `adb -s <기기번호> reverse --no-rebind tcp:8765 tcp:8765`를 설정한다. 기존 연결은 `adb -s <기기번호> reverse --list`로 먼저 확인한다. 임시 포워딩은 이 설정에 영향을 주지 않는다.

## 직접 조작하기

이미 앱과 두 터널, 서버가 실행 중이라면 마지막 메뉴 명령만 필요하다. 처음부터 연결하려면 터미널 하나에서 다음 서버를 실행해 둔다.

```sh
mkdir -p .local
python3 mock-server/server.py --port 8765 --db .local/mcp-demo.sqlite
```

두 번째 터미널에서 저장소 루트로 이동한다. `reverse`는 앱이 호스트의 테스트 API를 호출하는 경로다. `forward`는 호스트에서 기기 속 MCP를 호출하는 경로다.

```sh
device=emulator-5554
adb -s "$device" reverse --no-rebind tcp:8765 tcp:8765
adb -s "$device" forward --no-rebind tcp:18787 tcp:8787
python3 scripts/study_mcp.py --port 18787 demo
```

메뉴가 처음 열릴 때 게스트의 기록과 지갑을 `manual`에 저장한다. 같은 프로세스에서는 기존 저장점을 재사용한다. 각 실험을 마치면 **7**을 눌러 원래 상태로 돌아간다.

| 입력 | 기기에서 확인할 동작 |
| --- | --- |
| 1 | 현재 집중·휴식, 남은 시간, 미전송 건수, 잔액과 테스트 기록 수를 확인한다. |
| 2 | 상점에서 5P를 확인하고 두리를 구매한다. 0P와 두 종 보유를 확인한다. |
| 3 | 기록 탭에서 그제와 어제를 확인한다. 자정 전 2분, 자정 후 3분, 별도 휴식 1분이 표시된다. 월초에는 이전 달도 확인한다. |
| 4 | 다음 게스트 업로드만 503으로 실패시킨다. **시간 직접 설정 → 10초로 체험하기 → 집중 시작** 후 **기록 → 다시 보내기**를 누른다. |
| 5 → 6 | 5를 입력하고 10초 집중을 완료한다. ‘서버에 저장 중…’이 보일 때 6으로 보류를 풀면 503이 반환된다. 보류 한도는 30초다. |
| 7 | 저장 시점 이후의 게스트 기록과 구매를 되돌리고 모의 응답을 지운다. 서버에 이미 저장한 기록은 유지된다. |
| 0 | 메뉴를 닫는다. 앱과 서버, 미사용 규칙은 계속 실행된다. |

게스트 기록이 비어 있을 때만 2와 3을 쓸 수 있다. 로그인 중이거나 계정 처리 중, 타이머 실행·일시정지 중, 미전송 건이 남은 상태에서는 저장·주입·복원을 거부한다. 실패한 건은 서버 연결을 확인하고 다시 보낸다. 탭, 종료음 설정, 서버 데이터는 저장 범위에 들어가지 않는다. 프로세스가 종료되면 저장점은 사라지고 앱에 저장한 기록은 남는다. 테스트를 마치기 전에 **7**로 복원한다.

## MCP 클라이언트에서 호출하기

Streamable HTTP 주소는 `http://127.0.0.1:18787/mcp`다. `tools/list`로 도구를 검색하고 `tools/call`로 실행한다. 쓰기에는 `mcp_get_server_info`가 반환한 현재 프로세스의 `instanceId`를 `instance_id` 인자로 보낸다. 아래 클라이언트는 이 과정을 처리한다. 두 번째 기기는 다른 호스트 포트를 사용한다.

```sh
python3 scripts/study_mcp.py list
python3 scripts/study_mcp.py study_status
python3 scripts/study_mcp.py state_snapshot '{"name":"empty","overwrite":false}'
python3 scripts/study_mcp.py study_fixture '{"scenario":"shop"}'
python3 scripts/study_mcp.py state_restore '{"name":"empty"}'
python3 scripts/study_mcp.py api_set_mock '{"method":"PUT","path":"/sessions/{id}","statusCode":503,"times":1}'
python3 scripts/study_mcp.py api_get_logs
python3 scripts/study_mcp.py api_clear_mocks
```

- [앱 연결](../app/src/mcp/kotlin/io/github/kezlab/studytimer/McpApplication.kt)은 실행 중인 앱의 상태를 요약한다. 사용자 이름, 친구 코드, 개별 세션 ID, 인증 정보, 환경설정 원문을 도구로 제공하지 않는다.
- [네트워크](../app/src/mcp/kotlin/io/github/kezlab/studytimer/StudyNetwork.kt)는 `PUT /sessions/{id}`와 `POST /v1/dashboard` 두 경로만 다룬다. 게스트 업로드에는 실제 UUID 대신 위 별칭을 그대로 쓴다. 상태 코드 400~599만 주입할 수 있고 다른 값은 503으로 처리한다. 본문과 헤더는 무시한다. 실제 응답 유실은 기존 [drop-once 실험](../README.ko.md#응답-유실-재현하기)으로 확인한다.
- [테스트 기록](../app/src/mcp/kotlin/io/github/kezlab/studytimer/GuestCheckpoints.kt)은 완료된 집중 시간을 넣어 기존 포인트 계산을 거친다. 전송 큐에 들어가지 않도록 처리해 타임라인에 ‘동기화됨’으로 보인다. 서버에는 저장되지 않는다. `study_status.fixtureRows`로 구분한다.
- 같은 기기의 다른 앱도 루프백에 접근할 수 있다. `instance_id`는 프로세스 혼동을 줄이는 값이며 접근 비밀이 아니다. 외부 네트워크에 포트를 열지 않는다.

## 한 번 등록하고 호출할 때 읽기

[전용 Application](../app/src/mcp/kotlin/io/github/kezlab/studytimer/McpApplication.kt)이 서버 시작 전에 [등록 함수 두 개](../app/src/mcp/kotlin/io/github/kezlab/studytimer/StudyTools.kt)를 호출한다. 화면의 `app` 프로퍼티는 private으로 유지한다. 각 호출은 메인 스레드에서 현재 Activity의 ViewModelStore와 기본 키를 사용한다. 모델이 없으면 생성하지 않고 도구 오류를 돌려준다. 화면을 다시 열면 같은 도구가 현재 모델을 읽는다.

## 종료

직접 실행한 서버는 해당 터미널에서 Ctrl+C로 종료한다. 아래 명령은 이 실험에서 만든 터널과 테스트 앱만 닫는다.

```sh
adb -s "$device" forward --remove tcp:18787
adb -s "$device" reverse --remove tcp:8765
adb -s "$device" shell am force-stop io.github.kezlab.studytimer.mcp
```
