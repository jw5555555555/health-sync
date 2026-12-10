# HealthSync（OPPO / ColorOS Health Connect 原始数据节能同步方案）

本项目包含两部分：
1. **`android-app/`**：原生 Android App（Kotlin + Jetpack Compose + Health Connect SDK `1.1.0` + WorkManager），面向 OPPO ColorOS 优化，支持全量 40 种 Health Connect 原始数据类型增量同步与精细节能控制。
2. **`server/`**：零第三方依赖的 Python 3 接收服务端（SQLite WAL + GZIP 解压 + Bearer Token 鉴权 + 幂等去重 + 内置状态仪表盘），方便一键启动联调或自托管部署。

---

## 核心功能与节能架构（面向 15~30 分钟高频后台同步）

1. **快速喝水记录与超省电桌面小组件**：
   - App 首页顶部内置「快速喝水记录」卡片：支持 `+150 / +250 / +350 / +500 ml` 一键记录、自定义容量输入、每日饮水目标调节、今日记录明细与误触撤回/删除。
   - **桌面小组件 (`快速喝水记录`)**：可直接在 App 内点击「添加桌面小组件」固定到 OPPO ColorOS 桌面（或桌面双指捏合添加）。采用传统 `RemoteViews` + `updatePeriodMillis="0"`（**零后台定时轮询耗电**），桌面上直接点 `+150` / `+250ml` / `+500` / `撤回` 毫秒级完成记录并给出 Toast 提示。
   - **定时喝水提醒与 OPPO Watch S 手表交互推送**：
     - 采用低功耗 `AlarmManager.setWindow`（5 分钟弹性合并窗口，无需精确闹钟权限），支持自定义间隔（45 分钟 ~ 3 小时）、白天生效时段（夜间零唤醒）、今日达标自动免打扰及刚喝水自动顺延。
     - 推送通知内置 **`+150ml` / `+250ml` / `+500ml`** 静默广播操作按钮（同时兼容标准 `NotificationCompat.Action` 与 `WearableExtender`，`localOnly=false`）。在手机「健康 (HeyTap Health) → 设备 → 消息通知」中开启 `HealthSync` 后，**OPPO Watch S** 抬腕收到提醒可直接点击按钮记水并自动消除通知，无需解锁手机。
   - **双层防丢同步**：记水立即落盘并优先以 `clientRecordId` 写入 Health Connect（自动去重并可被 OPPO 健康读取）；若从桌面点击时系统限制后台写入或尚未授予 `WRITE_HYDRATION`，会自动暂存本地，在下次打开 App 或后台同步时自动补写/兜底上传至服务器。
2. **按类型独立 `ChangesToken` 增量读取**：
   - 仅首次同步或 Token 过期时做时间窗回溯；之后每次只调用 Health Connect `getChanges(token)` 读取新增/更新与删除事件。
   - **零变动零网络请求**：若本次唤醒未检测到新数据或删除事件，**完全不发起 HTTP 请求、不唤醒蜂窝/Wi-Fi 射频模块**，整个后台唤醒在百毫秒内结束。
2. **批量合并 + GZIP 压缩 + 连接复用**：
   - 将多种健康数据合并打包为每批最多 400 条的 JSON，默认启用 `Content-Encoding: gzip` 压缩（原始心率/步数 JSON 体积可压缩 80%~90%），极大缩短射频发射时间。
   - 全局复用单个 `OkHttpClient` 连接池与 TLS 会话；仅在服务端返回 2xx 后才提交新的 `ChangesToken`，失败时不会丢数据，且服务端基于 `(device_id, uid)` 做幂等 Upsert 不重复。
3. **系统级节电调度（绝无常驻前台服务 / WakeLock）**：
   - 使用 `WorkManager` `PeriodicWorkRequest` + `flexInterval`（5 分钟弹性窗口），允许 Android JobScheduler 与系统其他任务合并唤醒，显著减少 CPU 和基带唤醒次数。
   - 内置**夜间静默省电时段（默认 23:00–07:00，可随时关闭）**、**低电量自动暂停**、**可选仅 Wi-Fi / 仅充电**，以及网络异常时的 **指数退避重试**。

---

## 快速开始

### 第一步：启动伴生接收服务端

服务端仅依赖 Python 3 标准库，无需安装任何第三方包：

```bash
cd server
python server.py --host 0.0.0.0 --port 8765 --token your-secret-token --db data/healthsync.db
```

启动后：
- 浏览器访问 `http://<你的电脑或服务器IP>:8765/` 可查看实时同步统计仪表盘。
- 运行单元测试验证服务端：
  ```bash
  python -m unittest discover -s server -p "test_*.py" -v
  ```

### 第二步：编译并安装 Android App

- **方式 A（本机 Android Studio）**：
  1. 用 Android Studio 打开 `android-app/` 目录，等待 Gradle Sync 完成。
  2. 连接 OPPO 手机（开启 USB 调试）直接点击 Run，或执行 `Build -> Build APK(s)` 安装到手机。
- **方式 B（无需本机安装 Android SDK，使用 GitHub Actions）**：
  1. 将本仓库推送到 GitHub。
  2. 在仓库 `Actions` 页面运行 `Build Android APK` 工作流，直接下载生成的 `HealthSync-debug-apk` 并传到 OPPO 手机安装。

### 第三步：OPPO / ColorOS 手机配置（关键）

由于 OPPO ColorOS 的后台冻结机制较严格，若希望每 15~30 分钟稳定自动增量同步，请在安装打开 HealthSync 后按 App 首页提示完成以下 3 步（首页提供快捷跳转按钮）：

1. **开启 Health Connect 权限**：
   - 点击「一键申请权限」，勾选需要同步的数据类型。
   - 进入系统 **Health Connect → 应用权限 → HealthSync → 额外访问权限**，务必开启 **「在后台访问数据」**（以及按需开启「访问历史数据」以拉取 30 天前数据）。
   - 同时确认 OPPO「健康 (HeyTap Health)」已在 Health Connect 中开启数据写入同步。
2. **关闭电池优化并允许后台行为**：
   - 在 App 首页点击「忽略电池优化」并允许。
   - 点击「自启动/耗电」或「应用详情 → 耗电管理」，开启 **允许完全后台行为** 与 **允许自启动**。
3. **配置服务器并测试**：
   - 填写服务器地址（例如局域网 `http://192.168.1.100:8765` 或公网 HTTPS 域名）和 Bearer Token。
   - 点击「保存配置」→「测试连接」→「立即增量同步」验证首次全量回溯。

---

## REST API 同步协议（对接自定义服务器）

若你想用自己的后端替代 `server/server.py`，只需实现以下两个接口：

### 1. 健康检查：`GET /api/v1/health`
- Header：`Authorization: Bearer <token>`（若配置了 Token）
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
  - `Content-Encoding: gzip`（当 App 开启 GZIP 压缩时携带）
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
      "app_version": "1.0.0"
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
- 幂等建议：以 `(device.device_id, record.uid)` 为联合唯一键执行 `UPSERT`。

---

## 参考文档

- Android Health Connect 官方开发文档：<https://developer.android.com/health-and-fitness/guides/health-connect>
- Google Health API 官方文档（云端 API）：<https://developers.google.com/health>
