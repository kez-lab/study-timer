# Study Timer development server

The Python service listens on `127.0.0.1` and persists state in SQLite. Several connected Android devices can share this process. Use disposable data. The unauthenticated guest fixture and signed-in accounts use different tables and routes.

[Android setup](../README.md#quick-start) · [두 기기로 공부하기](../README.ko.md#두-기기로-공부하기) · [동작 기준](../docs/behavior.md)

## Running locally

Use Python 3.9+ with OpenSSL-backed `hashlib.scrypt` and an IANA time zone database. From the repository root, with a single attached device, run the following.

```sh
adb reverse tcp:8765 tcp:8765
python3 mock-server/server.py
```

With two devices, use `adb -s SERIAL reverse tcp:8765 tcp:8765` for each. If host port 8765 is busy, use `--port 18765` and `adb -s SERIAL reverse tcp:8765 tcp:18765`. Set `--db PATH` for an isolated run. The default is `mock-server/sessions.sqlite`. Stop with Ctrl+C and run `adb -s SERIAL reverse --remove tcp:8765` for each device. Remove only the disposable database you created when finished.

## Using a separate account service

To connect phones without reverse tunnels, supply your own compatible HTTPS service and set its origin when building. The example below is a placeholder.

```sh
./gradlew -PstudyApiOrigin=https://timer.example.org :app:assembleDebug
```

The build rejects custom HTTP origins, credentials, paths, queries and fragments. The client disables redirects. Credentials, notebooks and inventory are scoped to the account service. Guest traffic always stays on device loopback. This repository provides no remote deployment. Keep this development server local. A public service needs operational controls including rate limits, abuse handling, recovery, deletion and independent validation of study claims.

## Account routes

Use JSON. Registration and login return `token` and `profile`. Other routes require `Authorization: Bearer <token>`. The owner always comes from the session.

| Route | Request and result |
| --- | --- |
| `POST /v1/register` | `login`, `password`, `nickname`. Returns 201. Duplicate login returns 409. |
| `POST /v1/login` | `login` and `password`. Returns a new session or 401. |
| `POST /v1/logout` | `{}` revokes that device's session. An offline logout clears local access first. If revocation cannot reach the service, its session may last until expiry. |
| `POST /v1/nickname` | `nickname` updates the public display name. |
| `POST /v1/friends` | `{"action":"request","code":"22222222"}` uses an example code. For `accept`, `decline`, `cancel` or `remove`, supply the other person's `id` in place of `code`. Only the recipient can accept or decline. |
| `POST /v1/dashboard` | `activity` is `studying`, `resting` or `idle`. Supply `remainingMs` and `zone`, e.g. `Asia/Seoul`. Returns the owner's profile, requests and wallet, plus self and accepted friends' summaries. |
| `GET /v1/sessions` | The owner's completed focus sessions, in ascending finish order. |
| `PUT /v1/sessions/{id}` | The focus payload below, with optional active spans. New records return 201, exact retries return 200 and conflicting retries return 409. |
| `POST /v1/shop` | `action` is `buy` or `equip`. `character` is `bunny`, `otter`, `owl` or `fox`. Returns the updated wallet. Prices and ownership are checked within a transaction. |

Login IDs are case-insensitive ASCII letters, digits or underscores, 4–24 characters. Passwords contain 8–128 characters. Nicknames allow 1–16 letters, digits, spaces, underscores or hyphens, including at least one letter or digit. The server uses a unique salt and [scrypt](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) with N = 32768, r = 8, p = 3. It stores digests of [opaque session tokens](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html) which expire in 30 days. The app encrypts the saved sign-in using a key in the [Android Keystore](https://developer.android.com/privacy-and-security/keystore).

A focus ID is a lowercase UUID. `seconds` is an integer from 1 to 5940. `endedAtMs` is a positive Unix timestamp in milliseconds. Account uploads allow up to 60 seconds of clock skew into the future. If supplied, `spans` has 1–1024 ordered non-overlapping intervals ending at `endedAtMs` and totaling exactly `seconds`. Omitting spans describes one continuous focus.

```json
{
  "seconds": 10,
  "endedAtMs": 1797800000000,
  "spans": [
    {"startMs": 1797799985000, "endMs": 1797799990000},
    {"startMs": 1797799995000, "endMs": 1797800000000}
  ]
}
```

## Guest queue and fault injection

The **guest** route accepts only `seconds` and `endedAtMs`. The app keeps any pauses on the device. Anyone with access to the local server can inspect the guest fixture. The guest list never includes account uploads.

| Option | Effect |
| --- | --- |
| `--fault fail-once` | The first matching upload fails with 503 before a write. |
| `--fault drop-once` | The first matching successful upload commits, then loses the reply. |
| `--latency-ms 1200` | Each upload waits while the timer can start the next interval. |

Both upload routes use the same one-shot fault. Restarting resets it. To try a guest replay, start with `--fault drop-once` and run the PUT twice.

```sh
base=http://127.0.0.1:8765
id=683c468f-7b41-4cd1-b018-a9638113359c
curl -i -X PUT "$base/sessions/$id" -H 'Content-Type: application/json' \
  -d '{"seconds":1500,"endedAtMs":1797800000000}'
curl -s "$base/sessions/$id"
curl -s "$base/sessions"
```

The second PUT returns the same row with 200. GET returns records newest first. An unknown ID returns 404.

## Tests

```sh
python3 -m unittest discover -s mock-server -v
```

The [guest](test_server.py) and [account](test_social.py) tests open temporary databases and ephemeral loopback ports.
