package com.healthsync.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val Context.hydrationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "health_sync_hydration"
)

@Serializable
data class HydrationEntry(
    val id: String,
    val epochMillis: Long,
    val zoneOffsetId: String,
    val volumeMl: Int,
    val writtenToHealthConnect: Boolean = false,
    val syncedDirectToServer: Boolean = false,
)

data class HydrationState(
    val dailyGoalMl: Int = 2000,
    val entries: List<HydrationEntry> = emptyList(),
    val externalHealthConnectTodayMl: Int = 0,
    val externalDateKey: String = "",
    val reminderEnabled: Boolean = false,
    val reminderIntervalMinutes: Int = 90,
    val reminderStartHour: Int = 9,
    val reminderEndHour: Int = 22,
    val skipReminderWhenGoalMet: Boolean = true,
) {
    fun todayDateKey(zone: ZoneId = ZoneId.systemDefault()): String =
        LocalDate.now(zone).toString()

    fun todayEntries(zone: ZoneId = ZoneId.systemDefault()): List<HydrationEntry> {
        val today = LocalDate.now(zone)
        return entries
            .filter {
                Instant.ofEpochMilli(it.epochMillis).atZone(zone).toLocalDate() == today
            }
            .sortedByDescending { it.epochMillis }
    }

    /**
     * Today's combined total in ml:
     * - Local entries logged in HealthSync today (always included immediately)
     * - Plus external Health Connect records from other apps if cached for today
     */
    fun todayTotalMl(zone: ZoneId = ZoneId.systemDefault()): Int {
        val localSum = todayEntries(zone).sumOf { it.volumeMl }
        val extSum = if (externalDateKey == todayDateKey(zone)) externalHealthConnectTodayMl else 0
        return localSum + extSum
    }

    fun lastTodayEntry(zone: ZoneId = ZoneId.systemDefault()): HydrationEntry? =
        todayEntries(zone).firstOrNull()
}

class HydrationRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val DAILY_GOAL_ML = intPreferencesKey("daily_goal_ml")
        val ENTRIES_JSON = stringPreferencesKey("hydration_entries_json")
        val EXTERNAL_TODAY_ML = intPreferencesKey("external_hc_today_ml")
        val EXTERNAL_DATE_KEY = stringPreferencesKey("external_hc_date_key")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_INTERVAL_MINUTES = intPreferencesKey("reminder_interval_minutes")
        val REMINDER_START_HOUR = intPreferencesKey("reminder_start_hour")
        val REMINDER_END_HOUR = intPreferencesKey("reminder_end_hour")
        val SKIP_WHEN_GOAL_MET = booleanPreferencesKey("skip_reminder_when_goal_met")
    }

    val stateFlow: Flow<HydrationState> = context.hydrationDataStore.data.map { prefs ->
        val raw = prefs[Keys.ENTRIES_JSON]
        val entries = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<HydrationEntry>>(raw) }.getOrDefault(emptyList())
        }
        HydrationState(
            dailyGoalMl = prefs[Keys.DAILY_GOAL_ML] ?: 2000,
            entries = entries,
            externalHealthConnectTodayMl = prefs[Keys.EXTERNAL_TODAY_ML] ?: 0,
            externalDateKey = prefs[Keys.EXTERNAL_DATE_KEY].orEmpty(),
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderIntervalMinutes = prefs[Keys.REMINDER_INTERVAL_MINUTES] ?: 90,
            reminderStartHour = prefs[Keys.REMINDER_START_HOUR] ?: 9,
            reminderEndHour = prefs[Keys.REMINDER_END_HOUR] ?: 22,
            skipReminderWhenGoalMet = prefs[Keys.SKIP_WHEN_GOAL_MET] ?: true,
        )
    }

    suspend fun getState(): HydrationState = stateFlow.first()

    suspend fun setDailyGoalMl(goalMl: Int) {
        val clamped = goalMl.coerceIn(500, 10000)
        context.hydrationDataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL_ML] = clamped
        }
    }

    suspend fun updateReminderSettings(
        enabled: Boolean,
        intervalMinutes: Int,
        startHour: Int,
        endHour: Int,
        skipWhenGoalMet: Boolean,
    ) {
        context.hydrationDataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
            prefs[Keys.REMINDER_INTERVAL_MINUTES] = intervalMinutes.coerceIn(30, 360)
            prefs[Keys.REMINDER_START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.REMINDER_END_HOUR] = endHour.coerceIn(1, 23)
            prefs[Keys.SKIP_WHEN_GOAL_MET] = skipWhenGoalMet
        }
    }

    suspend fun addEntry(entry: HydrationEntry) {
        context.hydrationDataStore.edit { prefs ->
            val current = decodeEntries(prefs[Keys.ENTRIES_JSON])
            val pruned = pruneOldSyncedEntries(current + entry)
            prefs[Keys.ENTRIES_JSON] = json.encodeToString(pruned)
        }
    }

    suspend fun markWrittenToHealthConnect(entryIds: Set<String>) {
        if (entryIds.isEmpty()) return
        context.hydrationDataStore.edit { prefs ->
            val updated = decodeEntries(prefs[Keys.ENTRIES_JSON]).map { e ->
                if (e.id in entryIds) e.copy(writtenToHealthConnect = true) else e
            }
            prefs[Keys.ENTRIES_JSON] = json.encodeToString(pruneOldSyncedEntries(updated))
        }
    }

    suspend fun markSyncedDirectToServer(entryIds: Set<String>) {
        if (entryIds.isEmpty()) return
        context.hydrationDataStore.edit { prefs ->
            val updated = decodeEntries(prefs[Keys.ENTRIES_JSON]).map { e ->
                if (e.id in entryIds) e.copy(syncedDirectToServer = true) else e
            }
            prefs[Keys.ENTRIES_JSON] = json.encodeToString(pruneOldSyncedEntries(updated))
        }
    }

    suspend fun removeEntry(entryId: String): HydrationEntry? {
        var removed: HydrationEntry? = null
        context.hydrationDataStore.edit { prefs ->
            val current = decodeEntries(prefs[Keys.ENTRIES_JSON])
            removed = current.firstOrNull { it.id == entryId }
            val updated = current.filterNot { it.id == entryId }
            prefs[Keys.ENTRIES_JSON] = json.encodeToString(updated)
        }
        return removed
    }

    suspend fun updateExternalHealthConnectTodayMl(dateKey: String, externalMl: Int) {
        context.hydrationDataStore.edit { prefs ->
            prefs[Keys.EXTERNAL_DATE_KEY] = dateKey
            prefs[Keys.EXTERNAL_TODAY_ML] = externalMl.coerceAtLeast(0)
        }
    }

    private fun decodeEntries(raw: String?): List<HydrationEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<HydrationEntry>>(raw) }.getOrDefault(emptyList())
    }

    /**
     * Keep all today's entries + any unsynced entries + recent 7 days of history to keep
     * DataStore small and fast.
     */
    private fun pruneOldSyncedEntries(entries: List<HydrationEntry>): List<HydrationEntry> {
        val cutoffMs = Instant.now().minus(7, ChronoUnit.DAYS).toEpochMilli()
        return entries.filter { entry ->
            entry.epochMillis >= cutoffMs ||
                (!entry.writtenToHealthConnect && !entry.syncedDirectToServer)
        }
    }
}
