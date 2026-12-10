package com.healthsync.app.health

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.healthsync.app.BuildConfig
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.data.SyncSettingsRepository
import com.healthsync.app.data.WorkoutRepository
import com.healthsync.app.network.DeletionDto
import com.healthsync.app.network.DeviceInfoDto
import com.healthsync.app.network.RawRecordDto
import com.healthsync.app.network.SyncApiClient
import com.healthsync.app.network.SyncBatchRequestDto
import com.healthsync.app.widget.HydrationWidgetProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

sealed class SyncOutcome {
    data class Success(
        val upserted: Int,
        val deleted: Int,
        val durationMs: Long,
        val message: String,
    ) : SyncOutcome()

    data class Skipped(val reason: String) : SyncOutcome()
    data class RetryableError(val reason: String) : SyncOutcome()
    data class PermanentError(val reason: String) : SyncOutcome()
}

/**
 * Battery-conscious incremental Health Connect sync engine.
 *
 * Key energy optimizations:
 * 1. Uses per-record-type ChangesToken for strict delta reads (milliseconds when idle).
 * 2. Skips HTTP completely when there are 0 changes (avoids waking cellular/Wi-Fi radio).
 * 3. Batches across all record types into minimal GZIP-compressed POST requests.
 * 4. Commits new ChangesTokens only after server confirms 2xx (idempotent & crash-safe).
 */
class HealthSyncEngine(
    private val context: Context,
    private val settingsRepo: SyncSettingsRepository,
    private val apiClient: SyncApiClient,
    private val hydrationManager: HydrationManager,
    private val workoutRepository: WorkoutRepository,
) {
    companion object {
        private const val TAG = "HealthSyncEngine"
        private const val BATCH_SIZE = 400
        private const val PAGE_SIZE = 500
        private const val MAX_STANDARD_LOOKBACK_DAYS = 29
        private val LOG_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
    }

    private val syncMutex = Mutex()

    suspend fun runSync(isBackground: Boolean, forceFullResync: Boolean = false): SyncOutcome {
        return syncMutex.withLock {
            val startedMs = System.currentTimeMillis()
            val settings = settingsRepo.getSettings()

            if (isBackground && isInsideQuietHours(settings)) {
                val msg = "处于夜间静默省电时段 (${settings.quietStartHour}:00-${settings.quietEndHour}:00)，跳过后台同步"
                return@withLock SyncOutcome.Skipped(msg)
            }

            if (settings.serverUrl.isBlank()) {
                val msg = "尚未配置目标服务器 URL"
                recordOutcome("未配置", msg, 0L, startedMs)
                return@withLock SyncOutcome.PermanentError(msg)
            }

            val sdkStatus = HealthConnectClient.getSdkStatus(context)
            if (sdkStatus != HealthConnectClient.SDK_AVAILABLE) {
                val msg = "Health Connect 不可用 (status=$sdkStatus)"
                recordOutcome("环境异常", msg, 0L, startedMs)
                return@withLock SyncOutcome.PermanentError(msg)
            }

            val client = HealthConnectClient.getOrCreate(context)
            val granted = runCatching { client.permissionController.getGrantedPermissions() }
                .getOrElse { err ->
                    val msg = "读取 Health Connect 权限失败: ${err.message}"
                    recordOutcome("权限异常", msg, 0L, startedMs)
                    return@withLock SyncOutcome.RetryableError(msg)
                }

            if (isBackground && HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted) {
                val msg = "缺少后台读取权限，请在 Health Connect 额外访问权限中允许后台访问"
                recordOutcome("缺少后台权限", msg, 0L, startedMs)
                return@withLock SyncOutcome.PermanentError(msg)
            }

            val candidateSpecs = HealthDataCatalog.specsForCategories(settings.enabledCategories, client)
            val grantedSpecs = candidateSpecs.filter { it.readPermission in granted }
            val unsyncedWorkouts = workoutRepository.getUnsyncedSessionsAsDtos(context.packageName)
            if (grantedSpecs.isEmpty() && unsyncedWorkouts.isEmpty()) {
                val msg = "未授予任何 Health Connect 数据读取权限"
                recordOutcome("未授权", msg, 0L, startedMs)
                return@withLock SyncOutcome.PermanentError(msg)
            }

            val hasHistoryPermission = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted
            val effectiveLookbackDays = if (hasHistoryPermission) {
                settings.initialLookbackDays
            } else {
                minOf(settings.initialLookbackDays, MAX_STANDARD_LOOKBACK_DAYS)
            }

            val existingTokens = if (forceFullResync) {
                emptyMap()
            } else {
                settingsRepo.getChangesTokens()
            }
            val updatedTokens = existingTokens.toMutableMap()

            val collectedUpserts = mutableListOf<RawRecordDto>()
            val collectedDeletions = mutableListOf<DeletionDto>()
            var usedFullBackfill = false
            var failedTypes = 0

            // Flush any water entries recorded from desktop widget into Health Connect first
            hydrationManager.flushPendingToHealthConnect()

            for (spec in grantedSpecs) {
                try {
                    val savedToken = existingTokens[spec.key]
                    if (savedToken == null) {
                        usedFullBackfill = true
                        val newToken = backfillSpec(
                            client = client,
                            spec = spec,
                            lookbackDays = effectiveLookbackDays,
                            outUpserts = collectedUpserts,
                        )
                        updatedTokens[spec.key] = newToken
                    } else {
                        val deltaResult = readDeltaForSpec(
                            client = client,
                            spec = spec,
                            token = savedToken,
                            lookbackDays = effectiveLookbackDays,
                            outUpserts = collectedUpserts,
                            outDeletions = collectedDeletions,
                        )
                        if (deltaResult.didFallbackBackfill) usedFullBackfill = true
                        updatedTokens[spec.key] = deltaResult.nextToken
                    }
                } catch (se: SecurityException) {
                    // Permission might have been revoked mid-flight; skip gracefully.
                    Log.w(TAG, "SecurityException reading ${spec.key}: ${se.message}")
                    failedTypes++
                } catch (e: Exception) {
                    Log.w(TAG, "Failed reading ${spec.key}: ${e.message}", e)
                    failedTypes++
                }
            }

            // Fallback: include local water entries that couldn't be written to Health Connect yet
            val fallbackHydration = hydrationManager.getUnsyncedFallbackRecords()
            if (fallbackHydration.isNotEmpty()) {
                collectedUpserts.addAll(fallbackHydration.map { it.second })
            }

            // Include unsynced local gym workout sessions
            if (unsyncedWorkouts.isNotEmpty()) {
                collectedUpserts.addAll(unsyncedWorkouts.map { it.second })
            }

            // Refresh widget display (keeps daily total accurate across midnight with zero extra alarms)
            HydrationWidgetProvider.refreshAllWidgets(context)

            // Ultra-low-power fast path: zero changes => ZERO network traffic!
            if (collectedUpserts.isEmpty() && collectedDeletions.isEmpty()) {
                if (updatedTokens != existingTokens) {
                    settingsRepo.saveChangesTokens(updatedTokens)
                }
                val duration = System.currentTimeMillis() - startedMs
                val msg = if (failedTypes > 0) {
                    "无新数据（零网络请求，${failedTypes} 项类型读取跳过）"
                } else {
                    "无新数据（零网络请求，耗时 ${duration}ms）"
                }
                recordOutcome("已是最新", msg, 0L, startedMs)
                return@withLock SyncOutcome.Success(0, 0, duration, msg)
            }

            val deviceInfo = DeviceInfoDto(
                deviceId = settings.deviceId.ifBlank { settingsRepo.ensureDeviceId() },
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                androidVersion = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                appVersion = BuildConfig.VERSION_NAME,
            )
            val syncMode = when {
                forceFullResync -> "full_resync"
                usedFullBackfill -> "backfill_and_incremental"
                else -> "incremental"
            }

            try {
                uploadInChunks(
                    settings = settings,
                    deviceInfo = deviceInfo,
                    syncMode = syncMode,
                    upserts = collectedUpserts,
                    deletions = collectedDeletions,
                )
            } catch (ioe: IOException) {
                val msg = "网络上传失败（将在下次重试，不丢数据）: ${ioe.message}"
                recordOutcome("上传失败", msg, 0L, startedMs)
                return@withLock SyncOutcome.RetryableError(msg)
            } catch (e: Exception) {
                val msg = "上传异常: ${e.message}"
                recordOutcome("上传异常", msg, 0L, startedMs)
                return@withLock SyncOutcome.RetryableError(msg)
            }

            // Commit tokens strictly AFTER all chunks succeeded
            settingsRepo.saveChangesTokens(updatedTokens)
            if (fallbackHydration.isNotEmpty()) {
                hydrationManager.markFallbackRecordsSynced(fallbackHydration.map { it.first }.toSet())
            }
            if (unsyncedWorkouts.isNotEmpty()) {
                workoutRepository.markSessionsSynced(unsyncedWorkouts.map { it.first }.toSet())
            }

            val duration = System.currentTimeMillis() - startedMs
            val totalSent = collectedUpserts.size.toLong()
            val msg = "同步成功：+${collectedUpserts.size} 条，删除 ${collectedDeletions.size} 条（耗时 ${duration}ms）"
            recordOutcome("同步成功", msg, totalSent, startedMs)
            SyncOutcome.Success(
                upserted = collectedUpserts.size,
                deleted = collectedDeletions.size,
                durationMs = duration,
                message = msg,
            )
        }
    }

    private data class DeltaReadResult(
        val nextToken: String,
        val didFallbackBackfill: Boolean,
    )

    private suspend fun readDeltaForSpec(
        client: HealthConnectClient,
        spec: HealthRecordSpec<out Record>,
        token: String,
        lookbackDays: Int,
        outUpserts: MutableList<RawRecordDto>,
        outDeletions: MutableList<DeletionDto>,
    ): DeltaReadResult {
        var currentToken = token
        var hasMore = true
        val nowIso = Instant.now().toString()

        while (hasMore) {
            val response = client.getChanges(currentToken)
            if (response.changesTokenExpired) {
                val freshToken = backfillSpec(client, spec, lookbackDays, outUpserts)
                return DeltaReadResult(freshToken, didFallbackBackfill = true)
            }

            for (change in response.changes) {
                when (change) {
                    is UpsertionChange -> {
                        outUpserts.add(RawRecordSerializer.serialize(change.record, spec.key))
                    }
                    is DeletionChange -> {
                        outDeletions.add(DeletionDto(uid = change.recordId, detectedAt = nowIso))
                    }
                }
            }

            currentToken = response.nextChangesToken
            hasMore = response.hasMore
        }

        return DeltaReadResult(currentToken, didFallbackBackfill = false)
    }

    private suspend fun <T : Record> backfillSpec(
        client: HealthConnectClient,
        spec: HealthRecordSpec<T>,
        lookbackDays: Int,
        outUpserts: MutableList<RawRecordDto>,
    ): String {
        // Acquire token BEFORE reading historical range so nothing written during backfill is missed.
        val freshToken = client.getChangesToken(
            ChangesTokenRequest(recordTypes = setOf(spec.recordClass))
        )

        val endTime = Instant.now()
        val startTime = endTime.minus(lookbackDays.toLong(), ChronoUnit.DAYS)
        var pageToken: String? = null

        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = spec.recordClass,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                    pageSize = PAGE_SIZE,
                    pageToken = pageToken,
                )
            )
            for (record in response.records) {
                outUpserts.add(RawRecordSerializer.serialize(record, spec.key))
            }
            pageToken = response.pageToken
        } while (pageToken != null)

        return freshToken
    }

    private suspend fun uploadInChunks(
        settings: SyncSettings,
        deviceInfo: DeviceInfoDto,
        syncMode: String,
        upserts: List<RawRecordDto>,
        deletions: List<DeletionDto>,
    ) {
        val upsertChunks = if (upserts.isEmpty()) listOf(emptyList()) else upserts.chunked(BATCH_SIZE)
        val deletionChunks = deletions.chunked(BATCH_SIZE)
        val totalChunks = maxOf(upsertChunks.size, deletionChunks.size)

        for (i in 0 until totalChunks) {
            val chunkUpserts = upsertChunks.getOrElse(i) { emptyList() }
            val chunkDeletions = deletionChunks.getOrElse(i) { emptyList() }
            if (chunkUpserts.isEmpty() && chunkDeletions.isEmpty()) continue

            val batch = SyncBatchRequestDto(
                batchId = UUID.randomUUID().toString(),
                device = deviceInfo,
                sentAt = Instant.now().toString(),
                syncMode = syncMode,
                upserts = chunkUpserts,
                deletions = chunkDeletions,
            )
            apiClient.uploadBatch(
                baseUrl = settings.serverUrl,
                bearerToken = settings.bearerToken,
                batch = batch,
                gzipEnabled = settings.gzipEnabled,
            )
        }
    }

    private fun isInsideQuietHours(settings: SyncSettings): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = settings.quietStartHour
        val end = settings.quietEndHour
        if (start == end) return false
        val currentHour = LocalTime.now(ZoneId.systemDefault()).hour
        return if (start < end) {
            currentHour in start until end
        } else {
            // Wraps past midnight, e.g., 23:00 -> 07:00
            currentHour >= start || currentHour < end
        }
    }

    private suspend fun recordOutcome(
        status: String,
        message: String,
        uploadedDelta: Long,
        startedMs: Long,
    ) {
        val durationMs = System.currentTimeMillis() - startedMs
        val ts = LOG_TIME_FMT.format(Instant.now().atZone(ZoneId.systemDefault()))
        val logLine = "[$ts] $status - $message"
        settingsRepo.recordSyncResult(
            status = status,
            message = message,
            uploadedDelta = uploadedDelta,
            durationMs = durationMs,
            logLine = logLine,
        )
    }
}
