package com.healthsync.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.healthsync.app.network.RawRecordDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val Context.workoutDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "health_sync_workouts"
)

enum class WorkoutPlanDay(
    val id: String,
    val shortTitle: String,
    val fullTitle: String,
    val focusSummary: String,
) {
    MONDAY(
        id = "monday_lower_core",
        shortTitle = "周一 · 下肢+核心",
        fullTitle = "周一（下肢 + 核心）",
        focusSummary = "护膝下肢爆发力与羽毛球急停变向核心稳定",
    ),
    THURSDAY(
        id = "thursday_upper_cardio",
        shortTitle = "周四 · 上肢+心肺",
        fullTitle = "周四（上肢 + 心肺）",
        focusSummary = "推拉挥拍发力链、肩背防圆肩与低冲击有氧",
    ),
}

enum class ExerciseKind {
    WEIGHTED_STRENGTH,
    BODYWEIGHT_PER_SIDE,
    CARDIO,
}

@Serializable
data class ExerciseTemplate(
    val id: String,
    val dayId: String,
    val equipment: String,
    val name: String,
    val targetMuscles: String,
    val baselineText: String,
    val kind: ExerciseKind,
    val defaultSets: Int = 3,
    val defaultReps: Int = 12,
    val defaultWeightKg: Double = 0.0,
    val weightStepKg: Double = 2.5,
    val defaultMachineNote: String = "",
    // Cardio defaults
    val defaultDurationMin: Int = 15,
    val defaultResistanceLevel: Int = 5,
    val maxResistanceLevel: Int = 25,
    val targetHrRange: String = "",
    val cardioEquipmentOptions: List<String> = emptyList(),
)

@Serializable
data class ExerciseUserPref(
    val lastWeightKg: Double? = null,
    val lastReps: Int? = null,
    val machineNote: String? = null,
    val cardioEquipment: String? = null,
    val cardioDurationMin: Int? = null,
    val cardioResistanceLevel: Int? = null,
)

@Serializable
data class WorkoutSetLog(
    val setIndex: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 12,
    val completed: Boolean = false,
)

@Serializable
data class ExerciseSessionEntry(
    val templateId: String,
    val name: String,
    val equipment: String,
    val targetMuscles: String,
    val baselineText: String,
    val kind: ExerciseKind,
    val weightStepKg: Double = 2.5,
    val machineNote: String = "",
    val sets: List<WorkoutSetLog> = emptyList(),
    // Cardio fields
    val cardioEquipment: String = "",
    val cardioEquipmentOptions: List<String> = emptyList(),
    val durationMinutes: Int = 15,
    val resistanceLevel: Int = 5,
    val maxResistanceLevel: Int = 25,
    val avgHeartRateBpm: Int? = null,
    val targetHrRange: String = "",
    val cardioCompleted: Boolean = false,
) {
    fun completedUnitCount(): Int = when (kind) {
        ExerciseKind.CARDIO -> if (cardioCompleted) 1 else 0
        else -> sets.count { it.completed }
    }

    fun totalUnitCount(): Int = when (kind) {
        ExerciseKind.CARDIO -> 1
        else -> sets.size
    }

    fun totalVolumeKg(): Double = when (kind) {
        ExerciseKind.WEIGHTED_STRENGTH -> sets.filter { it.completed }.sumOf { it.weightKg * it.reps }
        else -> 0.0
    }
}

@Serializable
data class ActiveWorkoutDraft(
    val id: String,
    val dayId: String,
    val title: String,
    val startedAtMs: Long,
    val exercises: List<ExerciseSessionEntry>,
    val notes: String = "",
) {
    fun completedUnits(): Int = exercises.sumOf { it.completedUnitCount() }
    fun totalUnits(): Int = exercises.sumOf { it.totalUnitCount() }
    fun totalVolumeKg(): Double = exercises.sumOf { it.totalVolumeKg() }
}

@Serializable
data class CompletedWorkoutSession(
    val id: String,
    val dayId: String,
    val title: String,
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val zoneOffsetId: String,
    val exercises: List<ExerciseSessionEntry>,
    val totalSetsCompleted: Int,
    val totalVolumeKg: Double,
    val notes: String = "",
    val syncedToServer: Boolean = false,
)

data class WorkoutStoreState(
    val activeDraft: ActiveWorkoutDraft? = null,
    val history: List<CompletedWorkoutSession> = emptyList(),
    val userPrefs: Map<String, ExerciseUserPref> = emptyMap(),
)

object WorkoutPresets {
    val templates: List<ExerciseTemplate> = listOf(
        // 周一（下肢 + 核心）
        ExerciseTemplate(
            id = "mon_leg_press",
            dayId = WorkoutPlanDay.MONDAY.id,
            equipment = "坐姿腿举机 (Seated Leg Press)",
            name = "坐姿腿举",
            targetMuscles = "股四头肌、臀大肌 · 提升球场蹬地启动爆发力，比深蹲更护膝",
            baselineText = "3 组 × 12 次（参考 25–35 kg）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 25.0,
            weightStepKg = 2.5,
        ),
        ExerciseTemplate(
            id = "mon_leg_curl",
            dayId = WorkoutPlanDay.MONDAY.id,
            equipment = "坐姿腿弯举机 (Seated Leg Curl)",
            name = "坐姿腿弯举",
            targetMuscles = "腘绳肌（大腿后侧）· 保护羽毛球急停变向时的膝关节",
            baselineText = "3 组 × 12 次（参考 10–15 kg）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 12.5,
            weightStepKg = 2.5,
        ),
        ExerciseTemplate(
            id = "mon_hip_abduction",
            dayId = WorkoutPlanDay.MONDAY.id,
            equipment = "坐姿髋外展机 (Hip Abduction)",
            name = "坐姿髋外展",
            targetMuscles = "臀中肌 · 增强左右跨步与急停时的骨盆稳定性",
            baselineText = "3 组 × 15 次（参考 15–25 kg）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 15,
            defaultWeightKg = 20.0,
            weightStepKg = 2.5,
        ),
        ExerciseTemplate(
            id = "mon_dead_bug",
            dayId = WorkoutPlanDay.MONDAY.id,
            equipment = "瑜伽垫",
            name = "死虫式 (Dead Bug)",
            targetMuscles = "深层腹横肌与核心稳定性 · 改善挥拍与移动时的躯干控制",
            baselineText = "3 组 × 每侧 8 次",
            kind = ExerciseKind.BODYWEIGHT_PER_SIDE,
            defaultSets = 3,
            defaultReps = 8,
            defaultWeightKg = 0.0,
        ),

        // 周四（上肢 + 心肺）
        ExerciseTemplate(
            id = "thu_chest_press",
            dayId = WorkoutPlanDay.THURSDAY.id,
            equipment = "坐姿推胸机 (Chest Press)",
            name = "坐姿推胸",
            targetMuscles = "胸大肌、三角肌前束、肱三头肌 · 增强推压与前场扑球力量",
            baselineText = "3 组 × 12 次（当前 18 kg，座椅 3 档）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 18.0,
            weightStepKg = 1.0,
            defaultMachineNote = "座椅 3 档",
        ),
        ExerciseTemplate(
            id = "thu_lat_pulldown",
            dayId = WorkoutPlanDay.THURSDAY.id,
            equipment = "高位下拉机 (Lat Pulldown)",
            name = "高位下拉",
            targetMuscles = "背阔肌 · 强化挥拍、杀球发力链及肩关节稳定性",
            baselineText = "3 组 × 12 次（当前 18 kg）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 18.0,
            weightStepKg = 1.0,
        ),
        ExerciseTemplate(
            id = "thu_seated_row",
            dayId = WorkoutPlanDay.THURSDAY.id,
            equipment = "坐姿划船机 (Seated Row)",
            name = "坐姿划船",
            targetMuscles = "中上背部肌群 · 对抗久坐圆肩，提升回拍与背部耐力",
            baselineText = "3 组 × 12 次（当前 18 kg）",
            kind = ExerciseKind.WEIGHTED_STRENGTH,
            defaultSets = 3,
            defaultReps = 12,
            defaultWeightKg = 18.0,
            weightStepKg = 1.0,
        ),
        ExerciseTemplate(
            id = "thu_low_impact_cardio",
            dayId = WorkoutPlanDay.THURSDAY.id,
            equipment = "椭圆机 / 风阻单车",
            name = "稳态低冲击有氧",
            targetMuscles = "基础心肺耐力 · 护膝、防肠胃剧烈晃动",
            baselineText = "12–15 分钟（5–6/25 档，目标心率 135–145 bpm）",
            kind = ExerciseKind.CARDIO,
            defaultDurationMin = 15,
            defaultResistanceLevel = 5,
            maxResistanceLevel = 25,
            targetHrRange = "135–145 bpm",
            cardioEquipmentOptions = listOf("椭圆机 (Elliptical)", "风阻单车"),
        ),
    )

    fun recommendedPlanDay(): WorkoutPlanDay {
        return when (LocalDate.now().dayOfWeek) {
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY -> WorkoutPlanDay.THURSDAY
            else -> WorkoutPlanDay.MONDAY
        }
    }

    fun buildDraftForDay(
        day: WorkoutPlanDay,
        prefs: Map<String, ExerciseUserPref>,
    ): ActiveWorkoutDraft {
        val entries = templates
            .filter { it.dayId == day.id }
            .map { tpl ->
                val pref = prefs[tpl.id]
                when (tpl.kind) {
                    ExerciseKind.CARDIO -> ExerciseSessionEntry(
                        templateId = tpl.id,
                        name = tpl.name,
                        equipment = tpl.equipment,
                        targetMuscles = tpl.targetMuscles,
                        baselineText = tpl.baselineText,
                        kind = tpl.kind,
                        machineNote = pref?.machineNote ?: tpl.defaultMachineNote,
                        cardioEquipment = pref?.cardioEquipment
                            ?: tpl.cardioEquipmentOptions.firstOrNull().orEmpty(),
                        cardioEquipmentOptions = tpl.cardioEquipmentOptions,
                        durationMinutes = pref?.cardioDurationMin ?: tpl.defaultDurationMin,
                        resistanceLevel = pref?.cardioResistanceLevel ?: tpl.defaultResistanceLevel,
                        maxResistanceLevel = tpl.maxResistanceLevel,
                        targetHrRange = tpl.targetHrRange,
                        cardioCompleted = false,
                    )
                    else -> {
                        val weight = pref?.lastWeightKg ?: tpl.defaultWeightKg
                        val reps = pref?.lastReps ?: tpl.defaultReps
                        ExerciseSessionEntry(
                            templateId = tpl.id,
                            name = tpl.name,
                            equipment = tpl.equipment,
                            targetMuscles = tpl.targetMuscles,
                            baselineText = tpl.baselineText,
                            kind = tpl.kind,
                            weightStepKg = tpl.weightStepKg,
                            machineNote = pref?.machineNote ?: tpl.defaultMachineNote,
                            sets = (1..tpl.defaultSets).map { idx ->
                                WorkoutSetLog(
                                    setIndex = idx,
                                    weightKg = weight,
                                    reps = reps,
                                    completed = false,
                                )
                            },
                        )
                    }
                }
            }

        return ActiveWorkoutDraft(
            id = "workout-${UUID.randomUUID()}",
            dayId = day.id,
            title = day.fullTitle,
            startedAtMs = System.currentTimeMillis(),
            exercises = entries,
        )
    }
}

class WorkoutRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val ACTIVE_DRAFT_JSON = stringPreferencesKey("active_workout_draft_json")
        val HISTORY_JSON = stringPreferencesKey("workout_history_json")
        val USER_PREFS_JSON = stringPreferencesKey("workout_user_prefs_json")
    }

    val stateFlow: Flow<WorkoutStoreState> = context.workoutDataStore.data.map { prefs ->
        val draft = prefs[Keys.ACTIVE_DRAFT_JSON]?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString<ActiveWorkoutDraft>(it) }.getOrNull()
        }
        val history = prefs[Keys.HISTORY_JSON]?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString<List<CompletedWorkoutSession>>(it) }.getOrDefault(emptyList())
        } ?: emptyList()
        val userPrefs = prefs[Keys.USER_PREFS_JSON]?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString<Map<String, ExerciseUserPref>>(it) }.getOrDefault(emptyMap())
        } ?: emptyMap()

        WorkoutStoreState(
            activeDraft = draft,
            history = history,
            userPrefs = userPrefs,
        )
    }

    suspend fun getState(): WorkoutStoreState = stateFlow.first()

    suspend fun startWorkout(day: WorkoutPlanDay): ActiveWorkoutDraft {
        val state = getState()
        val draft = WorkoutPresets.buildDraftForDay(day, state.userPrefs)
        saveActiveDraft(draft)
        return draft
    }

    suspend fun saveActiveDraft(draft: ActiveWorkoutDraft?) {
        context.workoutDataStore.edit { prefs ->
            if (draft == null) {
                prefs.remove(Keys.ACTIVE_DRAFT_JSON)
            } else {
                prefs[Keys.ACTIVE_DRAFT_JSON] = json.encodeToString(draft)
            }
        }
    }

    suspend fun updateExerciseMachineNote(templateId: String, note: String) {
        context.workoutDataStore.edit { prefs ->
            val currentPrefs = decodePrefs(prefs[Keys.USER_PREFS_JSON]).toMutableMap()
            val prev = currentPrefs[templateId] ?: ExerciseUserPref()
            currentPrefs[templateId] = prev.copy(machineNote = note.trim())
            prefs[Keys.USER_PREFS_JSON] = json.encodeToString(currentPrefs)

            val draftRaw = prefs[Keys.ACTIVE_DRAFT_JSON]
            if (!draftRaw.isNullOrBlank()) {
                val draft = runCatching { json.decodeFromString<ActiveWorkoutDraft>(draftRaw) }.getOrNull()
                if (draft != null) {
                    val updated = draft.copy(
                        exercises = draft.exercises.map { ex ->
                            if (ex.templateId == templateId) ex.copy(machineNote = note.trim()) else ex
                        }
                    )
                    prefs[Keys.ACTIVE_DRAFT_JSON] = json.encodeToString(updated)
                }
            }
        }
    }

    suspend fun finishActiveWorkout(notes: String = ""): CompletedWorkoutSession? {
        val state = getState()
        val draft = state.activeDraft ?: return null
        val finishedAt = Instant.now()
        val zoneOffset = ZoneId.systemDefault().rules.getOffset(finishedAt)

        val session = CompletedWorkoutSession(
            id = draft.id,
            dayId = draft.dayId,
            title = draft.title,
            startedAtMs = draft.startedAtMs,
            finishedAtMs = finishedAt.toEpochMilli(),
            zoneOffsetId = zoneOffset.id,
            exercises = draft.exercises,
            totalSetsCompleted = draft.completedUnits(),
            totalVolumeKg = draft.totalVolumeKg(),
            notes = notes.ifBlank { draft.notes },
            syncedToServer = false,
        )

        context.workoutDataStore.edit { prefs ->
            // Save updated user baselines from completed sets
            val updatedPrefs = decodePrefs(prefs[Keys.USER_PREFS_JSON]).toMutableMap()
            for (ex in draft.exercises) {
                val prev = updatedPrefs[ex.templateId] ?: ExerciseUserPref()
                when (ex.kind) {
                    ExerciseKind.CARDIO -> {
                        if (ex.cardioCompleted) {
                            updatedPrefs[ex.templateId] = prev.copy(
                                machineNote = ex.machineNote.ifBlank { prev.machineNote },
                                cardioEquipment = ex.cardioEquipment,
                                cardioDurationMin = ex.durationMinutes,
                                cardioResistanceLevel = ex.resistanceLevel,
                            )
                        }
                    }
                    else -> {
                        val lastCompleted = ex.sets.lastOrNull { it.completed }
                        if (lastCompleted != null) {
                            updatedPrefs[ex.templateId] = prev.copy(
                                lastWeightKg = lastCompleted.weightKg,
                                lastReps = lastCompleted.reps,
                                machineNote = ex.machineNote.ifBlank { prev.machineNote },
                            )
                        }
                    }
                }
            }
            prefs[Keys.USER_PREFS_JSON] = json.encodeToString(updatedPrefs)

            val history = decodeHistory(prefs[Keys.HISTORY_JSON])
            val newHistory = (listOf(session) + history).take(120)
            prefs[Keys.HISTORY_JSON] = json.encodeToString(newHistory)
            prefs.remove(Keys.ACTIVE_DRAFT_JSON)
        }

        return session
    }

    suspend fun deleteHistorySession(sessionId: String) {
        context.workoutDataStore.edit { prefs ->
            val updated = decodeHistory(prefs[Keys.HISTORY_JSON]).filterNot { it.id == sessionId }
            prefs[Keys.HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun getUnsyncedSessionsAsDtos(packageName: String): List<Pair<String, RawRecordDto>> {
        val unsynced = getState().history.filter { !it.syncedToServer }
        return unsynced.map { s ->
            val startIso = Instant.ofEpochMilli(s.startedAtMs).toString()
            val endIso = Instant.ofEpochMilli(s.finishedAtMs).toString()
            val payload = buildJsonObject {
                put("day_id", s.dayId)
                put("title", s.title)
                put("duration_seconds", ((s.finishedAtMs - s.startedAtMs) / 1000L).coerceAtLeast(0L))
                put("total_sets_completed", s.totalSetsCompleted)
                put("total_volume_kg", s.totalVolumeKg)
                if (s.notes.isNotBlank()) put("notes", s.notes)
                put("exercises", buildJsonArray {
                    s.exercises.forEach { ex ->
                        add(buildJsonObject {
                            put("template_id", ex.templateId)
                            put("name", ex.name)
                            put("equipment", ex.equipment)
                            put("kind", ex.kind.name.lowercase())
                            if (ex.machineNote.isNotBlank()) put("machine_note", ex.machineNote)
                            if (ex.kind == ExerciseKind.CARDIO) {
                                put("cardio_equipment", ex.cardioEquipment)
                                put("duration_minutes", ex.durationMinutes)
                                put("resistance_level", ex.resistanceLevel)
                                put("max_resistance_level", ex.maxResistanceLevel)
                                ex.avgHeartRateBpm?.let { put("avg_heart_rate_bpm", it) }
                                put("completed", ex.cardioCompleted)
                            } else {
                                put("sets", buildJsonArray {
                                    ex.sets.forEach { set ->
                                        add(buildJsonObject {
                                            put("set_index", set.setIndex)
                                            put("weight_kg", set.weightKg)
                                            put("reps", set.reps)
                                            put("completed", set.completed)
                                        })
                                    }
                                })
                            }
                        })
                    }
                })
            }

            s.id to RawRecordDto(
                recordType = "workout_log",
                uid = s.id,
                dataOrigin = packageName,
                lastModifiedTime = endIso,
                startTime = startIso,
                endTime = endIso,
                startZoneOffset = s.zoneOffsetId,
                endZoneOffset = s.zoneOffsetId,
                payload = payload,
                metadata = buildJsonObject {
                    put("recording_method", 3) // manual entry
                    put("client_record_id", s.id)
                },
            )
        }
    }

    suspend fun markSessionsSynced(sessionIds: Set<String>) {
        if (sessionIds.isEmpty()) return
        context.workoutDataStore.edit { prefs ->
            val updated = decodeHistory(prefs[Keys.HISTORY_JSON]).map { s ->
                if (s.id in sessionIds) s.copy(syncedToServer = true) else s
            }
            prefs[Keys.HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    private fun decodeHistory(raw: String?): List<CompletedWorkoutSession> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CompletedWorkoutSession>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodePrefs(raw: String?): Map<String, ExerciseUserPref> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, ExerciseUserPref>>(raw) }
            .getOrDefault(emptyMap())
    }
}
