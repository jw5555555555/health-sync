package com.healthsync.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.healthsync.app.health.HealthCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "health_sync_prefs"
)

data class SyncSettings(
    val serverUrl: String = "",
    val bearerToken: String = "",
    val deviceId: String = "",
    val autoSyncEnabled: Boolean = true,
    val syncIntervalMinutes: Long = 30L,
    val wifiOnly: Boolean = false,
    val requireBatteryNotLow: Boolean = true,
    val requireCharging: Boolean = false,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val gzipEnabled: Boolean = true,
    val initialLookbackDays: Int = 30,
    val enabledCategories: Set<String> = HealthCategory.entries.map { it.name }.toSet(),
    val lastSyncTimeMs: Long = 0L,
    val lastSyncStatus: String = "未同步",
    val lastSyncMessage: String = "请先配置服务器地址并授予 Health Connect 权限",
    val lastSyncDurationMs: Long = 0L,
    val totalUploadedRecords: Long = 0L,
    val recentLogs: List<String> = emptyList(),
)

class SyncSettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val BEARER_TOKEN = stringPreferencesKey("bearer_token")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_INTERVAL_MINUTES = longPreferencesKey("sync_interval_minutes")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val REQUIRE_BATTERY_NOT_LOW = booleanPreferencesKey("require_battery_not_low")
        val REQUIRE_CHARGING = booleanPreferencesKey("require_charging")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val GZIP_ENABLED = booleanPreferencesKey("gzip_enabled")
        val INITIAL_LOOKBACK_DAYS = intPreferencesKey("initial_lookback_days")
        val ENABLED_CATEGORIES = stringSetPreferencesKey("enabled_categories")
        val CHANGES_TOKENS_JSON = stringPreferencesKey("changes_tokens_json")
        val LAST_SYNC_TIME_MS = longPreferencesKey("last_sync_time_ms")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("last_sync_message")
        val LAST_SYNC_DURATION_MS = longPreferencesKey("last_sync_duration_ms")
        val TOTAL_UPLOADED_RECORDS = longPreferencesKey("total_uploaded_records")
        val RECENT_LOGS_JSON = stringPreferencesKey("recent_logs_json")
    }

    val settingsFlow: Flow<SyncSettings> = context.syncDataStore.data.map { prefs ->
        val logsJson = prefs[Keys.RECENT_LOGS_JSON]
        val logs = if (logsJson.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(logsJson) }.getOrDefault(emptyList())
        }

        SyncSettings(
            serverUrl = prefs[Keys.SERVER_URL].orEmpty(),
            bearerToken = prefs[Keys.BEARER_TOKEN].orEmpty(),
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 30L,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            requireBatteryNotLow = prefs[Keys.REQUIRE_BATTERY_NOT_LOW] ?: true,
            requireCharging = prefs[Keys.REQUIRE_CHARGING] ?: false,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: true,
            quietStartHour = prefs[Keys.QUIET_START_HOUR] ?: 23,
            quietEndHour = prefs[Keys.QUIET_END_HOUR] ?: 7,
            gzipEnabled = prefs[Keys.GZIP_ENABLED] ?: true,
            initialLookbackDays = prefs[Keys.INITIAL_LOOKBACK_DAYS] ?: 30,
            enabledCategories = prefs[Keys.ENABLED_CATEGORIES]
                ?: HealthCategory.entries.map { it.name }.toSet(),
            lastSyncTimeMs = prefs[Keys.LAST_SYNC_TIME_MS] ?: 0L,
            lastSyncStatus = prefs[Keys.LAST_SYNC_STATUS] ?: "未同步",
            lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE]
                ?: "请先配置服务器地址并授予 Health Connect 权限",
            lastSyncDurationMs = prefs[Keys.LAST_SYNC_DURATION_MS] ?: 0L,
            totalUploadedRecords = prefs[Keys.TOTAL_UPLOADED_RECORDS] ?: 0L,
            recentLogs = logs,
        )
    }

    suspend fun getSettings(): SyncSettings {
        ensureDeviceId()
        return settingsFlow.first()
    }

    suspend fun ensureDeviceId(): String {
        val current = context.syncDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val newId = UUID.randomUUID().toString()
        context.syncDataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_ID].isNullOrBlank()) {
                prefs[Keys.DEVICE_ID] = newId
            }
        }
        return context.syncDataStore.data.first()[Keys.DEVICE_ID] ?: newId
    }

    suspend fun updateServerConfig(serverUrl: String, bearerToken: String) {
        val normalized = serverUrl.trim().trimEnd('/')
        context.syncDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = normalized
            prefs[Keys.BEARER_TOKEN] = bearerToken.trim()
        }
    }

    suspend fun updateSyncPolicy(
        autoSyncEnabled: Boolean,
        syncIntervalMinutes: Long,
        wifiOnly: Boolean,
        requireBatteryNotLow: Boolean,
        requireCharging: Boolean,
        quietHoursEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int,
        gzipEnabled: Boolean,
        initialLookbackDays: Int,
    ) {
        context.syncDataStore.edit { prefs ->
            prefs[Keys.AUTO_SYNC_ENABLED] = autoSyncEnabled
            prefs[Keys.SYNC_INTERVAL_MINUTES] = syncIntervalMinutes.coerceIn(15L, 720L)
            prefs[Keys.WIFI_ONLY] = wifiOnly
            prefs[Keys.REQUIRE_BATTERY_NOT_LOW] = requireBatteryNotLow
            prefs[Keys.REQUIRE_CHARGING] = requireCharging
            prefs[Keys.QUIET_HOURS_ENABLED] = quietHoursEnabled
            prefs[Keys.QUIET_START_HOUR] = quietStartHour.coerceIn(0, 23)
            prefs[Keys.QUIET_END_HOUR] = quietEndHour.coerceIn(0, 23)
            prefs[Keys.GZIP_ENABLED] = gzipEnabled
            prefs[Keys.INITIAL_LOOKBACK_DAYS] = initialLookbackDays.coerceIn(1, 3650)
        }
    }

    suspend fun toggleCategory(category: HealthCategory, enabled: Boolean) {
        context.syncDataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_CATEGORIES]
                ?: HealthCategory.entries.map { it.name }.toSet()).toMutableSet()
            if (enabled) current.add(category.name) else current.remove(category.name)
            prefs[Keys.ENABLED_CATEGORIES] = current
        }
    }

    suspend fun getChangesTokens(): Map<String, String> {
        val raw = context.syncDataStore.data.first()[Keys.CHANGES_TOKENS_JSON]
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun saveChangesTokens(tokens: Map<String, String>) {
        context.syncDataStore.edit { prefs ->
            prefs[Keys.CHANGES_TOKENS_JSON] = json.encodeToString(tokens)
        }
    }

    suspend fun clearChangesTokens() {
        context.syncDataStore.edit { prefs ->
            prefs.remove(Keys.CHANGES_TOKENS_JSON)
        }
    }

    suspend fun recordSyncResult(
        status: String,
        message: String,
        uploadedDelta: Long,
        durationMs: Long,
        logLine: String,
    ) {
        context.syncDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_TIME_MS] = System.currentTimeMillis()
            prefs[Keys.LAST_SYNC_STATUS] = status
            prefs[Keys.LAST_SYNC_MESSAGE] = message
            prefs[Keys.LAST_SYNC_DURATION_MS] = durationMs
            val prevTotal = prefs[Keys.TOTAL_UPLOADED_RECORDS] ?: 0L
            prefs[Keys.TOTAL_UPLOADED_RECORDS] = prevTotal + uploadedDelta

            val prevLogsRaw = prefs[Keys.RECENT_LOGS_JSON]
            val prevLogs = if (prevLogsRaw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<String>>(prevLogsRaw) }.getOrDefault(emptyList())
            }
            val updated = (listOf(logLine) + prevLogs).take(30)
            prefs[Keys.RECENT_LOGS_JSON] = json.encodeToString(updated)
        }
    }
}
