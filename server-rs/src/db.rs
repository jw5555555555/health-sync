use std::fs;
use std::path::Path;
use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::sync::{Mutex, RwLock};

use rusqlite::{params, Connection, OpenFlags, TransactionBehavior};
use serde_json::value::RawValue;
use time::format_description::well_known::Rfc3339;
use time::OffsetDateTime;

use crate::error::AppError;
use crate::models::{
    DeletionInput, RecentBatchStat, RecordOutput, RecordTypeStat, StatsResponse, SyncBatchRequest,
    SyncBatchResponse,
};

pub fn utc_now_iso() -> String {
    let now = OffsetDateTime::now_utc();
    let truncated = now.replace_nanosecond(0).unwrap_or(now);
    truncated
        .format(&Rfc3339)
        .unwrap_or_else(|_| "1970-01-01T00:00:00Z".to_string())
}

#[derive(Debug, Clone)]
pub struct DbOptions {
    pub read_pool_size: usize,
    pub mmap_mb: usize,
    pub cache_mb: usize,
    pub wal_autocheckpoint: i64,
}

impl Default for DbOptions {
    fn default() -> Self {
        Self {
            read_pool_size: 4,
            mmap_mb: 128,
            cache_mb: 16,
            wal_autocheckpoint: 1000,
        }
    }
}

#[derive(Debug, Clone)]
struct CachedStats {
    total_records: i64,
    active_records: i64,
    deleted_records: i64,
    by_type: Vec<RecordTypeStat>,
    recent_batches: Vec<RecentBatchStat>,
}

struct ReadPool {
    conns: Vec<Mutex<Connection>>,
    next: AtomicUsize,
}

impl ReadPool {
    fn open(path: &Path, opts: &DbOptions) -> Result<Self, rusqlite::Error> {
        let count = opts.read_pool_size.max(1);
        let flags = OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX;
        let mut conns = Vec::with_capacity(count);
        for _ in 0..count {
            let conn = Connection::open_with_flags(path, flags)?;
            apply_common_pragmas(&conn, opts, true)?;
            conns.push(Mutex::new(conn));
        }
        Ok(Self {
            conns,
            next: AtomicUsize::new(0),
        })
    }

    fn with_conn<F, R>(&self, f: F) -> Result<R, AppError>
    where
        F: FnOnce(&Connection) -> Result<R, rusqlite::Error>,
    {
        let len = self.conns.len();
        let start = self.next.fetch_add(1, Ordering::Relaxed) % len;
        // Fast path: try locking an uncontended reader connection first.
        for offset in 0..len {
            let idx = (start + offset) % len;
            if let Ok(guard) = self.conns[idx].try_lock() {
                return f(&guard).map_err(|e| AppError::Internal(format!("Database read error: {e}")));
            }
        }
        let guard = self.conns[start]
            .lock()
            .map_err(|_| AppError::Internal("Read pool mutex poisoned".to_string()))?;
        f(&guard).map_err(|e| AppError::Internal(format!("Database read error: {e}")))
    }
}

fn apply_common_pragmas(
    conn: &Connection,
    opts: &DbOptions,
    read_only: bool,
) -> Result<(), rusqlite::Error> {
    let cache_kb = -((opts.cache_mb.max(1) * 1024) as i64);
    let mmap_bytes = (opts.mmap_mb * 1024 * 1024) as i64;

    conn.pragma_update(None, "busy_timeout", 5000)?;
    conn.pragma_update(None, "temp_store", "MEMORY")?;
    conn.pragma_update(None, "cache_size", cache_kb)?;
    if mmap_bytes > 0 {
        conn.pragma_update(None, "mmap_size", mmap_bytes)?;
    }

    if read_only {
        conn.pragma_update(None, "query_only", "ON")?;
    } else {
        conn.pragma_update(None, "synchronous", "NORMAL")?;
        conn.pragma_update(None, "wal_autocheckpoint", opts.wal_autocheckpoint)?;
        conn.pragma_update(None, "journal_size_limit", 67_108_864_i64)?;
    }
    Ok(())
}

pub struct HealthSyncStore {
    writer: Mutex<Connection>,
    read_pool: Option<ReadPool>,
    stats_cache: RwLock<Option<CachedStats>>,
    stats_generation: AtomicU64,
    is_memory: bool,
}

impl HealthSyncStore {
    pub fn open(db_path: &Path, opts: DbOptions) -> Result<Self, String> {
        let is_memory = db_path == Path::new(":memory:");
        if !is_memory {
            if let Some(parent) = db_path.parent() {
                if !parent.as_os_str().is_empty() {
                    fs::create_dir_all(parent)
                        .map_err(|e| format!("Failed to create db directory: {e}"))?;
                }
            }
        }

        let writer = if is_memory {
            Connection::open_in_memory().map_err(|e| format!("Failed to open memory db: {e}"))?
        } else {
            Connection::open_with_flags(
                db_path,
                OpenFlags::SQLITE_OPEN_READ_WRITE
                    | OpenFlags::SQLITE_OPEN_CREATE
                    | OpenFlags::SQLITE_OPEN_NO_MUTEX,
            )
            .map_err(|e| format!("Failed to open db {}: {e}", db_path.display()))?
        };

        if !is_memory {
            writer
                .pragma_update(None, "journal_mode", "WAL")
                .map_err(|e| format!("Failed to enable WAL mode: {e}"))?;
        }
        apply_common_pragmas(&writer, &opts, false)
            .map_err(|e| format!("Failed to configure SQLite pragmas: {e}"))?;

        writer
            .execute_batch(
                r#"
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

                CREATE INDEX IF NOT EXISTS idx_records_active_type_start
                    ON health_records (record_type, start_time DESC) WHERE deleted = 0;

                CREATE INDEX IF NOT EXISTS idx_records_active_order
                    ON health_records (COALESCE(start_time, received_at) DESC) WHERE deleted = 0;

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

                CREATE INDEX IF NOT EXISTS idx_batches_received
                    ON sync_batches (received_at DESC);
                "#,
            )
            .map_err(|e| format!("Failed to initialize database schema: {e}"))?;

        let read_pool = if is_memory {
            None
        } else {
            Some(
                ReadPool::open(db_path, &opts)
                    .map_err(|e| format!("Failed to open SQLite read pool: {e}"))?,
            )
        };

        Ok(Self {
            writer: Mutex::new(writer),
            read_pool,
            stats_cache: RwLock::new(None),
            stats_generation: AtomicU64::new(0),
            is_memory,
        })
    }

    fn with_reader<F, R>(&self, f: F) -> Result<R, AppError>
    where
        F: FnOnce(&Connection) -> Result<R, rusqlite::Error>,
    {
        if let Some(pool) = &self.read_pool {
            pool.with_conn(f)
        } else {
            let guard = self
                .writer
                .lock()
                .map_err(|_| AppError::Internal("Writer mutex poisoned".to_string()))?;
            f(&guard).map_err(|e| AppError::Internal(format!("Database read error: {e}")))
        }
    }

    pub fn ingest_batch(&self, batch: &SyncBatchRequest) -> Result<SyncBatchResponse, AppError> {
        let batch_id = batch
            .batch_id
            .as_deref()
            .filter(|s| !s.is_empty())
            .ok_or_else(|| AppError::BadRequest("Missing required field: batch_id".to_string()))?;

        let device_id = batch
            .device
            .as_ref()
            .and_then(|d| d.device_id.as_deref())
            .filter(|s| !s.is_empty())
            .unwrap_or("unknown-device");

        let upserts = batch.upserts.as_deref().unwrap_or(&[]);
        let deletions = batch.deletions.as_deref().unwrap_or(&[]);

        // Validate all records up front before acquiring the SQLite writer lock.
        for rec in upserts {
            let uid_ok = rec.uid.as_deref().is_some_and(|s| !s.is_empty());
            let type_ok = rec.record_type.as_deref().is_some_and(|s| !s.is_empty());
            if !uid_ok || !type_ok {
                return Err(AppError::BadRequest(
                    "Upsert record missing 'uid' or 'record_type'".to_string(),
                ));
            }
        }

        let received_at = utc_now_iso();
        let mut upserted_count: usize = 0;
        let mut deleted_count: usize = 0;

        {
            let mut conn = self
                .writer
                .lock()
                .map_err(|_| AppError::Internal("Writer mutex poisoned".to_string()))?;

            let tx = conn
                .transaction_with_behavior(TransactionBehavior::Immediate)
                .map_err(|e| AppError::Internal(format!("Failed to begin transaction: {e}")))?;

            {
                let mut upsert_stmt = tx
                    .prepare_cached(
                        r#"
                        INSERT INTO health_records (
                            device_id, uid, record_type, data_origin,
                            start_time, end_time, start_zone_offset, end_zone_offset,
                            last_modified_time, payload_json, metadata_json,
                            deleted, deleted_at, received_at
                        )
                        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, 0, NULL, ?12)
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
                        "#,
                    )
                    .map_err(|e| AppError::Internal(format!("Prepare upsert failed: {e}")))?;

                for rec in upserts {
                    let uid = rec.uid.as_deref().unwrap_or_default();
                    let record_type = rec.record_type.as_deref().unwrap_or_default();
                    let payload_json = match rec.payload.as_deref().map(RawValue::get) {
                        Some("null") | None => "{}",
                        Some(raw) => raw,
                    };
                    let metadata_json = match rec.metadata.as_deref().map(RawValue::get) {
                        Some("null") | None => "{}",
                        Some(raw) => raw,
                    };

                    upsert_stmt
                        .execute(params![
                            device_id,
                            uid,
                            record_type,
                            rec.data_origin.as_deref(),
                            rec.start_time.as_deref(),
                            rec.end_time.as_deref(),
                            rec.start_zone_offset.as_deref(),
                            rec.end_zone_offset.as_deref(),
                            rec.last_modified_time.as_deref(),
                            payload_json,
                            metadata_json,
                            &received_at,
                        ])
                        .map_err(|e| AppError::Internal(format!("Upsert execution failed: {e}")))?;
                    upserted_count += 1;
                }
            }

            if !deletions.is_empty() {
                let mut del_stmt = tx
                    .prepare_cached(
                        r#"
                        INSERT INTO health_records (
                            device_id, uid, record_type, payload_json,
                            deleted, deleted_at, received_at
                        )
                        VALUES (?1, ?2, 'deleted', '{}', 1, ?3, ?4)
                        ON CONFLICT(device_id, uid) DO UPDATE SET
                            deleted = 1,
                            deleted_at = excluded.deleted_at,
                            received_at = excluded.received_at
                        "#,
                    )
                    .map_err(|e| AppError::Internal(format!("Prepare delete failed: {e}")))?;

                for del in deletions {
                    let (uid, detected_at) = match del {
                        DeletionInput::Uid(u) => (u.as_str(), received_at.as_str()),
                        DeletionInput::Object { uid, detected_at } => {
                            let u = uid.as_deref().unwrap_or("");
                            let d = detected_at
                                .as_deref()
                                .filter(|s| !s.is_empty())
                                .unwrap_or(received_at.as_str());
                            (u, d)
                        }
                    };
                    if uid.is_empty() {
                        continue;
                    }
                    del_stmt
                        .execute(params![device_id, uid, detected_at, &received_at])
                        .map_err(|e| AppError::Internal(format!("Delete execution failed: {e}")))?;
                    deleted_count += 1;
                }
            }

            {
                let mut batch_stmt = tx
                    .prepare_cached(
                        r#"
                        INSERT INTO sync_batches (
                            batch_id, device_id, manufacturer, model, android_version,
                            app_version, sync_mode, upserts_count, deletions_count,
                            sent_at, received_at
                        )
                        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)
                        ON CONFLICT(batch_id) DO UPDATE SET
                            upserts_count = excluded.upserts_count,
                            deletions_count = excluded.deletions_count,
                            received_at = excluded.received_at
                        "#,
                    )
                    .map_err(|e| AppError::Internal(format!("Prepare batch insert failed: {e}")))?;

                let dev = batch.device.as_ref();
                batch_stmt
                    .execute(params![
                        batch_id,
                        device_id,
                        dev.and_then(|d| d.manufacturer.as_deref()),
                        dev.and_then(|d| d.model.as_deref()),
                        dev.and_then(|d| d.android_version.as_deref()),
                        dev.and_then(|d| d.app_version.as_deref()),
                        batch.sync_mode.as_deref(),
                        upserted_count as i64,
                        deleted_count as i64,
                        batch.sent_at.as_deref(),
                        &received_at,
                    ])
                    .map_err(|e| AppError::Internal(format!("Batch log failed: {e}")))?;
            }

            tx.commit()
                .map_err(|e| AppError::Internal(format!("Transaction commit failed: {e}")))?;
        }

        // Invalidate stats cache after commit, bumping generation to prevent stale fills.
        self.stats_generation.fetch_add(1, Ordering::AcqRel);
        if let Ok(mut cache) = self.stats_cache.write() {
            *cache = None;
        }

        Ok(SyncBatchResponse {
            status: "ok",
            batch_id: batch_id.to_string(),
            upserted: upserted_count,
            deleted: deleted_count,
            server_time: received_at,
        })
    }

    pub fn get_stats(&self) -> Result<StatsResponse, AppError> {
        if let Ok(guard) = self.stats_cache.read() {
            if let Some(cached) = guard.as_ref() {
                return Ok(StatsResponse {
                    status: "ok",
                    server_time: utc_now_iso(),
                    total_records: cached.total_records,
                    active_records: cached.active_records,
                    deleted_records: cached.deleted_records,
                    by_type: cached.by_type.clone(),
                    recent_batches: cached.recent_batches.clone(),
                });
            }
        }

        let gen_before = self.stats_generation.load(Ordering::Acquire);
        let fresh = self.with_reader(|conn| {
            let total: i64 =
                conn.query_row("SELECT COUNT(*) FROM health_records", [], |r| r.get(0))?;
            let active: i64 = conn.query_row(
                "SELECT COUNT(*) FROM health_records WHERE deleted = 0",
                [],
                |r| r.get(0),
            )?;
            let deleted = total - active;

            let mut by_type_stmt = conn.prepare_cached(
                r#"
                SELECT record_type, COUNT(*) AS cnt, MAX(start_time) AS latest_time
                FROM health_records
                WHERE deleted = 0
                GROUP BY record_type
                ORDER BY cnt DESC
                "#,
            )?;
            let by_type = by_type_stmt
                .query_map([], |row| {
                    Ok(RecordTypeStat {
                        record_type: row.get(0)?,
                        cnt: row.get(1)?,
                        latest_time: row.get(2)?,
                    })
                })?
                .collect::<Result<Vec<_>, _>>()?;

            let mut batches_stmt = conn.prepare_cached(
                r#"
                SELECT batch_id, device_id, manufacturer, model, sync_mode,
                       upserts_count, deletions_count, received_at
                FROM sync_batches
                ORDER BY received_at DESC
                LIMIT 20
                "#,
            )?;
            let recent_batches = batches_stmt
                .query_map([], |row| {
                    Ok(RecentBatchStat {
                        batch_id: row.get(0)?,
                        device_id: row.get(1)?,
                        manufacturer: row.get(2)?,
                        model: row.get(3)?,
                        sync_mode: row.get(4)?,
                        upserts_count: row.get(5)?,
                        deletions_count: row.get(6)?,
                        received_at: row.get(7)?,
                    })
                })?
                .collect::<Result<Vec<_>, _>>()?;

            Ok(CachedStats {
                total_records: total,
                active_records: active,
                deleted_records: deleted,
                by_type,
                recent_batches,
            })
        })?;

        if let Ok(mut guard) = self.stats_cache.write() {
            if self.stats_generation.load(Ordering::Acquire) == gen_before {
                *guard = Some(fresh.clone());
            }
        }

        Ok(StatsResponse {
            status: "ok",
            server_time: utc_now_iso(),
            total_records: fresh.total_records,
            active_records: fresh.active_records,
            deleted_records: fresh.deleted_records,
            by_type: fresh.by_type,
            recent_batches: fresh.recent_batches,
        })
    }

    pub fn query_records(
        &self,
        record_type: Option<&str>,
        limit: i64,
        offset: i64,
        include_deleted: bool,
    ) -> Result<Vec<RecordOutput>, AppError> {
        let limit = limit.clamp(1, 500);
        let offset = offset.max(0);

        self.with_reader(|conn| {
            let mut results = Vec::with_capacity(limit as usize);

            // Use 4 static SQL variants so prepare_cached reuses compiled statements cleanly.
            let (sql, has_type) = match (include_deleted, record_type) {
                (false, Some(_)) => (
                    r#"
                    SELECT device_id, uid, record_type, data_origin, start_time, end_time,
                           start_zone_offset, end_zone_offset, last_modified_time,
                           payload_json, metadata_json, deleted, deleted_at, received_at
                    FROM health_records
                    WHERE deleted = 0 AND record_type = ?1
                    ORDER BY COALESCE(start_time, received_at) DESC
                    LIMIT ?2 OFFSET ?3
                    "#,
                    true,
                ),
                (false, None) => (
                    r#"
                    SELECT device_id, uid, record_type, data_origin, start_time, end_time,
                           start_zone_offset, end_zone_offset, last_modified_time,
                           payload_json, metadata_json, deleted, deleted_at, received_at
                    FROM health_records
                    WHERE deleted = 0
                    ORDER BY COALESCE(start_time, received_at) DESC
                    LIMIT ?1 OFFSET ?2
                    "#,
                    false,
                ),
                (true, Some(_)) => (
                    r#"
                    SELECT device_id, uid, record_type, data_origin, start_time, end_time,
                           start_zone_offset, end_zone_offset, last_modified_time,
                           payload_json, metadata_json, deleted, deleted_at, received_at
                    FROM health_records
                    WHERE record_type = ?1
                    ORDER BY COALESCE(start_time, received_at) DESC
                    LIMIT ?2 OFFSET ?3
                    "#,
                    true,
                ),
                (true, None) => (
                    r#"
                    SELECT device_id, uid, record_type, data_origin, start_time, end_time,
                           start_zone_offset, end_zone_offset, last_modified_time,
                           payload_json, metadata_json, deleted, deleted_at, received_at
                    FROM health_records
                    ORDER BY COALESCE(start_time, received_at) DESC
                    LIMIT ?1 OFFSET ?2
                    "#,
                    false,
                ),
            };

            let mut stmt = conn.prepare_cached(sql)?;
            let map_row = |row: &rusqlite::Row<'_>| -> rusqlite::Result<RecordOutput> {
                let payload_str: String = row.get(9)?;
                let metadata_opt: Option<String> = row.get(10)?;
                let deleted_int: i64 = row.get(11)?;

                let payload = parse_raw_json_or_empty(Some(payload_str));
                let metadata = parse_raw_json_or_empty(metadata_opt);

                Ok(RecordOutput {
                    device_id: row.get(0)?,
                    uid: row.get(1)?,
                    record_type: row.get(2)?,
                    data_origin: row.get(3)?,
                    start_time: row.get(4)?,
                    end_time: row.get(5)?,
                    start_zone_offset: row.get(6)?,
                    end_zone_offset: row.get(7)?,
                    last_modified_time: row.get(8)?,
                    payload,
                    metadata,
                    deleted: deleted_int != 0,
                    deleted_at: row.get(12)?,
                    received_at: row.get(13)?,
                })
            };

            if has_type {
                let rtype = record_type.unwrap_or_default();
                let rows = stmt.query_map(params![rtype, limit, offset], map_row)?;
                for item in rows {
                    results.push(item?);
                }
            } else {
                let rows = stmt.query_map(params![limit, offset], map_row)?;
                for item in rows {
                    results.push(item?);
                }
            }

            Ok(results)
        })
    }

    /// Cleanly checkpoint WAL and run SQLite optimizer on graceful shutdown.
    pub fn shutdown(&self) {
        if self.is_memory {
            return;
        }
        if let Ok(conn) = self.writer.lock() {
            let _ = conn.execute_batch("PRAGMA optimize; PRAGMA wal_checkpoint(TRUNCATE);");
        }
    }
}

fn parse_raw_json_or_empty(raw: Option<String>) -> Box<RawValue> {
    if let Some(s) = raw {
        let trimmed = s.trim();
        if !trimmed.is_empty() && trimmed != "null" {
            if let Ok(rv) = RawValue::from_string(trimmed.to_string()) {
                return rv;
            }
        }
    }
    RawValue::from_string("{}".to_string()).expect("static empty JSON object is valid")
}
