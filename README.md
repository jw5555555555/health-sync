# HealthSync（OPPO ColorOS / Watch S 个人健康同步与训练伴侣）

HealthSync 是一套面向 **OPPO ColorOS** 与 **OPPO Watch S** 深度优化的个人健康数据同步、饮水提醒与健身记录方案，包含三个核心组件：

1. **`android-app/`**（`v1.2.0`）：原生 Android App（Kotlin + Jetpack Compose + Material 3 / ColorOS Aquamorphic UI + Health Connect SDK `1.1.0` + WorkManager）。支持全量 40 种 Health Connect 原始数据增量同步、超省电喝水记录与手表交互通知、以及健身房力量+心肺记录。
2. **`server-rs/`**（**推荐生产部署**）：基于 Rust（Axum + Tokio + 静态内置 SQLite WAL）编写的高性能伴生接收服务端，专为 **树莓派 Ubuntu (ARM64)** 与低功耗自托管服务器优化。与 Python 版服务端保持 100% REST API 及数据库 Schema 兼容。
3. **`server/`**：零第三方依赖的 Python 3 标准库接收服务端（SQLite WAL + GZIP 解压 + Bearer Token 鉴权 + 内置仪表盘），适合本地快速联调与原型验证。

---

## 目录结构

```text
healthsync/
├── android-app/   # Android 客户端源码（Kotlin + Jetpack Compose）
├── server-rs/     # Rust 高性能伴生服务端（推荐部署于树莓派 Ubuntu）
│   ├── src/       # Axum 异步服务、SQLite 读写分离池、RawValue 零拷贝直通、统计缓存
│   ├── deploy/    # systemd 服务单元（healthsync.service）与环境变量模板
│   └── tests/     # 集成测试（鉴权、GZIP 炸弹防护、并发读写、旧库兼容等）
└── server/        # Python 3 零依赖参考服务端与单元测试
```

---

## 核心功能与节能架构

### 1. 快速喝水记录与 OPPO Watch S 交互推送
- **首页快捷记水**：支持 `+150 / +250 / +350 / +500 ml` 一键记录、自定义容量、每日目标调节、今日明细与误触撤回/删除。
- **超省电桌面小组件**：采用原生 `RemoteViews` + `updatePeriodMillis="0"`（**零后台定时轮询耗电**），适配 ColorOS 浅色/深色模式，桌面上直接点按毫秒级记水。
- **OPPO Watch S 手表直达交互**：采用低功耗 `AlarmManager.setWindow`（5 分钟弹性合并窗口，无需精确闹钟权限），支持白天生效时段、今日达标免打扰与刚喝水顺延。通知内置 **`+150ml` / `+250ml` / `+500ml`** 静默操作按钮（兼容 `NotificationCompat.Action` 与 `WearableExtender`，`localOnly=false`），在手表抬腕收到提醒后可直接点击记水并自动消除通知。
- **双层防丢同步**：记水立即本地落盘并优先以 `clientRecordId` 写入 Health Connect（去重且可被 OPPO 健康读取）；后台受限或未授权限时自动暂存本地，后续同步时兜底上传。

### 2. 健身锻炼记录（Gym Workout Logger）
- 面向羽毛球专项的 **周一（下肢 + 核心） / 周四（上肢 + 心肺）** 双分化训练预设，支持每组重量/次数微调步进器、器械档位/座椅记忆备注、前台休息计时器与训练历史回顾。
- 为避免与 OPPO Watch S 自动记录的 `ExerciseSessionRecord` 冲突重复，健身房组数明细不回写 Health Connect，而是以 `record_type = "workout_log"` 直接同步至个人服务端。

### 3. 按类型独立 `ChangesToken` 增量同步与系统级省电
- **零变动零网络请求**：按 40 种 Health Connect 数据类型维护独立 `ChangesToken`，仅首次或 Token 过期时回溯时间窗；无新增或删除记录时**完全不发起 HTTP 请求**。
- **批量压缩 + 事务提交**：每批合并打包并默认开启 `Content-Encoding: gzip` 流式压缩（心率/步数等原始 JSON 可压缩 80%~90%），全局复用单个 `OkHttpClient` 连接池，仅在服务端返回 `2xx` 后原子提交新 `ChangesToken`。
- **绝无常驻前台服务 / WakeLock**：由 `WorkManager` `PeriodicWorkRequest` + `flexInterval` 调度，内置夜间静默时段（默认 23:00–07:00）、低电量暂停、可选仅 Wi-Fi / 仅充电与指数退避重试。

---

## 快速开始

### 第一步：部署伴生接收服务端

#### 方式 A：Rust 高性能服务端（推荐，适用于树莓派 Ubuntu）

针对树莓派 ARM64 硬件与 SD 卡/SSD I/O 做了专门优化：
- **SQLite WAL 单写多读池 + `prepare_cached`**：1 个 `BEGIN IMMEDIATE` 写连接与多个 `query_only` 读连接分离，读写互不阻塞；启用 `synchronous=NORMAL`、`temp_store=MEMORY`、`mmap_size=128MiB` 与局部覆盖索引。
- **零拷贝 JSON 直通（`RawValue`）**：写入不构建中间 DOM 树，读取 `/api/v1/records` 直接透传数据库中的 JSON 字符串，大幅降低 CPU 与堆内存开销。
- **代际防竞态统计缓存 + 有界流式 GZIP 解压**：`/api/v1/health`、`/api/v1/stats` 与仪表盘微秒级响应；严格限制解压字节上限防止 OOM；支持 `SIGINT`/`SIGTERM` 优雅停机与自动 WAL Checkpoint。

在树莓派 Ubuntu 上编译与运行（详细 `systemd` 配置参见 [`server-rs/README.md`](server-rs/README.md)）：

```bash
cd server-rs
RUSTFLAGS="-C target-cpu=native" cargo build --release

# 直接运行测试或启动服务
cargo test
./target/release/healthsync-server \
  --host 0.0.0.0 \
  --port 8765 \
  --token your-secret-token \
  --db /var/lib/healthsync/healthsync.db
```

> **从 Python 版平滑迁移**：可直接将旧版 `server/data/healthsync.db` 拷贝给 Rust 服务端使用，表结构完全兼容。

#### 方式 B：Python 3 零依赖服务端（适合本地快速联调）

无需安装任何第三方依赖或编译器，直接运行：

```bash
cd server
python3 server.py --host 0.0.0.0 --port 8765 --token your-secret-token --db data/healthsync.db

# 运行 Python 服务端单元测试
python3 -m unittest discover -s server -p "test_*.py" -v
```

启动后，浏览器访问 `http://<服务器IP>:8765/` 即可查看实时同步统计仪表盘。

---

### 第二步：编译并安装 Android App

- **方式 A（命令行编译 Release APK）**：
  ```bash
  cd android-app
  ./gradlew assembleRelease --no-daemon
  ```
  产物位于 `android-app/app/build/outputs/apk/release/app-release.apk`（已启用 R8 优化，约 3.3 MB）。也可直接使用 Android Studio 打开 `android-app/` 运行。
- **方式 B（GitHub Actions 云端构建）**：
  仓库已配置 [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)，推送代码或在 GitHub `Actions` 页面触发 `Build Android APK` 后可直接下载 `HealthSync-debug-apk` 产物。

---

### 第三步：OPPO / ColorOS 手机配置（关键）

由于 OPPO ColorOS 对后台管控较严格，若希望稳定自动增量同步，请在安装打开 HealthSync 后在「设置」页按指引完成以下配置：

1. **开启 Health Connect 权限**：
   - 授权需要同步的数据类型，并在系统 **Health Connect → 应用权限 → HealthSync → 额外访问权限** 中开启 **「在后台访问数据」**（按需开启「访问历史数据」）。
   - 确认 OPPO **「健康 (HeyTap Health)」** 已开启向 Health Connect 写入数据。
2. **后台保活与手表通知**：
   - 开启 **忽略电池优化**、**允许完全后台行为** 与 **允许自启动**。
   - 如需在 **OPPO Watch S** 上点击记水提醒，请在手机「健康 (HeyTap Health) → 设备 → 消息通知」中开启 `HealthSync` 通知转发。
3. **配置服务器并验证**：
   - 填写树莓派或服务器地址（如 `http://192.168.1.100:8765` 或内网穿透/HTTPS 域名）及 Bearer Token。
   - 点击 **「保存配置」→「测试连接」→「立即增量同步」** 完成验证。

---

## REST API 同步协议

如需自建兼容后端，核心需实现以下接口（完整行为可参考 [`server-rs/src/handlers.rs`](server-rs/src/handlers.rs) 与 [`server/server.py`](server/server.py)）：

| 方法与路径 | 鉴权 | 说明 |
|---|---|---|
| `GET /` | 无 | HTML 实时同步统计仪表盘 |
| `GET /api/v1/health`（兼容 `/health`） | Bearer Token | 服务健康状态与记录总数统计 |
| `GET /api/v1/stats` | Bearer Token | 按 `record_type` 分类统计及最近 20 个同步批次 |
| `GET /api/v1/records` | Bearer Token | 分页查询记录（支持 `type`、`limit`、`offset`、`include_deleted`） |
| `POST /api/v1/sync/batch` | Bearer Token | 批量增量 Upsert 与软删除（支持 `Content-Encoding: gzip` 及分块传输） |

### 1. 健康检查：`GET /api/v1/health`
- Header：`Authorization: Bearer <token>`（配置 Token 时必填）
- 响应 `200 OK`：
  ```json
  {
    "status": "ok",
    "server_time": "2026-12-10T15:02:45Z",
    "total_records": 1200,
    "active_records": 1190,
    "deleted_records": 10
  }
  ```

### 2. 批量增量上传：`POST /api/v1/sync/batch`
- Headers：
  - `Content-Type: application/json; charset=utf-8`
  - `Content-Encoding: gzip`（开启 GZIP 压缩时携带）
  - `Authorization: Bearer <token>`
  - `X-Device-Id: <uuid>`
- Request Body（解压后）：
  ```json
  {
    "schema_version": 1,
    "batch_id": "uuid",
    "device": {
      "device_id": "app-generated-uuid",
      "manufacturer": "OPPO",
      "model": "PKB110",
      "android_version": "15",
      "sdk_int": 35,
      "app_version": "1.2.0"
    },
    "sent_at": "2026-12-10T15:05:00Z",
    "sync_mode": "incremental",
    "upserts": [
      {
        "record_type": "heart_rate",
        "uid": "health-connect-record-id",
        "data_origin": "com.heytap.health",
        "last_modified_time": "2026-12-10T15:00:00Z",
        "start_time": "2026-12-10T14:55:00Z",
        "end_time": "2026-12-10T15:00:00Z",
        "start_zone_offset": "+08:00",
        "end_zone_offset": "+08:00",
        "payload": {
          "samples": [
            { "time": "2026-12-10T14:55:00Z", "beats_per_minute": 72 }
          ]
        },
        "metadata": {
          "recording_method": 1,
          "client_record_version": 0,
          "device": { "manufacturer": "OPPO", "model": "OPPO Watch", "type": 2 }
        }
      }
    ],
    "deletions": [
      { "uid": "deleted-record-id", "detected_at": "2026-12-10T15:05:00Z" }
    ]
  }
  ```
- 幂等策略：以 `(device.device_id, record.uid)` 为联合主键执行 `UPSERT`。

---

## 参考文档

- Android Health Connect 官方开发文档：<https://developer.android.com/health-and-fitness/guides/health-connect>
- Google Health API 官方文档（云端 API）：<https://developers.google.com/health>
