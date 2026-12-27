"""Exercise the same TCP and JSON paths as the Android client."""
import http.client
import json
import tempfile
import threading
import unittest
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from server import make_server


class SessionsTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.db = Path(self.directory.name) / "test.sqlite"
        self.path = "/sessions/" + str(uuid.uuid4())
        self.record = {"seconds": 1500, "endedAtMs": 1797800000000}
        self.start()

    def start(self, fault=None):
        self.server = make_server(0, self.db, fault=fault)
        thread = threading.Thread(target=self.server.serve_forever, args=(0.01,), daemon=True)
        thread.start()
        self.addCleanup(thread.join, 1)
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)

    def call(self, method="GET", path="/sessions", body=None):
        conn = http.client.HTTPConnection(*self.server.server_address, timeout=3)
        try:
            data = None if body is None else json.dumps(body).encode()
            conn.request(method, path, data, {"Content-Type": "application/json"})
            res = conn.getresponse()
            return res.status, json.loads(res.read())
        finally:
            conn.close()

    def test_save_replay_and_read_persisted_records(self):
        self.assertEqual(self.call(), (200, []))
        status, saved = self.call("PUT", self.path, self.record)
        self.assertEqual(status, 201)
        self.assertEqual(saved["id"], self.path.split("/")[-1])
        self.assertEqual(self.call("PUT", self.path, self.record), (200, saved))
        self.assertEqual(self.call("GET", self.path), (200, saved))
        self.server.shutdown()
        self.start()
        self.assertEqual(self.call(), (200, [saved]))

    def test_same_key_different_payload_is_a_conflict(self):
        _, item = self.call("PUT", self.path, self.record)
        conflict = dict(self.record, seconds=5)
        self.assertEqual(self.call("PUT", self.path, conflict)[0], 409)
        self.assertEqual(self.call(), (200, [item]))

    def test_overlapping_retries_only_create_one_record(self):
        with ThreadPoolExecutor(max_workers=4) as pool:
            calls = [pool.submit(self.call, "PUT", self.path, self.record) for _ in range(4)]
            replies = [call.result() for call in calls]
        self.assertEqual(sorted(status for status, _ in replies), [200, 200, 200, 201])
        self.assertTrue(all(item == replies[0][1] for _, item in replies))
        self.assertEqual(self.call(), (200, [replies[0][1]]))

    def test_lists_by_finish_time_when_an_older_record_arrives_late(self):
        _, newer = self.call("PUT", self.path, self.record)
        other_path = "/sessions/" + str(uuid.uuid4())
        _, older = self.call("PUT", other_path, dict(self.record, endedAtMs=1))
        self.assertEqual(self.call(), (200, [newer, older]))

    def test_transient_failure_before_commit(self):
        self.server.fault = "fail-once"
        self.assertEqual(self.call("PUT", self.path, self.record)[0], 503)
        self.assertEqual(self.call(), (200, []))
        self.assertEqual(self.call("PUT", self.path, self.record)[0], 201)

    def test_lost_response_after_commit(self):
        self.server.fault = "drop-once"
        with self.assertRaises(http.client.RemoteDisconnected):
            self.call("PUT", self.path, self.record)
        self.assertEqual(len(self.call()[1]), 1)
        self.assertEqual(self.call("PUT", self.path, self.record)[0], 200)
        received = self.call()[1]
        self.assertEqual(len(received), 1)
        self.observation = ("AC-09", dict(savedRecords=len(received)))

    def test_rejects_invalid_sessions(self):
        for value in [0, -1, 5941, True, "5", None]:
            self.assertEqual(self.call("PUT", self.path, dict(self.record, seconds=value))[0], 400)
        self.assertEqual(self.call("PUT", self.path, {})[0], 400)
        for value in [0, -1, True, 2**63]:
            self.assertEqual(self.call("PUT", self.path, dict(self.record, endedAtMs=value))[0], 400)
        self.assertEqual(self.call("PUT", self.path, dict(self.record, extra=1))[0], 400)
        self.assertEqual(self.call("PUT", "/sessions/invalid", self.record)[0], 404)
        self.assertEqual(self.call("GET", self.path)[0], 404)
        self.assertEqual(self.call(), (200, []))


if __name__ == "__main__":
    unittest.main()
