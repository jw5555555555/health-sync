use serde::{Deserialize, Serialize};
use serde_json::value::RawValue;

#[derive(Debug, Deserialize)]
pub struct DeviceInfo {
    pub device_id: Option<String>,
    pub manufacturer: Option<String>,
    pub model: Option<String>,
    pub android_version: Option<String>,
    #[allow(dead_code)]
    pub sdk_int: Option<i64>,
    pub app_version: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct RawRecordInput {
    pub record_type: Option<String>,
    pub uid: Option<String>,
    pub data_origin: Option<String>,
    pub start_time: Option<String>,
    pub end_time: Option<String>,
    pub start_zone_offset: Option<String>,
    pub end_zone_offset: Option<String>,
    pub last_modified_time: Option<String>,
    /// Zero-copy raw JSON slice; validated during single-pass deserialize without building a Value DOM.
    pub payload: Option<Box<RawValue>>,
    /// Zero-copy raw JSON slice; defaults to "{}" when omitted or null.
    pub metadata: Option<Box<RawValue>>,
}

#[derive(Debug, Deserialize)]
#[serde(untagged)]
pub enum DeletionInput {
    Uid(String),
    Object {
        uid: Option<String>,
        detected_at: Option<String>,
    },
}

#[derive(Debug, Deserialize)]
pub struct SyncBatchRequest {
    #[allow(dead_code)]
    pub schema_version: Option<i64>,
    pub batch_id: Option<String>,
    pub device: Option<DeviceInfo>,
    pub sent_at: Option<String>,
    pub sync_mode: Option<String>,
    pub upserts: Option<Vec<RawRecordInput>>,
    pub deletions: Option<Vec<DeletionInput>>,
}

#[derive(Debug, Serialize)]
pub struct SyncBatchResponse {
    pub status: &'static str,
    pub batch_id: String,
    pub upserted: usize,
    pub deleted: usize,
    pub server_time: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct RecordTypeStat {
    pub record_type: String,
    pub cnt: i64,
    pub latest_time: Option<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct RecentBatchStat {
    pub batch_id: String,
    pub device_id: String,
    pub manufacturer: Option<String>,
    pub model: Option<String>,
    pub sync_mode: Option<String>,
    pub upserts_count: i64,
    pub deletions_count: i64,
    pub received_at: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct StatsResponse {
    pub status: &'static str,
    pub server_time: String,
    pub total_records: i64,
    pub active_records: i64,
    pub deleted_records: i64,
    pub by_type: Vec<RecordTypeStat>,
    pub recent_batches: Vec<RecentBatchStat>,
}

#[derive(Debug, Serialize)]
pub struct HealthResponse {
    pub status: &'static str,
    pub server_time: String,
    pub total_records: i64,
    pub active_records: i64,
    pub deleted_records: i64,
}

#[derive(Debug, Serialize)]
pub struct RecordOutput {
    pub device_id: String,
    pub uid: String,
    pub record_type: String,
    pub data_origin: Option<String>,
    pub start_time: Option<String>,
    pub end_time: Option<String>,
    pub start_zone_offset: Option<String>,
    pub end_zone_offset: Option<String>,
    pub last_modified_time: Option<String>,
    pub payload: Box<RawValue>,
    pub metadata: Box<RawValue>,
    pub deleted: bool,
    pub deleted_at: Option<String>,
    pub received_at: String,
}

#[derive(Debug, Serialize)]
pub struct RecordsResponse {
    pub count: usize,
    pub records: Vec<RecordOutput>,
}

#[derive(Debug, Deserialize)]
pub struct RecordsQuery {
    #[serde(rename = "type")]
    pub record_type: Option<String>,
    pub limit: Option<i64>,
    pub offset: Option<i64>,
    pub include_deleted: Option<String>,
}
