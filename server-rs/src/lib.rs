pub mod auth;
pub mod config;
pub mod db;
pub mod error;
pub mod handlers;
pub mod models;

use std::sync::Arc;

use axum::{
    extract::DefaultBodyLimit,
    routing::{get, post},
    Router,
};
use tower_http::compression::CompressionLayer;

use crate::db::HealthSyncStore;
use crate::handlers::{
    fallback_not_found, get_dashboard, get_health, get_records, get_stats, post_sync_batch,
    AppState,
};

pub fn build_router(
    store: Arc<HealthSyncStore>,
    auth_token: impl Into<Arc<str>>,
    max_body_bytes: usize,
) -> Router {
    let state = AppState {
        store,
        auth_token: auth_token.into(),
        max_body_bytes,
    };

    Router::new()
        .route("/", get(get_dashboard))
        .route("/health", get(get_health))
        .route("/api/v1/health", get(get_health))
        .route("/api/v1/stats", get(get_stats))
        .route("/api/v1/records", get(get_records))
        .route("/api/v1/sync/batch", post(post_sync_batch))
        .fallback(fallback_not_found)
        .layer(DefaultBodyLimit::max(max_body_bytes))
        .layer(CompressionLayer::new())
        .with_state(state)
}
