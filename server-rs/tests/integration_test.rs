use std::io::Write as _;
use std::path::Path;
use std::sync::Arc;

use axum::{
    body::Body,
    http::{header, Request, StatusCode},
};
use flate2::write::GzEncoder;
use flate2::Compression;
use http_body_util::BodyExt as _;
use serde_json::{json, Value};
use tempfile::TempDir;
use tower::ServiceExt as _;

use healthsync_server::build_router;
use healthsync_server::db::{DbOptions, HealthSyncStore};

fn gzip_bytes(data: &[u8]) -> Vec<u8> {
    let mut encoder = GzEncoder::new(Vec::new(), Compression::default());
    encoder.write_all(data).unwrap();
    encoder.finish().unwrap()
}

async fn send_json(
    app: &axum::Router,
    method: &str,
    uri: &str,
    payload: Option<&Value>,
    token: Option<&str>,
    use_gzip: bool,
) -> (StatusCode, Value) {
    let mut builder = Request::builder().method(method).uri(uri);
    if let Some(t) = token {
        builder = builder.header(header::AUTHORIZATION, format!("Bearer {t}"));
    }

    let body = if let Some(json_val) = payload {
        let raw = serde_json::to_vec(json_val).unwrap();
        builder = builder.header(header::CONTENT_TYPE, "application/json; charset=utf-8");
        if use_gzip {
            builder = builder.header(header::CONTENT_ENCODING, "gzip");
            Body::from(gzip_bytes(&raw))
        } else {
            Body::from(raw)
        }
    } else {
        Body::empty()
    };

    let req = builder.body(body).unwrap();
    let resp = app.clone().oneshot(req).await.unwrap();
    let status = resp.status();
    let bytes = resp.into_body().collect().await.unwrap().to_bytes();
    let parsed: Value = serde_json::from_slice(&bytes).unwrap();
    (status, parsed)
}

fn setup_memory_app(token: &str) -> axum::Router {
    let store = Arc::new(HealthSyncStore::open(Path::new(":memory:"), DbOptions::default()).unwrap());
    build_router(store, token, 25 * 1024 * 1024)
}

#[tokio::test]
async fn test_auth_required_on_health_endpoint() {
    let token = "test-secret-token";
    let app = setup_memory_app(token);

    let (status, _) = send_json(&app, "GET", "/api/v1/health", None, None, false).await;
    assert_eq!(status, StatusCode::UNAUTHORIZED);

    let (status_bad, _) =
        send_json(&app, "GET", "/api/v1/health", None, Some("wrong-token"), false).await;
    assert_eq!(status_bad, StatusCode::FORBIDDEN);

    let (status_ok, body) = send_json(&app, "GET", "/api/v1/health", None, Some(token), false).await;
    assert_eq!(status_ok, StatusCode::OK);
    assert_eq!(body["status"], "ok");
    assert_eq!(body["active_records"], 0);

    let (status_alias, _) = send_json(&app, "GET", "/health", None, Some(token), false).await;
    assert_eq!(status_alias, StatusCode::OK);
}

#[tokio::test]
async fn test_gzip_batch_upsert_idempotency_and_deletions() {
    let token = "test-secret-token";
    let dir = TempDir::new().unwrap();
    let db_path = dir.path().join("healthsync.db");
    let store = Arc::new(HealthSyncStore::open(&db_path, DbOptions::default()).unwrap());
    let app = build_router(Arc::clone(&store), token, 25 * 1024 * 1024);

    let batch = json!({
        "schema_version": 1,
        "batch_id": "batch-001",
        "device": {
            "device_id": "oppo-device-1",
            "manufacturer": "OPPO",
            "model": "Find X8",
            "android_version": "15",
            "app_version": "1.0.0"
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
                "metadata": {"recording_method": 1}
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
                        {"time": "2026-12-10T14:56:00Z", "beats_per_minute": 74}
                    ]
                }
            }
        ],
        "deletions": []
    });

    let (status, res) =
        send_json(&app, "POST", "/api/v1/sync/batch", Some(&batch), Some(token), true).await;
    assert_eq!(status, StatusCode::OK);
    assert_eq!(res["upserted"], 2);
    assert_eq!(res["deleted"], 0);

    // Retry identical batch -> idempotent, total active still 2
    let (status2, _) =
        send_json(&app, "POST", "/api/v1/sync/batch", Some(&batch), Some(token), true).await;
    assert_eq!(status2, StatusCode::OK);

    let (_, stats) = send_json(&app, "GET", "/api/v1/stats", None, Some(token), false).await;
    assert_eq!(stats["active_records"], 2);
    assert_eq!(stats["deleted_records"], 0);

    // Delete one record (object form) and test string deletion form gracefully
    let del_batch = json!({
        "schema_version": 1,
        "batch_id": "batch-002",
        "device": {"device_id": "oppo-device-1"},
        "sync_mode": "incremental",
        "upserts": [],
        "deletions": [{"uid": "uid-steps-1", "detected_at": "2026-12-10T15:30:00Z"}]
    });
    let (status3, res3) = send_json(
        &app,
        "POST",
        "/api/v1/sync/batch",
        Some(&del_batch),
        Some(token),
        false,
    )
    .await;
    assert_eq!(status3, StatusCode::OK);
    assert_eq!(res3["deleted"], 1);

    // Cached stats must be invalidated after deletion commit
    let (_, stats_after) = send_json(&app, "GET", "/api/v1/stats", None, Some(token), false).await;
    assert_eq!(stats_after["active_records"], 1);
    assert_eq!(stats_after["deleted_records"], 1);

    let (_, records_resp) =
        send_json(&app, "GET", "/api/v1/records", None, Some(token), false).await;
    assert_eq!(records_resp["count"], 1);
    assert_eq!(records_resp["records"][0]["uid"], "uid-hr-1");
    assert_eq!(
        records_resp["records"][0]["payload"]["samples"]
            .as_array()
            .unwrap()
            .len(),
        2
    );

    let (_, all_resp) = send_json(
        &app,
        "GET",
        "/api/v1/records?include_deleted=true",
        None,
        Some(token),
        false,
    )
    .await;
    assert_eq!(all_resp["count"], 2);

    store.shutdown();
}

#[tokio::test]
async fn test_hydration_and_workout_log_filter() {
    let token = "test-secret-token";
    let app = setup_memory_app(token);

    let batch = json!({
        "schema_version": 1,
        "batch_id": "batch-mixed-001",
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
                "metadata": {"recording_method": 3, "client_record_id": "water-uuid-1"}
            },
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
                            "sets": [{"set_index": 1, "weight_kg": 18.0, "reps": 12, "completed": true}]
                        }
                    ]
                }
            }
        ],
        "deletions": []
    });

    let (status, res) =
        send_json(&app, "POST", "/api/v1/sync/batch", Some(&batch), Some(token), true).await;
    assert_eq!(status, StatusCode::OK);
    assert_eq!(res["upserted"], 2);

    let (_, water_resp) = send_json(
        &app,
        "GET",
        "/api/v1/records?type=hydration",
        None,
        Some(token),
        false,
    )
    .await;
    assert_eq!(water_resp["count"], 1);
    assert!((water_resp["records"][0]["payload"]["volume_liters"].as_f64().unwrap() - 0.25).abs() < 1e-9);

    let (_, w_resp) = send_json(
        &app,
        "GET",
        "/api/v1/records?type=workout_log",
        None,
        Some(token),
        false,
    )
    .await;
    assert_eq!(w_resp["count"], 1);
    assert_eq!(
        w_resp["records"][0]["payload"]["exercises"][0]["machine_note"],
        "座椅 3 档"
    );
}

#[tokio::test]
async fn test_gzip_bomb_rejected_and_dashboard_escapes_html() {
    let token = "secret";
    let store = Arc::new(HealthSyncStore::open(Path::new(":memory:"), DbOptions::default()).unwrap());
    // Set small max_body_bytes (4 KiB) to test decompressed limit enforcement
    let app = build_router(store, token, 4096);

    // A 10 KiB payload compresses well under 4 KiB, but must be rejected post-decompression
    let big_pad = "x".repeat(10 * 1024);
    let bomb = json!({
        "batch_id": "bomb-1",
        "device": {"device_id": "d1"},
        "upserts": [{
            "record_type": "notes",
            "uid": "u1",
            "payload": {"blob": big_pad}
        }],
        "deletions": []
    });
    let (status, err_body) =
        send_json(&app, "POST", "/api/v1/sync/batch", Some(&bomb), Some(token), true).await;
    assert_eq!(status, StatusCode::BAD_REQUEST);
    assert!(err_body["error"].as_str().unwrap().contains("exceeds"));

    // Dashboard escapes malicious HTML in record_type / device fields
    let xss_batch = json!({
        "batch_id": "xss-1",
        "device": {"device_id": "d1", "manufacturer": "<script>alert(1)</script>"},
        "upserts": [{
            "record_type": "<b>steps</b>",
            "uid": "u2",
            "payload": {"count": 1}
        }],
        "deletions": []
    });
    let (s_ok, _) = send_json(
        &app,
        "POST",
        "/api/v1/sync/batch",
        Some(&xss_batch),
        Some(token),
        false,
    )
    .await;
    assert_eq!(s_ok, StatusCode::OK);

    let resp = app
        .clone()
        .oneshot(Request::builder().uri("/").body(Body::empty()).unwrap())
        .await
        .unwrap();
    assert_eq!(resp.status(), StatusCode::OK);
    let html = String::from_utf8(
        resp.into_body()
            .collect()
            .await
            .unwrap()
            .to_bytes()
            .to_vec(),
    )
    .unwrap();
    assert!(!html.contains("<script>alert(1)</script>"));
    assert!(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
    assert!(html.contains("&lt;b&gt;steps&lt;/b&gt;"));

    let (nf_status, _) = send_json(&app, "GET", "/api/v1/nonexistent", None, Some(token), false).await;
    assert_eq!(nf_status, StatusCode::NOT_FOUND);
}

#[tokio::test]
async fn test_concurrent_readers_and_writers_on_wal_pool() {
    let dir = TempDir::new().unwrap();
    let db_path = dir.path().join("concurrent.db");
    let store = Arc::new(
        HealthSyncStore::open(
            &db_path,
            DbOptions {
                read_pool_size: 4,
                mmap_mb: 32,
                cache_mb: 4,
                wal_autocheckpoint: 100,
            },
        )
        .unwrap(),
    );
    let app = build_router(Arc::clone(&store), "tok", 1024 * 1024);

    let mut handles = Vec::new();
    for i in 0..8 {
        let app_clone = app.clone();
        handles.push(tokio::spawn(async move {
            let batch = json!({
                "batch_id": format!("b-{i}"),
                "device": {"device_id": "dev-1"},
                "upserts": [{
                    "record_type": "steps",
                    "uid": format!("uid-{i}"),
                    "start_time": format!("2026-12-10T10:0{}:00Z", i),
                    "payload": {"count": i * 100}
                }],
                "deletions": []
            });
            let (st, _) = send_json(
                &app_clone,
                "POST",
                "/api/v1/sync/batch",
                Some(&batch),
                Some("tok"),
                true,
            )
            .await;
            assert_eq!(st, StatusCode::OK);

            let (st_r, _) = send_json(
                &app_clone,
                "GET",
                "/api/v1/records?limit=10",
                None,
                Some("tok"),
                false,
            )
            .await;
            assert_eq!(st_r, StatusCode::OK);
        }));
    }

    for h in handles {
        h.await.unwrap();
    }

    let (_, stats) = send_json(&app, "GET", "/api/v1/stats", None, Some("tok"), false).await;
    assert_eq!(stats["active_records"], 8);
}

#[tokio::test]
async fn test_python_db_compatibility_and_string_deletion() {
    let dir = TempDir::new().unwrap();
    let db_path = dir.path().join("legacy_python.db");

    // Seed an existing DB using the exact Python server.py schema without extra Rust indexes
    {
        let conn = rusqlite::Connection::open(&db_path).unwrap();
        conn.execute_batch(
            r#"
            PRAGMA journal_mode=WAL;
            CREATE TABLE health_records (
                device_id TEXT NOT NULL,
                uid TEXT NOT NULL,
                record_type TEXT NOT NULL,
                data_origin TEXT,
                start_time TEXT,
                end_time TEXT,
                start_zone_offset TEXT,
                end_zone_offset TEXT,
                last_modified_time TEXT,
                payload_json TEXT NOT NULL,
                metadata_json TEXT,
                deleted INTEGER NOT NULL DEFAULT 0,
                deleted_at TEXT,
                received_at TEXT NOT NULL,
                PRIMARY KEY (device_id, uid)
            );
            CREATE TABLE sync_batches (
                batch_id TEXT PRIMARY KEY,
                device_id TEXT NOT NULL,
                manufacturer TEXT,
                model TEXT,
                android_version TEXT,
                app_version TEXT,
                sync_mode TEXT,
                upserts_count INTEGER NOT NULL,
                deletions_count INTEGER NOT NULL,
                sent_at TEXT,
                received_at TEXT NOT NULL
            );
            INSERT INTO health_records (
                device_id, uid, record_type, start_time, payload_json, metadata_json, deleted, received_at
            ) VALUES (
                'dev-py', 'py-uid-1', 'steps', '2026-12-09T10:00:00Z', '{"count":1234}', NULL, 0, '2026-12-09T10:05:00Z'
            );
            "#,
        )
        .unwrap();
    }

    let store = Arc::new(HealthSyncStore::open(&db_path, DbOptions::default()).unwrap());
    let app = build_router(Arc::clone(&store), "", 1024 * 1024);

    // Existing Python row should be readable with empty metadata fallback
    let (st, rec_resp) = send_json(&app, "GET", "/api/v1/records", None, None, false).await;
    assert_eq!(st, StatusCode::OK);
    assert_eq!(rec_resp["count"], 1);
    assert_eq!(rec_resp["records"][0]["payload"]["count"], 1234);
    assert_eq!(rec_resp["records"][0]["metadata"], json!({}));

    // Bare string deletion format should also soft-delete the existing row
    let del_batch = json!({
        "batch_id": "b-del-str",
        "device": {"device_id": "dev-py"},
        "upserts": [],
        "deletions": ["py-uid-1"]
    });
    let (st_del, res_del) =
        send_json(&app, "POST", "/api/v1/sync/batch", Some(&del_batch), None, false).await;
    assert_eq!(st_del, StatusCode::OK);
    assert_eq!(res_del["deleted"], 1);

    let (_, stats) = send_json(&app, "GET", "/api/v1/health", None, None, false).await;
    assert_eq!(stats["active_records"], 0);
    assert_eq!(stats["deleted_records"], 1);
}
