import gzip
import json
import threading
import unittest
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from server import HealthSyncHTTPServer, HealthSyncStore


class HealthSyncServerTests(unittest.TestCase):
    def setUp(self) -> None:
        self.store = HealthSyncStore(":memory:")
        self.token = "test-secret-token"
        self.httpd = HealthSyncHTTPServer(("127.0.0.1", 0), store=self.store, auth_token=self.token)
        self.port = self.httpd.server_address[1]
        self.base_url = f"http://127.0.0.1:{self.port}"
        self.thread = threading.Thread(target=self.httpd.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.httpd.shutdown()
        self.httpd.server_close()
        self.store.close()

    def _request(
        self,
        method: str,
        path: str,
        payload: dict | None = None,
        token: str | None = None,
        use_gzip: bool = False,
    ) -> tuple[int, dict]:
        headers: dict[str, str] = {}
        if token is not None:
            headers["Authorization"] = f"Bearer {token}"
        data: bytes | None = None
        if payload is not None:
            raw = json.dumps(payload).encode("utf-8")
            if use_gzip:
                data = gzip.compress(raw)
                headers["Content-Encoding"] = "gzip"
            else:
                data = raw
            headers["Content-Type"] = "application/json; charset=utf-8"

        req = Request(f"{self.base_url}{path}", data=data, headers=headers, method=method)
        with urlopen(req, timeout=5) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))

    def test_auth_required_on_health_endpoint(self) -> None:
        with self.assertRaises(HTTPError) as ctx:
            self._request("GET", "/api/v1/health", token=None)
        self.assertEqual(ctx.exception.code, 401)

        with self.assertRaises(HTTPError) as ctx_bad:
            self._request("GET", "/api/v1/health", token="wrong-token")
        self.assertEqual(ctx_bad.exception.code, 403)

        status, body = self._request("GET", "/api/v1/health", token=self.token)
        self.assertEqual(status, 200)
        self.assertEqual(body["status"], "ok")
        self.assertEqual(body["active_records"], 0)

    def test_gzip_batch_upsert_idempotency_and_deletions(self) -> None:
        batch = {
            "schema_version": 1,
            "batch_id": "batch-001",
            "device": {
                "device_id": "oppo-device-1",
                "manufacturer": "OPPO",
                "model": "Find X8",
                "android_version": "15",
                "app_version": "1.0.0",
            },
            "sent_at": "2026-12-10T15:00:00Z",
            "sync_mode": "incremental",
            "upserts": [
                {
                    "record_type": "steps",
                    "uid": "uid-steps-1",
                    "data_origin": "com.heytap.health",
                    "start_time": "2026-12-10T14:30:00Z",
                    "end_time": "2026-12-10T15:00:00Z",
                    "start_zone_offset": "+08:00",
                    "end_zone_offset": "+08:00",
                    "last_modified_time": "2026-12-10T15:00:01Z",
                    "payload": {"count": 512},
                    "metadata": {"recording_method": 1},
                },
                {
                    "record_type": "heart_rate",
                    "uid": "uid-hr-1",
                    "data_origin": "com.heytap.health",
                    "start_time": "2026-12-10T14:55:00Z",
                    "end_time": "2026-12-10T15:00:00Z",
                    "payload": {
                        "samples": [
                            {"time": "2026-12-10T14:55:00Z", "beats_per_minute": 72},
                            {"time": "2026-12-10T14:56:00Z", "beats_per_minute": 74},
                        ]
                    },
                },
            ],
            "deletions": [],
        }

        status, res = self._request("POST", "/api/v1/sync/batch", payload=batch, token=self.token, use_gzip=True)
        self.assertEqual(status, 200)
        self.assertEqual(res["upserted"], 2)
        self.assertEqual(res["deleted"], 0)

        # Retry identical batch -> idempotent, total active still 2
        status2, _ = self._request("POST", "/api/v1/sync/batch", payload=batch, token=self.token, use_gzip=True)
        self.assertEqual(status2, 200)

        _, stats = self._request("GET", "/api/v1/stats", token=self.token)
        self.assertEqual(stats["active_records"], 2)
        self.assertEqual(stats["deleted_records"], 0)

        # Delete one record
        del_batch = {
            "schema_version": 1,
            "batch_id": "batch-002",
            "device": {"device_id": "oppo-device-1"},
            "sync_mode": "incremental",
            "upserts": [],
            "deletions": [{"uid": "uid-steps-1", "detected_at": "2026-12-10T15:30:00Z"}],
        }
        status3, res3 = self._request("POST", "/api/v1/sync/batch", payload=del_batch, token=self.token)
        self.assertEqual(status3, 200)
        self.assertEqual(res3["deleted"], 1)

        _, records_resp = self._request("GET", "/api/v1/records", token=self.token)
        self.assertEqual(records_resp["count"], 1)
        self.assertEqual(records_resp["records"][0]["uid"], "uid-hr-1")
        self.assertEqual(len(records_resp["records"][0]["payload"]["samples"]), 2)

        _, all_resp = self._request("GET", "/api/v1/records?include_deleted=true", token=self.token)
        self.assertEqual(all_resp["count"], 2)

    def test_hydration_records_ingest_and_filter(self) -> None:
        batch = {
            "schema_version": 1,
            "batch_id": "batch-water-001",
            "device": {"device_id": "oppo-device-1", "manufacturer": "OPPO"},
            "sync_mode": "incremental",
            "upserts": [
                {
                    "record_type": "hydration",
                    "uid": "water-uuid-1",
                    "data_origin": "com.healthsync.app",
                    "start_time": "2026-12-10T16:00:00Z",
                    "end_time": "2026-12-10T16:00:01Z",
                    "payload": {"volume_liters": 0.25},
                    "metadata": {"recording_method": 3, "client_record_id": "water-uuid-1"},
                }
            ],
            "deletions": [],
        }
        status, res = self._request("POST", "/api/v1/sync/batch", payload=batch, token=self.token, use_gzip=True)
        self.assertEqual(status, 200)
        self.assertEqual(res["upserted"], 1)

        _, water_resp = self._request("GET", "/api/v1/records?type=hydration", token=self.token)
        self.assertEqual(water_resp["count"], 1)
        self.assertAlmostEqual(water_resp["records"][0]["payload"]["volume_liters"], 0.25)

    def test_workout_log_ingest_and_filter(self) -> None:
        batch = {
            "schema_version": 1,
            "batch_id": "batch-workout-001",
            "device": {"device_id": "oppo-device-1", "manufacturer": "OPPO"},
            "sync_mode": "incremental",
            "upserts": [
                {
                    "record_type": "workout_log",
                    "uid": "workout-uuid-1",
                    "data_origin": "com.healthsync.app",
                    "start_time": "2026-12-10T11:00:00Z",
                    "end_time": "2026-12-10T11:45:00Z",
                    "payload": {
                        "day_id": "thursday_upper_cardio",
                        "title": "周四（上肢 + 心肺）",
                        "total_sets_completed": 10,
                        "total_volume_kg": 1944.0,
                        "exercises": [
                            {
                                "template_id": "thu_chest_press",
                                "name": "坐姿推胸",
                                "machine_note": "座椅 3 档",
                                "sets": [{"set_index": 1, "weight_kg": 18.0, "reps": 12, "completed": True}],
                            }
                        ],
                    },
                }
            ],
            "deletions": [],
        }
        status, res = self._request("POST", "/api/v1/sync/batch", payload=batch, token=self.token, use_gzip=True)
        self.assertEqual(status, 200)
        self.assertEqual(res["upserted"], 1)

        _, w_resp = self._request("GET", "/api/v1/records?type=workout_log", token=self.token)
        self.assertEqual(w_resp["count"], 1)
        self.assertEqual(w_resp["records"][0]["payload"]["exercises"][0]["machine_note"], "座椅 3 档")


if __name__ == "__main__":
    unittest.main()
