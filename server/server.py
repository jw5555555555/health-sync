#!/usr/bin/env python3
"""
HealthSync Companion Receiver Server
零外部依赖（仅使用 Python 3 标准库 + SQLite WAL），用于接收 Android HealthSync App 上传的
Health Connect 原始增量数据（支持 GZIP 压缩、Bearer Token 鉴权、幂等 Upsert、软删除追踪）。

启动示例:
  python server.py --host 0.0.0.0 --port 8765 --token my-secret-token --db healthsync.db
环境变量也可配置:
  HEALTHSYNC_HOST, HEALTHSYNC_PORT, HEALTHSYNC_TOKEN, HEALTHSYNC_DB
"""

from __future__ import annotations

import argparse
import gzip
import hmac
import json
import os
import sqlite3
import threading
from datetime import datetime, timezone
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import parse_qs, urlparse

MAX_BODY_BYTES = 25 * 1024 * 1024  # 25 MiB uncompressed safety cap


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


class HealthSyncStore:
    """Thread-safe SQLite store for raw Health Connect records and sync batches."""

    def __init__(self, db_path: str) -> None:
        self.db_path = db_path
        self._lock = threading.Lock()
        parent = os.path.dirname(os.path.abspath(db_path))
        if parent and db_path != ":memory:":
            os.makedirs(parent, exist_ok=True)
        self._conn = sqlite3.connect(db_path, check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._init_schema()

    def _init_schema(self) -> None:
        with self._lock:
            cur = self._conn.cursor()
            cur.execute("PRAGMA journal_mode=WAL;")
            cur.execute("PRAGMA synchronous=NORMAL;")
            cur.executescript(
                """
                CREATE TABLE IF NOT EXISTS health_records (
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

                CREATE INDEX IF NOT EXISTS idx_records_type_time
                    ON health_records (record_type, start_time DESC);

                CREATE INDEX IF NOT EXISTS idx_records_received
                    ON health_records (received_at DESC);

                CREATE TABLE IF NOT EXISTS sync_batches (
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
                """
            )
            self._conn.commit()

    def close(self) -> None:
        with self._lock:
            self._conn.close()

    def ingest_batch(self, batch: dict[str, Any]) -> dict[str, Any]:
        batch_id = str(batch.get("batch_id") or "")
        if not batch_id:
            raise ValueError("Missing required field: batch_id")

        device = batch.get("device") or {}
        if not isinstance(device, dict):
            raise ValueError("Field 'device' must be a JSON object")
        device_id = str(device.get("device_id") or "unknown-device")

        upserts = batch.get("upserts") or []
        deletions = batch.get("deletions") or []
        if not isinstance(upserts, list) or not isinstance(deletions, list):
            raise ValueError("Fields 'upserts' and 'deletions' must be lists")

        received_at = utc_now_iso()
        upserted_count = 0
        deleted_count = 0

        with self._lock:
            cur = self._conn.cursor()
            try:
                cur.execute("BEGIN")
                for rec in upserts:
                    if not isinstance(rec, dict):
                        raise ValueError("Each item in 'upserts' must be an object")
                    uid = str(rec.get("uid") or "")
                    record_type = str(rec.get("record_type") or "")
                    if not uid or not record_type:
                        raise ValueError("Upsert record missing 'uid' or 'record_type'")

                    payload_json = json.dumps(rec.get("payload", {}), ensure_ascii=False, separators=(",", ":"))
                    metadata_json = json.dumps(rec.get("metadata", {}), ensure_ascii=False, separators=(",", ":"))

                    cur.execute(
                        """
                        INSERT INTO health_records (
                            device_id, uid, record_type, data_origin,
                            start_time, end_time, start_zone_offset, end_zone_offset,
                            last_modified_time, payload_json, metadata_json,
                            deleted, deleted_at, received_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, NULL, ?)
                        ON CONFLICT(device_id, uid) DO UPDATE SET
                            record_type = excluded.record_type,
                            data_origin = excluded.data_origin,
                            start_time = excluded.start_time,
                            end_time = excluded.end_time,
                            start_zone_offset = excluded.start_zone_offset,
                            end_zone_offset = excluded.end_zone_offset,
                            last_modified_time = excluded.last_modified_time,
                            payload_json = excluded.payload_json,
                            metadata_json = excluded.metadata_json,
                            deleted = 0,
                            deleted_at = NULL,
                            received_at = excluded.received_at
                        """,
                        (
                            device_id,
                            uid,
                            record_type,
                            rec.get("data_origin"),
                            rec.get("start_time"),
                            rec.get("end_time"),
                            rec.get("start_zone_offset"),
                            rec.get("end_zone_offset"),
                            rec.get("last_modified_time"),
                            payload_json,
                            metadata_json,
                            received_at,
                        ),
                    )
                    upserted_count += 1

                for deletion in deletions:
                    if isinstance(deletion, str):
                        uid = deletion
                        detected_at = received_at
                    elif isinstance(deletion, dict):
                        uid = str(deletion.get("uid") or "")
                        detected_at = str(deletion.get("detected_at") or received_at)
                    else:
                        raise ValueError("Each item in 'deletions' must be a string or object")
                    if not uid:
                        continue

                    cur.execute(
                        """
                        INSERT INTO health_records (
                            device_id, uid, record_type, payload_json,
                            deleted, deleted_at, received_at
                        )
                        VALUES (?, ?, 'deleted', '{}', 1, ?, ?)
                        ON CONFLICT(device_id, uid) DO UPDATE SET
                            deleted = 1,
                            deleted_at = excluded.deleted_at,
                            received_at = excluded.received_at
                        """,
                        (device_id, uid, detected_at, received_at),
                    )
                    deleted_count += 1

                cur.execute(
                    """
                    INSERT INTO sync_batches (
                        batch_id, device_id, manufacturer, model, android_version,
                        app_version, sync_mode, upserts_count, deletions_count,
                        sent_at, received_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(batch_id) DO UPDATE SET
                        upserts_count = excluded.upserts_count,
                        deletions_count = excluded.deletions_count,
                        received_at = excluded.received_at
                    """,
                    (
                        batch_id,
                        device_id,
                        device.get("manufacturer"),
                        device.get("model"),
                        device.get("android_version"),
                        device.get("app_version"),
                        batch.get("sync_mode"),
                        upserted_count,
                        deleted_count,
                        batch.get("sent_at"),
                        received_at,
                    ),
                )
                self._conn.commit()
            except Exception:
                self._conn.rollback()
                raise

        return {
            "status": "ok",
            "batch_id": batch_id,
            "upserted": upserted_count,
            "deleted": deleted_count,
            "server_time": received_at,
        }

    def get_stats(self) -> dict[str, Any]:
        with self._lock:
            cur = self._conn.cursor()
            total = cur.execute("SELECT COUNT(*) FROM health_records").fetchone()[0]
            active = cur.execute("SELECT COUNT(*) FROM health_records WHERE deleted = 0").fetchone()[0]
            deleted = total - active
            by_type_rows = cur.execute(
                """
                SELECT record_type, COUNT(*) AS cnt, MAX(start_time) AS latest_time
                FROM health_records
                WHERE deleted = 0
                GROUP BY record_type
                ORDER BY cnt DESC
                """
            ).fetchall()
            recent_batches = cur.execute(
                """
                SELECT batch_id, device_id, manufacturer, model, sync_mode,
                       upserts_count, deletions_count, received_at
                FROM sync_batches
                ORDER BY received_at DESC
                LIMIT 20
                """
            ).fetchall()

        return {
            "status": "ok",
            "server_time": utc_now_iso(),
            "total_records": total,
            "active_records": active,
            "deleted_records": deleted,
            "by_type": [dict(r) for r in by_type_rows],
            "recent_batches": [dict(r) for r in recent_batches],
        }

    def query_records(
        self,
        record_type: str | None = None,
        limit: int = 50,
        offset: int = 0,
        include_deleted: bool = False,
    ) -> list[dict[str, Any]]:
        limit = max(1, min(limit, 500))
        offset = max(0, offset)
        clauses: list[str] = []
        params: list[Any] = []
        if not include_deleted:
            clauses.append("deleted = 0")
        if record_type:
            clauses.append("record_type = ?")
            params.append(record_type)

        where_sql = f"WHERE {' AND '.join(clauses)}" if clauses else ""
        sql = f"""
            SELECT device_id, uid, record_type, data_origin, start_time, end_time,
                   start_zone_offset, end_zone_offset, last_modified_time,
                   payload_json, metadata_json, deleted, deleted_at, received_at
            FROM health_records
            {where_sql}
            ORDER BY COALESCE(start_time, received_at) DESC
            LIMIT ? OFFSET ?
        """
        params.extend([limit, offset])

        with self._lock:
            rows = self._conn.execute(sql, params).fetchall()

        results = []
        for row in rows:
            item = dict(row)
            item["payload"] = json.loads(item.pop("payload_json"))
            raw_meta = item.pop("metadata_json")
            item["metadata"] = json.loads(raw_meta) if raw_meta else {}
            item["deleted"] = bool(item["deleted"])
            results.append(item)
        return results


class HealthSyncHTTPServer(ThreadingHTTPServer):
    def __init__(self, server_address: tuple[str, int], store: HealthSyncStore, auth_token: str | None):
        self.store = store
        self.auth_token = auth_token or ""
        super().__init__(server_address, HealthSyncRequestHandler)


class HealthSyncRequestHandler(BaseHTTPRequestHandler):
    server: HealthSyncHTTPServer  # type: ignore[assignment]

    def log_message(self, format: str, *args: Any) -> None:
        ts = utc_now_iso()
        print(f"[{ts}] {self.address_string()} - {format % args}")

    def _send_json(self, status: int, data: dict[str, Any]) -> None:
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _send_html(self, status: int, html: str) -> None:
        body = html.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _check_auth(self) -> bool:
        expected = self.server.auth_token
        if not expected:
            return True
        auth_header = self.headers.get("Authorization", "")
        if not auth_header.startswith("Bearer "):
            self._send_json(HTTPStatus.UNAUTHORIZED, {"error": "Missing Bearer token"})
            return False
        provided = auth_header[7:].strip()
        if not hmac.compare_digest(provided, expected):
            self._send_json(HTTPStatus.FORBIDDEN, {"error": "Invalid Bearer token"})
            return False
        return True

    def _read_json_body(self) -> dict[str, Any]:
        content_length_raw = self.headers.get("Content-Length")
        if content_length_raw is None:
            raise ValueError("Missing Content-Length header")
        content_length = int(content_length_raw)
        if content_length < 0 or content_length > MAX_BODY_BYTES:
            raise ValueError(f"Payload too large: {content_length} bytes")

        raw = self.rfile.read(content_length)
        encoding = (self.headers.get("Content-Encoding") or "").lower().strip()
        if encoding == "gzip":
            raw = gzip.decompress(raw)
            if len(raw) > MAX_BODY_BYTES:
                raise ValueError("Decompressed payload exceeds safety limit")

        parsed = json.loads(raw.decode("utf-8"))
        if not isinstance(parsed, dict):
            raise ValueError("Request body must be a JSON object")
        return parsed

    def do_GET(self) -> None:
        parsed = urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        qs = parse_qs(parsed.query)

        if path == "/":
            self._render_dashboard()
            return

        if path in ("/health", "/api/v1/health"):
            if not self._check_auth():
                return
            stats = self.server.store.get_stats()
            self._send_json(
                HTTPStatus.OK,
                {
                    "status": "ok",
                    "server_time": stats["server_time"],
                    "total_records": stats["total_records"],
                    "active_records": stats["active_records"],
                    "deleted_records": stats["deleted_records"],
                },
            )
            return

        if path == "/api/v1/stats":
            if not self._check_auth():
                return
            self._send_json(HTTPStatus.OK, self.server.store.get_stats())
            return

        if path == "/api/v1/records":
            if not self._check_auth():
                return
            record_type = qs.get("type", [None])[0]
            limit = int(qs.get("limit", ["50"])[0])
            offset = int(qs.get("offset", ["0"])[0])
            include_deleted = qs.get("include_deleted", ["false"])[0].lower() == "true"
            records = self.server.store.query_records(
                record_type=record_type,
                limit=limit,
                offset=offset,
                include_deleted=include_deleted,
            )
            self._send_json(HTTPStatus.OK, {"count": len(records), "records": records})
            return

        self._send_json(HTTPStatus.NOT_FOUND, {"error": f"Unknown endpoint: {path}"})

    def do_POST(self) -> None:
        parsed = urlparse(self.path)
        path = parsed.path.rstrip("/")

        if path != "/api/v1/sync/batch":
            self._send_json(HTTPStatus.NOT_FOUND, {"error": f"Unknown endpoint: {path}"})
            return

        if not self._check_auth():
            return

        try:
            body = self._read_json_body()
            result = self.server.store.ingest_batch(body)
            self._send_json(HTTPStatus.OK, result)
        except ValueError as exc:
            self._send_json(HTTPStatus.BAD_REQUEST, {"error": str(exc)})
        except (gzip.BadGzipFile, json.JSONDecodeError, UnicodeDecodeError) as exc:
            self._send_json(HTTPStatus.BAD_REQUEST, {"error": f"Invalid body format: {exc}"})
        except Exception as exc:  # pragma: no cover
            self._send_json(HTTPStatus.INTERNAL_SERVER_ERROR, {"error": f"Server error: {exc}"})

    def _render_dashboard(self) -> None:
        stats = self.server.store.get_stats()
        type_rows = "".join(
            f"<tr><td><code>{r['record_type']}</code></td><td>{r['cnt']}</td><td>{r['latest_time'] or '-'}</td></tr>"
            for r in stats["by_type"]
        ) or "<tr><td colspan='3'>暂无同步数据</td></tr>"

        batch_rows = "".join(
            f"<tr><td>{b['received_at']}</td><td>{b['manufacturer'] or ''} {b['model'] or ''}</td>"
            f"<td>{b['sync_mode'] or '-'}</td><td>+{b['upserts_count']} / -{b['deletions_count']}</td></tr>"
            for b in stats["recent_batches"]
        ) or "<tr><td colspan='4'>暂无同步批次</td></tr>"

        auth_hint = "已启用 Bearer Token 校验" if self.server.auth_token else "未设置 Token（仅建议局域网测试）"
        html = f"""<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>HealthSync 数据接收服务端</title>
  <style>
    body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; max-width: 960px; margin: 24px auto; padding: 0 16px; color: #1f2937; }}
    .cards {{ display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; margin: 16px 0; }}
    .card {{ background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; padding: 14px; }}
    .num {{ font-size: 26px; font-weight: 700; color: #0f766e; }}
    table {{ width: 100%; border-collapse: collapse; margin: 12px 0 24px; }}
    th, td {{ border-bottom: 1px solid #e2e8f0; padding: 8px 10px; text-align: left; font-size: 14px; }}
    th {{ background: #f1f5f9; }}
    code {{ background: #f1f5f9; padding: 2px 6px; border-radius: 4px; }}
  </style>
</head>
<body>
  <h1>HealthSync 原始数据接收服务</h1>
  <p>鉴权状态：{auth_hint} | 服务器时间：{stats['server_time']}</p>
  <div class="cards">
    <div class="card"><div>有效记录数</div><div class="num">{stats['active_records']}</div></div>
    <div class="card"><div>已删除标记</div><div class="num">{stats['deleted_records']}</div></div>
    <div class="card"><div>数据类型数</div><div class="num">{len(stats['by_type'])}</div></div>
  </div>
  <h2>按数据类型统计</h2>
  <table><thead><tr><th>Record Type</th><th>记录数</th><th>最新时间</th></tr></thead><tbody>{type_rows}</tbody></table>
  <h2>最近同步批次</h2>
  <table><thead><tr><th>接收时间 (UTC)</th><th>设备</th><th>模式</th><th>增量 (+/-)</th></tr></thead><tbody>{batch_rows}</tbody></table>
</body>
</html>"""
        self._send_html(HTTPStatus.OK, html)


def main() -> None:
    parser = argparse.ArgumentParser(description="HealthSync companion receiver server")
    parser.add_argument("--host", default=os.environ.get("HEALTHSYNC_HOST", "0.0.0.0"))
    parser.add_argument("--port", type=int, default=int(os.environ.get("HEALTHSYNC_PORT", "8765")))
    parser.add_argument("--token", default=os.environ.get("HEALTHSYNC_TOKEN", ""))
    parser.add_argument("--db", default=os.environ.get("HEALTHSYNC_DB", "data/healthsync.db"))
    args = parser.parse_args()

    store = HealthSyncStore(args.db)
    server = HealthSyncHTTPServer((args.host, args.port), store=store, auth_token=args.token)
    print(f"HealthSync server listening on http://{args.host}:{args.port} (db={args.db}, auth={'enabled' if args.token else 'disabled'})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down HealthSync server...")
    finally:
        server.server_close()
        store.close()


if __name__ == "__main__":
    main()
