"""ST-20261227. Exercise access boundaries through real sockets, including concurrent replay."""
import http.client
import json
import sqlite3
import tempfile
import threading
import unittest
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path

from server import make_server


def utc(text):
    return int(datetime.fromisoformat(text).replace(tzinfo=timezone.utc).timestamp() * 1000)


class SocialTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.db = Path(directory.name) / "study.sqlite"
        self.now = utc("2026-12-23T12:00")
        self.server = make_server(0, self.db, clock=lambda: self.now)
        thread = threading.Thread(target=self.server.serve_forever, args=(0.01,), daemon=True)
        thread.start()
        self.addCleanup(thread.join, 1)
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.alice = self.register("alice", "가을")
        self.bob = self.register("bobby", "여름")

    def call(self, who, path, body=None, method=None):
        conn = http.client.HTTPConnection(*self.server.server_address, timeout=8)
        try:
            headers = {"Content-Type": "application/json"}
            if who:
                headers["Authorization"] = "Bearer " + who["token"]
            data = None if body is None else json.dumps(body).encode()
            conn.request(method or ("GET" if data is None else "POST"), "/v1/" + path, data, headers)
            response = conn.getresponse()
            return response.status, json.loads(response.read())
        finally:
            conn.close()

    def credentials(self, login):
        return {"login": login, "password": "12341234"}

    def register(self, login, nickname):
        status, account = self.call(None, "register", dict(self.credentials(login), nickname=nickname))
        self.assertEqual(status, 201, account)
        return account

    def board(self, who, state="idle", remaining=0, zone="UTC"):
        status, board = self.call(who, "dashboard", dict(activity=state, remainingMs=remaining, zone=zone))
        self.assertEqual(status, 200, board)
        return board

    def friend(self, sender, person, action="request"):
        field = "code" if action == "request" else "id"
        return self.call(sender, "friends", {"action": action, field: person["profile"][field]})[0]

    def connect(self):
        self.assertEqual(self.friend(self.alice, self.bob), 200)
        self.assertEqual(self.friend(self.bob, self.alice, "accept"), 200)

    def save(self, who, seconds, end=None, key=None, spans=None):
        record = dict(seconds=seconds, endedAtMs=end or self.now)
        if spans is not None:
            record["spans"] = spans
        return self.call(who, "sessions/" + (key or str(uuid.uuid4())), record, "PUT")

    def test_credentials_logout_and_token_expiry(self):
        creds = self.credentials("alice")
        self.assertEqual(self.call(None, "register", dict(creds, nickname="이름"))[0], 409)
        for nickname in (" ", "홍\n길동", "a" * 30, None):
            self.assertEqual(self.call(None, "register", dict(self.credentials("other"), nickname=nickname))[0], 400)
        self.assertEqual(self.call(None, "login", dict(creds, password="43214321"))[0], 401)
        self.assertEqual(self.call(None, "sessions")[0], 401)
        self.assertEqual(self.call(self.alice, "nickname", {"nickname": "봄날"})[0], 200)
        self.assertEqual(self.save(self.alice, 60)[0], 201)
        self.assertEqual(self.call(self.alice, "logout", {})[0], 200)
        old_status, _ = self.call(self.alice, "sessions")
        self.assertEqual(old_status, 401)
        status, others = self.call(self.bob, "sessions")
        self.assertEqual((status, others), (200, []))
        self.observation = ("AC-05", dict(oldTokenStatus=old_status, otherUsersEntries=len(others)))
        status, again = self.call(None, "login", creds)
        self.assertEqual(status, 200)
        self.assertEqual(again["profile"]["nickname"], "봄날")
        self.assertNotEqual(again["token"], self.alice["token"])
        self.assertNotIn(again["token"].encode(), self.db.read_bytes())
        self.assertNotIn(creds["password"].encode(), self.db.read_bytes())
        self.now += 32 * 86_400_000
        self.assertEqual(self.call(again, "sessions")[0], 401)

    def test_mutual_consent_and_removal(self):
        a, b = self.alice, self.bob
        self.assertEqual(self.friend(a, a), 400)
        self.assertEqual(self.friend(a, b), 200)
        self.assertEqual(self.friend(a, b), 409)
        self.assertEqual(self.friend(a, b, "accept"), 403)
        pending = self.board(b)
        self.assertEqual(len(pending["members"]), 1)
        self.assertEqual(pending["incoming"], [{"nickname": "가을", "id": a["profile"]["id"]}])
        self.assertEqual(self.friend(b, a, "decline"), 200)
        self.assertEqual(self.friend(a, b), 200)
        self.assertEqual(self.friend(a, b, "cancel"), 200)
        self.connect()
        board = self.board(b)
        self.assertEqual(len(board["members"]), 2)
        self.assertNotIn(a["profile"]["code"], json.dumps(board))
        self.assertNotIn("alice", json.dumps(board))
        self.assertEqual(self.friend(a, b, "remove"), 200)
        removed = self.board(b)
        self.assertEqual(len(removed["members"]), 1)
        self.assertEqual(len(self.board(a)["members"]), 1)

        def visible(snapshot):
            return any(r["id"] == a["profile"]["id"] for r in snapshot["members"])
        self.observation = ("AC-04", dict(visibleBefore=visible(pending), visibleAfter=visible(board),
                                          visibleAfterRemoval=visible(removed)))

    def test_private_intervals_and_replay(self):
        a, b = self.alice, self.bob
        self.connect()
        key = str(uuid.uuid4())
        record = self.save(a, 60, key=key)
        self.assertEqual(record[0], 201)
        self.assertEqual(self.save(a, 60, key=key), (200, record[1]))
        self.assertEqual(self.save(a, 61, key=key)[0], 409)
        self.assertEqual(self.call(a, "sessions"), (200, [record[1]]))
        self.assertEqual(self.call(b, "sessions"), (200, []))
        with sqlite3.connect(self.db) as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM sessions").fetchone()[0], 0)
        self.assertEqual(self.board(a)["wallet"]["points"], 1)
        self.assertEqual(self.board(b)["wallet"]["points"], 0)

    def test_week_and_midnight_in_viewer_zone(self):
        self.connect()
        a, b = self.alice, self.bob
        self.assertEqual(self.save(a, 1500, utc("2026-12-23T01:00"))[0], 201)
        self.assertEqual(self.save(a, 3600, utc("2026-12-19T01:00"))[0], 201)
        self.assertEqual(self.save(b, 1200, utc("2026-12-23T00:10"))[0], 201)
        self.assertEqual(self.save(b, 1800, utc("2026-12-21T00:15"))[0], 201)
        self.friend(self.register("carol", "겨울"), a)
        rows = self.board(a)["members"]
        self.assertEqual(sorted((r["todayMs"], r["weekMs"]) for r in rows),
                         [(600_000, 2_100_000), (1_500_000, 1_500_000)])
        top, second = sorted((r["todayMs"] for r in rows), reverse=True)
        self.observation = ("AC-06", dict(leadingSeconds=top // 1000, otherSeconds=second // 1000,
                                          visibleRows=len(rows)))
        rows = self.board(a, zone="Asia/Seoul")["members"]
        self.assertEqual(sorted(r["todayMs"] for r in rows), [1_200_000, 1_500_000])

    def test_presence_and_expiry(self):
        self.connect()
        a, b = self.alice, self.bob

        def observed():
            return next(r["state"] for r in self.board(a)["members"] if r["id"] == b["profile"]["id"])
        self.board(b, "studying", 60_000)
        focus = observed()
        self.assertEqual(focus, "studying")
        self.board(b)
        self.assertEqual(observed(), "idle")
        self.board(b, "resting", 5_000)
        rest = observed()
        self.assertEqual(rest, "resting")
        self.now += 5_001
        self.assertEqual(observed(), "idle")
        self.now += 26_000
        expired = observed()
        self.assertEqual(expired, "offline")
        self.observation = ("AC-07", dict(focus=focus, rest=rest, expired=expired))
        self.board(b, "studying", 60_000)
        self.call(b, "logout", {})
        self.assertEqual(observed(), "offline")

    def test_no_double_credit_for_overlaps_and_lost_response(self):
        a = self.alice
        key = str(uuid.uuid4())
        self.server.fault = "drop-once"
        with self.assertRaises(http.client.RemoteDisconnected):
            self.save(a, 90, key=key)
        self.assertEqual(self.save(a, 90, key=key)[0], 200)
        self.assertEqual(self.save(a, 90, self.now - 30_000)[0], 201)
        board = self.board(a)
        self.assertEqual(board["wallet"]["points"], 2)
        self.assertEqual(board["members"][0]["todayMs"], 120_000)

    def test_pause_gaps_and_invalid_intervals(self):
        a = self.alice
        midnight = utc("2026-12-23T00:00")
        spans = [{"startMs": midnight - 60_000, "endMs": midnight - 30_000},
                 {"startMs": midnight + 10_000, "endMs": midnight + 40_000}]
        for bad in ([], [{}], spans[::-1], spans[:1], "wrong"):
            self.assertEqual(self.save(a, 60, midnight + 40_000, spans=bad)[0], 400)
        self.assertEqual(self.save(a, 60, midnight + 40_000, spans=spans)[0], 201)
        row = self.board(a)["members"][0]
        self.assertEqual((row["todayMs"], row["weekMs"]), (30_000, 60_000))
        self.assertEqual(self.call(a, "sessions")[1][0]["spans"], spans)
        self.assertEqual(self.save(a, 60, self.now + 120_000)[0], 400)

    def test_shop_concurrent_purchase_and_equip(self):
        a = self.alice

        def buy(character="otter"):
            return self.call(a, "shop", dict(action="buy", character=character))
        self.assertEqual(buy()[0], 409)
        self.assertEqual(buy("fake")[0], 400)
        self.assertEqual(self.call(a, "shop", dict(action="equip", character="otter"))[0], 403)
        self.assertEqual(self.save(a, 299)[0], 201)
        self.assertEqual(self.board(a)["wallet"]["points"], 4)
        self.assertEqual(self.save(a, 1, self.now - 299_000)[0], 201)
        balance = self.board(a)["wallet"]["points"]
        with ThreadPoolExecutor(4) as pool:
            purchases = list(pool.map(lambda _: buy(), range(4)))
        self.assertEqual([p[0] for p in purchases], [200] * 4)
        wallet = self.board(a)["wallet"]
        self.assertEqual(wallet["points"], 0)
        self.assertEqual(wallet["owned"].count("otter"), 1)
        self.observation = ("AC-08", dict(spent=balance - purchases[0][1]["points"],
                                          duplicateCharge=purchases[0][1]["points"] - wallet["points"]))
        self.assertEqual(self.call(a, "shop", dict(action="equip", character="otter"))[0], 200)
        self.assertEqual(self.board(a)["wallet"]["equipped"], "otter")
        self.assertNotIn("otter", self.board(self.bob)["wallet"]["owned"])

    def test_idle_device_does_not_mask_another_timer(self):
        self.connect()
        a, b = self.alice, self.bob
        status, spare = self.call(None, "login", self.credentials("bobby"))
        self.assertEqual(status, 200)

        def peer_state():
            return next(r["state"] for r in self.board(a)["members"] if r["id"] == b["profile"]["id"])

        self.board(b, "studying", 60_000)
        self.now += 1000
        self.board(spare)
        self.assertEqual(peer_state(), "studying")
        self.board(spare, "resting", 10_000)
        self.assertEqual(peer_state(), "resting")
        self.now += 10_000
        self.assertEqual(peer_state(), "studying")
        self.assertEqual(self.call(b, "logout", {})[0], 200)
        self.assertEqual(peer_state(), "idle")
        self.now += 16_000
        self.assertEqual(peer_state(), "offline")

    def test_different_simultaneous_purchases_cannot_overdraw(self):
        self.assertEqual(self.save(self.alice, 1500)[0], 201)

        def buy(item):
            return self.call(self.alice, "shop", {"action": "buy", "character": item})[0]
        with ThreadPoolExecutor(2) as pool:
            self.assertEqual(sorted(pool.map(buy, ("otter", "owl"))), [200, 409])
        wallet = self.board(self.alice)["wallet"]
        self.assertEqual(len(wallet["owned"]), 2)
        self.assertEqual(wallet["points"], 20 if "otter" in wallet["owned"] else 0)
