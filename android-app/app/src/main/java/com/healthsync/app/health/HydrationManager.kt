package com.healthsync.app.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Volume
import com.healthsync.app.data.HydrationEntry
import com.healthsync.app.data.HydrationRepository
import com.healthsync.app.network.RawRecordDto
import com.healthsync.app.notification.HydrationReminderManager
import com.healthsync.app.widget.HydrationWidgetProvider
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.math.roundToInt

data class WaterLogResult(
    val entry: HydrationEntry,
    val writtenToHealthConnect: Boolean,
    val todayTotalMl: Int,
)

/**
 * Handles ultra-fast water intake logging from both the App UI and the Home Screen Widget.
 *
 * Design guarantees:
 * 1. Persists locally first (<20ms) and immediately updates the Home Screen Widget.
 * 2. Writes a canonical HydrationRecord to Health Connect with clientRecordId = entry.id
 *    (so Health Connect deduplicates automatically and periodic delta sync pushes it to server).
 * 3. If called from background/widget and Health Connect rejects background writes or lacks
 *    WRITE_HYDRATION permission, keeps entry queued locally and flushes on next foreground open
 *    or falls back to direct upload during HealthSyncEngine sync (zero data loss!).
 */
class HydrationManager(
    private val context: Context,
    private val repository: HydrationRepository,
) {
    companion object {
        private const val TAG = "HydrationManager"
        val WRITE_HYDRATION_PERMISSION: String =
            HealthPermission.getWritePermission(HydrationRecord::class)
    }

    suspend fun logWater(volumeMl: Int): WaterLogResult {
        val safeMl = volumeMl.coerceIn(10, 5000)
        val now = Instant.now()
        val zoneOffset = ZoneId.systemDefault().rules.getOffset(now)
        val entry = HydrationEntry(
            id = "water-${UUID.randomUUID()}",
            epochMillis = now.toEpochMilli(),
            zoneOffsetId = zoneOffset.id,
            volumeMl = safeMl,
            writtenToHealthConnect = false,
            syncedDirectToServer = false,
        )

        repository.addEntry(entry)

        val hcSuccess = tryWriteEntriesToHealthConnect(listOf(entry))
        if (hcSuccess) {
            repository.markWrittenToHealthConnect(setOf(entry.id))
        }

        val updatedState = repository.getState()
        HydrationWidgetProvider.refreshAllWidgets(context)
        HydrationReminderManager.onWaterLogged(context, updatedState)

        return WaterLogResult(
            entry = entry.copy(writtenToHealthConnect = hcSuccess),
            writtenToHealthConnect = hcSuccess,
            todayTotalMl = updatedState.todayTotalMl(),
        )
    }

    suspend fun undoLastToday(): HydrationEntry? {
        val last = repository.getState().lastTodayEntry() ?: return null
        return deleteEntry(last.id)
    }

    suspend fun deleteEntry(entryId: String): HydrationEntry? {
        val removed = repository.removeEntry(entryId) ?: return null
        if (removed.writtenToHealthConnect) {
            tryDeleteFromHealthConnect(removed.id)
        }
        HydrationWidgetProvider.refreshAllWidgets(context)
        return removed
    }

    suspend fun updateDailyGoal(goalMl: Int) {
        repository.setDailyGoalMl(goalMl)
        HydrationWidgetProvider.refreshAllWidgets(context)
    }

    /**
     * Flushes any entries recorded while Health Connect was unavailable (e.g., from desktop widget
     * while app was backgrounded) into Health Connect.
     */
    suspend fun flushPendingToHealthConnect(): Int {
        val pending = repository.getState().entries.filter { !it.writtenToHealthConnect }
        if (pending.isEmpty()) return 0
        val ok = tryWriteEntriesToHealthConnect(pending)
        if (ok) {
            repository.markWrittenToHealthConnect(pending.map { it.id }.toSet())
            return pending.size
        }
        return 0
    }

    /**
     * Reads today's HydrationRecords written by OTHER apps (e.g. OPPO Health) so widget & UI
     * show an accurate combined daily total without double counting HealthSync's own records.
     */
    suspend fun refreshExternalTodayFromHealthConnect() {
        if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) return
        val client = HealthConnectClient.getOrCreate(context)
        val readPerm = HealthPermission.getReadPermission(HydrationRecord::class)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (readPerm !in granted) return

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startOfDay = today.atStartOfDay(zone).toInstant()
        val now = Instant.now()

        runCatching {
            var externalMl = 0
            var pageToken: String? = null
            do {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = HydrationRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startOfDay, now),
                        pageSize = 200,
                        pageToken = pageToken,
                    )
                )
                for (rec in resp.records) {
                    if (rec.metadata.dataOrigin.packageName != context.packageName) {
                        externalMl += (rec.volume.inLiters * 1000.0).roundToInt()
                    }
                }
                pageToken = resp.pageToken
            } while (pageToken != null)

            repository.updateExternalHealthConnectTodayMl(today.toString(), externalMl)
            HydrationWidgetProvider.refreshAllWidgets(context)
        }.onFailure { err ->
            Log.d(TAG, "Skipped external hydration refresh: ${err.message}")
        }
    }

    /**
     * Fallback DTOs for local entries that could neither be written to Health Connect yet
     * nor directly synced to the server yet.
     */
    suspend fun getUnsyncedFallbackRecords(): List<Pair<String, RawRecordDto>> {
        val pending = repository.getState().entries.filter {
            !it.writtenToHealthConnect && !it.syncedDirectToServer
        }
        return pending.map { e ->
            val endInstant = Instant.ofEpochMilli(e.epochMillis)
            val startInstant = endInstant.minusSeconds(1)
            e.id to RawRecordDto(
                recordType = "hydration",
                uid = e.id,
                dataOrigin = context.packageName,
                lastModifiedTime = endInstant.toString(),
                startTime = startInstant.toString(),
                endTime = endInstant.toString(),
                startZoneOffset = e.zoneOffsetId,
                endZoneOffset = e.zoneOffsetId,
                payload = buildJsonObject {
                    put("volume_liters", e.volumeMl / 1000.0)
                    put("volume_ml", e.volumeMl)
                    put("source", "healthsync_local_queue")
                },
                metadata = buildJsonObject {
                    put("recording_method", Metadata.RECORDING_METHOD_MANUAL_ENTRY)
                    put("client_record_id", e.id)
                    put("client_record_version", 1L)
                },
            )
        }
    }

    suspend fun markFallbackRecordsSynced(entryIds: Set<String>) {
        repository.markSyncedDirectToServer(entryIds)
    }

    private suspend fun tryWriteEntriesToHealthConnect(entries: List<HydrationEntry>): Boolean {
        if (entries.isEmpty()) return true
        if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) {
            return false
        }
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            if (WRITE_HYDRATION_PERMISSION !in granted) {
                return false
            }

            val records = entries.map { entry ->
                val endTime = Instant.ofEpochMilli(entry.epochMillis)
                val startTime = endTime.minusSeconds(1)
                val offset = runCatching { ZoneOffset.of(entry.zoneOffsetId) }
                    .getOrElse { ZoneId.systemDefault().rules.getOffset(endTime) }

                HydrationRecord(
                    startTime = startTime,
                    startZoneOffset = offset,
                    endTime = endTime,
                    endZoneOffset = offset,
                    volume = Volume.milliliters(entry.volumeMl.toDouble()),
                    metadata = Metadata.manualEntry(
                        clientRecordId = entry.id,
                        clientRecordVersion = 1L,
                    ),
                )
            }
            client.insertRecords(records)
            true
        }.getOrElse { err ->
            Log.d(TAG, "Deferred Health Connect hydration write (will retry): ${err.message}")
            false
        }
    }

    private suspend fun tryDeleteFromHealthConnect(clientRecordId: String) {
        if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) return
        runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            if (WRITE_HYDRATION_PERMISSION !in granted) return
            client.deleteRecords(
                recordType = HydrationRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(clientRecordId),
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed deleting hydration from Health Connect: ${err.message}")
        }
    }
}
