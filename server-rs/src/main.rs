use std::net::SocketAddr;
use std::sync::Arc;

use clap::Parser;
use tokio::net::TcpListener;
use tracing::{error, info};

use healthsync_server::build_router;
use healthsync_server::config::ServerConfig;
use healthsync_server::db::{DbOptions, HealthSyncStore};

fn main() {
    let config = ServerConfig::parse();

    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| tracing_subscriber::EnvFilter::new("info")),
        )
        .with_target(false)
        .compact()
        .init();

    let mut rt_builder = tokio::runtime::Builder::new_multi_thread();
    rt_builder.enable_all();
    if config.workers > 0 {
        rt_builder.worker_threads(config.workers);
    }

    let runtime = rt_builder
        .build()
        .expect("Failed to initialize Tokio runtime");

    runtime.block_on(async move {
        if let Err(err) = run_server(config).await {
            error!("{err}");
            std::process::exit(1);
        }
    });
}

async fn run_server(config: ServerConfig) -> Result<(), String> {
    let db_opts = DbOptions {
        read_pool_size: config.read_pool_size,
        mmap_mb: config.mmap_mb,
        cache_mb: config.cache_mb,
        wal_autocheckpoint: config.wal_autocheckpoint,
    };

    let store = Arc::new(HealthSyncStore::open(&config.db, db_opts)?);
    let max_body_bytes = config.max_body_bytes();
    let app = build_router(
        Arc::clone(&store),
        config.token.as_str(),
        max_body_bytes,
    );

    let addr: SocketAddr = format!("{}:{}", config.host, config.port)
        .parse()
        .map_err(|e| format!("Invalid bind address {}:{}: {e}", config.host, config.port))?;

    let listener = TcpListener::bind(addr)
        .await
        .map_err(|e| format!("Failed to bind {addr}: {e}"))?;

    info!(
        "HealthSync Rust server listening on http://{} (db={}, auth={}, read_pool={}, mmap={}MiB, cache={}MiB)",
        addr,
        config.db.display(),
        if config.token.is_empty() { "disabled" } else { "enabled" },
        config.read_pool_size,
        config.mmap_mb,
        config.cache_mb,
    );

    axum::serve(listener, app)
        .with_graceful_shutdown(shutdown_signal())
        .await
        .map_err(|e| format!("Server error: {e}"))?;

    info!("Shutting down HealthSync server, checkpointing SQLite WAL...");
    let store_for_shutdown = Arc::clone(&store);
    let _ = tokio::task::spawn_blocking(move || store_for_shutdown.shutdown()).await;
    info!("Shutdown complete.");
    Ok(())
}

async fn shutdown_signal() {
    let ctrl_c = async {
        let _ = tokio::signal::ctrl_c().await;
    };

    #[cfg(unix)]
    let terminate = async {
        if let Ok(mut sig) =
            tokio::signal::unix::signal(tokio::signal::unix::SignalKind::terminate())
        {
            sig.recv().await;
        } else {
            std::future::pending::<()>().await;
        }
    };

    #[cfg(not(unix))]
    let terminate = std::future::pending::<()>();

    tokio::select! {
        _ = ctrl_c => {}
        _ = terminate => {}
    }
}
