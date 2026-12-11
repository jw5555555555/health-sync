# HealthSync Companion Server (Rust / Raspberry Pi Ubuntu 版)

面向树莓派（Raspberry Pi 4/5，Ubuntu Server ARM64）的高性能、低内存占用 HealthSync 伴生接收服务端，与 `server/server.py` 保持 **100% REST API 协议与 SQLite 数据库 Schema 兼容**。

---

## 核心性能优化点

1. **SQLite WAL 读写分离 + 预编译语句缓存**：
   - 1 个专用写连接（`BEGIN IMMEDIATE`）配合 `prepare_cached`，消除写冲突与重复 SQL 编译开销。
   - 4 个只读连接池（`SQLITE_OPEN_READ_ONLY` + `PRAGMA query_only=ON`），使仪表盘、`/api/v1/stats`、`/api/v1/records` 查询与大批量写入互不阻塞。
   - 针对树莓派 SD 卡/SSD 优化：`WAL` + `synchronous=NORMAL` + `temp_store=MEMORY` + `mmap_size=128MiB` + `cache_size=16MiB` + `journal_size_limit=64MiB`，以及覆盖局部索引（`idx_records_active_type_start`、`idx_records_active_order`）。
2. **零拷贝 JSON 直通（`serde_json::value::RawValue`）**：
   - 写入时单次扫描验证 `payload` / `metadata` 并直接切片入库，不构建庞大中间 `Value` DOM 树。
   - 读取 `/api/v1/records` 时将 SQLite 中存储的 JSON 字符串零解析直接嵌入 HTTP 响应，大幅降低树莓派 CPU 与堆内存分配。
3. **代际防竞态统计缓存**：
   - 内存缓存 `/api/v1/health`、`/api/v1/stats` 与仪表盘统计结果，无新数据时微秒级响应、零磁盘 I/O；每次 `ingest_batch` 提交后通过原子版本号（`stats_generation`）自动失效并杜绝并发脏回填。
4. **流式有界 GZIP 解压 & 分块传输支持**：
   - 原生支持 Android 客户端开启 GZIP 时的 `Transfer-Encoding: chunked` 请求；使用 `MultiGzDecoder.take(max_body_bytes + 1)` 防止恶意或异常压缩包耗尽树莓派内存。
   - 所有 CPU 密集工作（GZIP 解压、JSON 解析、SQLite 事务）均卸载至 Tokio `spawn_blocking` 线程池，不阻塞网络事件循环。
5. **优雅停机（`SIGINT` / `SIGTERM`）**：
   - 收到 `systemctl stop` 时先排空在途请求，再执行 `PRAGMA optimize; PRAGMA wal_checkpoint(TRUNCATE);` 将 WAL 安全刷回主库。

---

## 在树莓派 Ubuntu 上编译与部署

### 1. 树莓派本地编译（推荐，支持针对 Pi CPU 指令集优化）

```bash
# 安装 Rust 工具链（如未安装）
curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh
source "$HOME/.cargo/env"

# 进入目录并针对本机 ARM64 CPU（Pi 4 Cortex-A72 / Pi 5 Cortex-A76）编译 Release
cd server-rs
RUSTFLAGS="-C target-cpu=native" cargo build --release
```

编译产物位于 `target/release/healthsync-server`（静态内置 SQLite 3，无 `libsqlite3-dev` 外部运行时依赖）。

### 2. 配置 systemd 常驻服务

```bash
# 创建专用系统用户与数据目录
sudo useradd --system --no-create-home --shell /usr/sbin/nologin healthsync
sudo mkdir -p /var/lib/healthsync /etc/healthsync
sudo chown -R healthsync:healthsync /var/lib/healthsync

# 安装二进制与配置文件
sudo install -m 755 target/release/healthsync-server /usr/local/bin/healthsync-server
sudo cp deploy/healthsync.env.example /etc/healthsync/healthsync.env
sudo chmod 600 /etc/healthsync/healthsync.env
sudo chown root:healthsync /etc/healthsync/healthsync.env

# 修改 /etc/healthsync/healthsync.env 中的 HEALTHSYNC_TOKEN
sudo nano /etc/healthsync/healthsync.env

# 注册并启动服务
sudo cp deploy/healthsync.service /etc/systemd/system/healthsync.service
sudo systemctl daemon-reload
sudo systemctl enable --now healthsync
sudo systemctl status healthsync
```

> **从旧版 Python `server.py` 迁移**：直接将原 `healthsync.db`（连同可选的 `-wal`/`-shm`）复制到 `/var/lib/healthsync/healthsync.db` 并设置属主 `chown healthsync:healthsync /var/lib/healthsync/healthsync.db*` 即可无缝接管，原有记录完全保留。

---

## 常用参数与环境变量

| CLI 参数 | 环境变量 | 默认值 | 说明 |
|---|---|---|---|
| `--host` | `HEALTHSYNC_HOST` | `0.0.0.0` | 监听地址 |
| `--port` | `HEALTHSYNC_PORT` | `8765` | 监听端口 |
| `--token` | `HEALTHSYNC_TOKEN` | `""` | Bearer Token（为空则关闭鉴权） |
| `--db` | `HEALTHSYNC_DB` | `data/healthsync.db` | SQLite 路径（`:memory:` 用于测试） |
| `--workers` | `HEALTHSYNC_WORKERS` | `0` | Tokio 工作线程数（`0` 为自动匹配核心数） |
| `--read-pool-size` | `HEALTHSYNC_READ_POOL` | `4` | SQLite 只读连接池大小 |
| `--mmap-mb` | `HEALTHSYNC_MMAP_MB` | `128` | SQLite `mmap_size` (MiB，`0` 为禁用) |
| `--cache-mb` | `HEALTHSYNC_CACHE_MB` | `16` | 单连接页缓存大小 (MiB) |
| `--max-body-mb` | `HEALTHSYNC_MAX_BODY_MB` | `25` | 单批请求压缩与解压上限 (MiB) |
| `--wal-autocheckpoint` | `HEALTHSYNC_WAL_AUTOCHECKPOINT` | `1000` | WAL 自动检查点页阈值 |

---

## 单元测试

```bash
cd server-rs
cargo test
```
