use clap::Parser;
use std::path::PathBuf;

#[derive(Debug, Clone, Parser)]
#[command(
    name = "healthsync-server",
    version,
    about = "High-performance Rust companion receiver server for HealthSync"
)]
pub struct ServerConfig {
    /// Listen host address
    #[arg(long, env = "HEALTHSYNC_HOST", default_value = "0.0.0.0")]
    pub host: String,

    /// Listen TCP port
    #[arg(long, env = "HEALTHSYNC_PORT", default_value_t = 8765)]
    pub port: u16,

    /// Bearer auth token (empty = auth disabled, only recommended on trusted LAN)
    #[arg(long, env = "HEALTHSYNC_TOKEN", default_value = "")]
    pub token: String,

    /// SQLite database file path (use ":memory:" for ephemeral in-memory testing)
    #[arg(long, env = "HEALTHSYNC_DB", default_value = "data/healthsync.db")]
    pub db: PathBuf,

    /// Tokio worker threads (0 = automatic based on CPU cores)
    #[arg(long, env = "HEALTHSYNC_WORKERS", default_value_t = 0)]
    pub workers: usize,

    /// SQLite read-only connection pool size for concurrent GET queries
    #[arg(long, env = "HEALTHSYNC_READ_POOL", default_value_t = 4)]
    pub read_pool_size: usize,

    /// SQLite mmap_size in MiB (0 disables memory-mapped I/O)
    #[arg(long, env = "HEALTHSYNC_MMAP_MB", default_value_t = 128)]
    pub mmap_mb: usize,

    /// SQLite page cache size per connection in MiB
    #[arg(long, env = "HEALTHSYNC_CACHE_MB", default_value_t = 16)]
    pub cache_mb: usize,

    /// Maximum compressed and decompressed request body size in MiB
    #[arg(long, env = "HEALTHSYNC_MAX_BODY_MB", default_value_t = 25)]
    pub max_body_mb: usize,

    /// SQLite wal_autocheckpoint threshold in pages
    #[arg(long, env = "HEALTHSYNC_WAL_AUTOCHECKPOINT", default_value_t = 1000)]
    pub wal_autocheckpoint: i64,
}

impl ServerConfig {
    pub fn max_body_bytes(&self) -> usize {
        self.max_body_mb.max(1) * 1024 * 1024
    }
}
