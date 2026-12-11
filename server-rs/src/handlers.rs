use std::fmt::Write as _;
use std::io::Read as _;
use std::sync::Arc;

use axum::{
    body::Body,
    extract::{Query, State},
    http::{header::CONTENT_ENCODING, HeaderMap, Uri},
    response::Html,
    Json,
};
use flate2::read::MultiGzDecoder;

use crate::auth::verify_bearer_token;
use crate::db::HealthSyncStore;
use crate::error::AppError;
use crate::models::{
    HealthResponse, RecordsQuery, RecordsResponse, StatsResponse, SyncBatchRequest,
    SyncBatchResponse,
};

#[derive(Clone)]
pub struct AppState {
    pub store: Arc<HealthSyncStore>,
    pub auth_token: Arc<str>,
    pub max_body_bytes: usize,
}

pub async fn get_health(
    State(state): State<AppState>,
    headers: HeaderMap,
) -> Result<Json<HealthResponse>, AppError> {
    verify_bearer_token(&headers, &state.auth_token)?;
    let store = Arc::clone(&state.store);
    let stats = tokio::task::spawn_blocking(move || store.get_stats())
        .await
        .map_err(|e| AppError::Internal(format!("Task join error: {e}")))??;

    Ok(Json(HealthResponse {
        status: "ok",
        server_time: stats.server_time,
        total_records: stats.total_records,
        active_records: stats.active_records,
        deleted_records: stats.deleted_records,
    }))
}

pub async fn get_stats(
    State(state): State<AppState>,
    headers: HeaderMap,
) -> Result<Json<StatsResponse>, AppError> {
    verify_bearer_token(&headers, &state.auth_token)?;
    let store = Arc::clone(&state.store);
    let stats = tokio::task::spawn_blocking(move || store.get_stats())
        .await
        .map_err(|e| AppError::Internal(format!("Task join error: {e}")))??;

    Ok(Json(stats))
}

pub async fn get_records(
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(query): Query<RecordsQuery>,
) -> Result<Json<RecordsResponse>, AppError> {
    verify_bearer_token(&headers, &state.auth_token)?;

    let limit = query.limit.unwrap_or(50);
    let offset = query.offset.unwrap_or(0);
    let include_deleted = query
        .include_deleted
        .as_deref()
        .is_some_and(|s| s.eq_ignore_ascii_case("true"));
    let record_type = query.record_type.filter(|s| !s.is_empty());

    let store = Arc::clone(&state.store);
    let records = tokio::task::spawn_blocking(move || {
        store.query_records(record_type.as_deref(), limit, offset, include_deleted)
    })
    .await
    .map_err(|e| AppError::Internal(format!("Task join error: {e}")))??;

    Ok(Json(RecordsResponse {
        count: records.len(),
        records,
    }))
}

pub async fn post_sync_batch(
    State(state): State<AppState>,
    headers: HeaderMap,
    body: Body,
) -> Result<Json<SyncBatchResponse>, AppError> {
    verify_bearer_token(&headers, &state.auth_token)?;

    let content_encoding = headers
        .get(CONTENT_ENCODING)
        .and_then(|v| v.to_str().ok())
        .map(|s| s.trim().to_ascii_lowercase())
        .unwrap_or_default();

    let is_gzip = match content_encoding.as_str() {
        "" | "identity" => false,
        "gzip" => true,
        other => {
            return Err(AppError::BadRequest(format!(
                "Unsupported Content-Encoding: {other}"
            )));
        }
    };

    let raw_bytes = axum::body::to_bytes(body, state.max_body_bytes)
        .await
        .map_err(|e| {
            AppError::BadRequest(format!(
                "Failed to read body or payload exceeds {} bytes: {e}",
                state.max_body_bytes
            ))
        })?;

    let store = Arc::clone(&state.store);
    let max_body_bytes = state.max_body_bytes;

    let result = tokio::task::spawn_blocking(move || -> Result<SyncBatchResponse, AppError> {
        let decompressed_buf;
        let json_slice: &[u8] = if is_gzip {
            let mut decoder =
                MultiGzDecoder::new(raw_bytes.as_ref()).take((max_body_bytes + 1) as u64);
            let initial_cap = raw_bytes
                .len()
                .saturating_mul(4)
                .clamp(1024, max_body_bytes);
            let mut out = Vec::with_capacity(initial_cap);
            decoder
                .read_to_end(&mut out)
                .map_err(|e| AppError::BadRequest(format!("Invalid body format: {e}")))?;
            if out.len() > max_body_bytes {
                return Err(AppError::BadRequest(
                    "Decompressed payload exceeds safety limit".to_string(),
                ));
            }
            decompressed_buf = out;
            &decompressed_buf
        } else {
            raw_bytes.as_ref()
        };

        let batch: SyncBatchRequest = serde_json::from_slice(json_slice)
            .map_err(|e| AppError::BadRequest(format!("Invalid body format: {e}")))?;

        store.ingest_batch(&batch)
    })
    .await
    .map_err(|e| AppError::Internal(format!("Task join error: {e}")))??;

    Ok(Json(result))
}

pub async fn get_dashboard(State(state): State<AppState>) -> Result<Html<String>, AppError> {
    let store = Arc::clone(&state.store);
    let stats = tokio::task::spawn_blocking(move || store.get_stats())
        .await
        .map_err(|e| AppError::Internal(format!("Task join error: {e}")))??;

    let mut type_rows = String::with_capacity(1024);
    if stats.by_type.is_empty() {
        type_rows.push_str("<tr><td colspan='3'>暂无同步数据</td></tr>");
    } else {
        for r in &stats.by_type {
            let _ = write!(
                type_rows,
                "<tr><td><code>{}</code></td><td>{}</td><td>{}</td></tr>",
                escape_html(&r.record_type),
                r.cnt,
                escape_html(r.latest_time.as_deref().unwrap_or("-"))
            );
        }
    }

    let mut batch_rows = String::with_capacity(1024);
    if stats.recent_batches.is_empty() {
        batch_rows.push_str("<tr><td colspan='4'>暂无同步批次</td></tr>");
    } else {
        for b in &stats.recent_batches {
            let _ = write!(
                batch_rows,
                "<tr><td>{}</td><td>{} {}</td><td>{}</td><td>+{} / -{}</td></tr>",
                escape_html(&b.received_at),
                escape_html(b.manufacturer.as_deref().unwrap_or("")),
                escape_html(b.model.as_deref().unwrap_or("")),
                escape_html(b.sync_mode.as_deref().unwrap_or("-")),
                b.upserts_count,
                b.deletions_count
            );
        }
    }

    let auth_hint = if state.auth_token.is_empty() {
        "未设置 Token（仅建议局域网测试）"
    } else {
        "已启用 Bearer Token 校验"
    };

    let mut html = String::with_capacity(4096);
    let _ = write!(
        html,
        r#"<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>HealthSync 数据接收服务端 (Rust)</title>
  <style>
    body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; max-width: 960px; margin: 24px auto; padding: 0 16px; color: #1f2937; }}
    .cards {{ display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; margin: 16px 0; }}
    .card {{ background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; padding: 14px; }}
    .num {{ font-size: 26px; font-weight: 700; color: #0f766e; font-variant-numeric: tabular-nums; }}
    table {{ width: 100%; border-collapse: collapse; margin: 12px 0 24px; }}
    th, td {{ border-bottom: 1px solid #e2e8f0; padding: 8px 10px; text-align: left; font-size: 14px; }}
    th {{ background: #f1f5f9; }}
    code {{ background: #f1f5f9; padding: 2px 6px; border-radius: 4px; }}
  </style>
</head>
<body>
  <h1>HealthSync 原始数据接收服务（Rust WAL 高性能版）</h1>
  <p>鉴权状态：{auth_hint} | 服务器时间：{server_time}</p>
  <div class="cards">
    <div class="card"><div>有效记录数</div><div class="num">{active}</div></div>
    <div class="card"><div>已删除标记</div><div class="num">{deleted}</div></div>
    <div class="card"><div>数据类型数</div><div class="num">{types_count}</div></div>
  </div>
  <h2>按数据类型统计</h2>
  <table><thead><tr><th>Record Type</th><th>记录数</th><th>最新时间</th></tr></thead><tbody>{type_rows}</tbody></table>
  <h2>最近同步批次</h2>
  <table><thead><tr><th>接收时间 (UTC)</th><th>设备</th><th>模式</th><th>增量 (+/-)</th></tr></thead><tbody>{batch_rows}</tbody></table>
</body>
</html>"#,
        auth_hint = auth_hint,
        server_time = escape_html(&stats.server_time),
        active = stats.active_records,
        deleted = stats.deleted_records,
        types_count = stats.by_type.len(),
        type_rows = type_rows,
        batch_rows = batch_rows,
    );

    Ok(Html(html))
}

pub async fn fallback_not_found(uri: Uri) -> AppError {
    AppError::NotFound(format!("Unknown endpoint: {}", uri.path()))
}

fn escape_html(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for ch in input.chars() {
        match ch {
            '&' => out.push_str("&amp;"),
            '<' => out.push_str("&lt;"),
            '>' => out.push_str("&gt;"),
            '"' => out.push_str("&quot;"),
            '\'' => out.push_str("&#39;"),
            _ => out.push(ch),
        }
    }
    out
}
