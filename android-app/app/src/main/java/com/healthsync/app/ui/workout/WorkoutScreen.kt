package com.healthsync.app.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.ExerciseKind
import com.healthsync.app.data.ExerciseTemplate
import com.healthsync.app.data.ExerciseUserPref
import com.healthsync.app.data.WorkoutPlanDay
import com.healthsync.app.data.WorkoutPresets
import com.healthsync.app.data.WorkoutStoreState
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.WorkoutActions
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsHeroCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.formatWeight
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(
    storeState: WorkoutStoreState,
    idleScrollState: ScrollState,
    workoutActions: WorkoutActions,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val activeDraft = storeState.activeDraft

    var selectedDay by rememberSaveable {
        mutableStateOf(
            when (activeDraft?.dayId) {
                WorkoutPlanDay.THURSDAY.id -> WorkoutPlanDay.THURSDAY
                WorkoutPlanDay.MONDAY.id -> WorkoutPlanDay.MONDAY
                else -> WorkoutPresets.recommendedPlanDay()
            }
        )
    }

    // Foreground-only elapsed timer (zero battery when backgrounded)
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeDraft?.id) {
        if (activeDraft != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    // Foreground-only rest countdown timer
    var defaultRestSeconds by rememberSaveable { mutableIntStateOf(60) }
    var restRemainingSeconds by rememberSaveable { mutableIntStateOf(0) }
    var restTotalSeconds by rememberSaveable { mutableIntStateOf(60) }
    LaunchedEffect(restRemainingSeconds > 0) {
        while (restRemainingSeconds > 0) {
            delay(1000L)
            restRemainingSeconds = (restRemainingSeconds - 1).coerceAtLeast(0)
        }
    }

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showFinishSheet by remember { mutableStateOf(false) }
    var showAddExerciseSheet by remember { mutableStateOf(false) }
    var editingNoteTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingWeightTarget by remember { mutableStateOf<Triple<Int, Int, Double>?>(null) }

    val elapsedSeconds = if (activeDraft != null) {
        ((nowMs - activeDraft.startedAtMs) / 1000L).coerceAtLeast(0L)
    } else {
        0L
    }

    if (activeDraft == null) {
        val recommendedDay = remember { WorkoutPresets.recommendedPlanDay() }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(palette.canvasBackground)
                .statusBarsPadding()
                .verticalScroll(idleScrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            // Header + History Subpage Entry Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "锻炼",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "器械配重 · 座椅档位 · 有氧心肺",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }

                Surface(
                    onClick = onOpenHistory,
                    shape = CircleShape,
                    color = palette.cardBackground,
                    border = BorderStroke(0.6.dp, palette.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = palette.brandBlue,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (storeState.history.isEmpty()) "历史" else "历史 · ${storeState.history.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = palette.textPrimary,
                        )
                    }
                }
            }

            PlanDaySegmentedSelector(
                selectedDay = selectedDay,
                recommendedDay = recommendedDay,
                onSelect = { selectedDay = it },
            )

            WorkoutDayPreviewSection(
                day = selectedDay,
                userPrefs = storeState.userPrefs,
                onStart = { workoutActions.onStartWorkout(selectedDay) },
                onEditNote = { tplId, note -> editingNoteTarget = tplId to note },
            )

            Spacer(Modifier.height(20.dp))
        }
    } else {
        ActiveWorkoutContent(
            draft = activeDraft,
            elapsedSeconds = elapsedSeconds,
            defaultRestSeconds = defaultRestSeconds,
            restRemainingSeconds = restRemainingSeconds,
            restTotalSeconds = restTotalSeconds,
            onCycleDefaultRest = {
                defaultRestSeconds = when (defaultRestSeconds) {
                    60 -> 90
                    90 -> 120
                    else -> 60
                }
            },
            onAdjustRest = { delta ->
                val next = (restRemainingSeconds + delta).coerceAtLeast(0)
                restRemainingSeconds = next
                if (next > restTotalSeconds) restTotalSeconds = next
            },
            onSkipRest = { restRemainingSeconds = 0 },
            onUpdateDraft = workoutActions.onUpdateDraft,
            onStartRestTimer = {
                restTotalSeconds = defaultRestSeconds
                restRemainingSeconds = defaultRestSeconds
            },
            onEditNote = { tplId, note -> editingNoteTarget = tplId to note },
            onEditExactWeight = { exIdx, setIdx, kg ->
                editingWeightTarget = Triple(exIdx, setIdx, kg)
            },
            onRequestAddExercise = { showAddExerciseSheet = true },
            onRequestFinish = { showFinishSheet = true },
            onRequestDiscard = { showDiscardDialog = true },
            modifier = modifier,
        )
    }

    // Bottom sheets & dialogs
    if (showFinishSheet && activeDraft != null) {
        FinishWorkoutBottomSheet(
            draft = activeDraft,
            elapsedSeconds = elapsedSeconds,
            onDismiss = { showFinishSheet = false },
            onConfirmFinish = { notes ->
                showFinishSheet = false
                restRemainingSeconds = 0
                workoutActions.onFinishWorkout(notes)
            },
        )
    }

    if (showDiscardDialog) {
        DiscardWorkoutDialog(
            onDismiss = { showDiscardDialog = false },
            onConfirmDiscard = {
                restRemainingSeconds = 0
                workoutActions.onDiscardWorkout()
            },
        )
    }

    editingNoteTarget?.let { (templateId, initialNote) ->
        MachineNoteDialog(
            initialNote = initialNote,
            onDismiss = { editingNoteTarget = null },
            onSave = { note -> workoutActions.onUpdateMachineNote(templateId, note) },
        )
    }

    editingWeightTarget?.let { (exIdx, setIdx, initialKg) ->
        ExactWeightBottomSheet(
            initialKg = initialKg,
            onDismiss = { editingWeightTarget = null },
            onConfirm = { kg ->
                if (activeDraft != null && exIdx in activeDraft.exercises.indices) {
                    val ex = activeDraft.exercises[exIdx]
                    val newSets = ex.sets.mapIndexed { idx, set ->
                        if (idx == setIdx) set.copy(weightKg = kg) else set
                    }
                    val newExercises = activeDraft.exercises.toMutableList()
                    newExercises[exIdx] = ex.copy(sets = newSets)
                    workoutActions.onUpdateDraft(activeDraft.copy(exercises = newExercises))
                }
            },
        )
    }

    if (showAddExerciseSheet && activeDraft != null) {
        AddExerciseBottomSheet(
            onDismiss = { showAddExerciseSheet = false },
            onAdd = { newEntry ->
                workoutActions.onUpdateDraft(activeDraft.copy(exercises = activeDraft.exercises + newEntry))
            },
        )
    }
}

@Composable
private fun PlanDaySegmentedSelector(
    selectedDay: WorkoutPlanDay,
    recommendedDay: WorkoutPlanDay,
    onSelect: (WorkoutPlanDay) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        shape = CircleShape,
        color = palette.cardBackground,
        border = BorderStroke(0.6.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WorkoutPlanDay.entries.forEach { day ->
                val selected = day == selectedDay
                val isRec = day == recommendedDay
                Surface(
                    onClick = { onSelect(day) },
                    shape = CircleShape,
                    color = if (selected) palette.brandBlue else Color.Transparent,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = day.shortTitle,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) Color.White else palette.textSecondary,
                        )
                        if (isRec) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "推荐",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White.copy(alpha = 0.85f) else palette.brandBlue,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutDayPreviewSection(
    day: WorkoutPlanDay,
    userPrefs: Map<String, ExerciseUserPref>,
    onStart: () -> Unit,
    onEditNote: (templateId: String, currentNote: String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val dayTemplates = remember(day) { WorkoutPresets.templates.filter { it.dayId == day.id } }

    ColorOsHeroCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorOsIconBadge(
                    icon = Icons.Rounded.FitnessCenter,
                    tint = palette.brandBlue,
                    bg = palette.cardBackground.copy(alpha = 0.9f),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = day.fullTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = day.focusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            Button(
                onClick = onStart,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.brandBlue,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("开始本次训练（共 ${dayTemplates.size} 个动作）", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            dayTemplates.forEachIndexed { idx, tpl ->
                val pref = userPrefs[tpl.id]
                val note = pref?.machineNote?.takeIf { it.isNotBlank() } ?: tpl.defaultMachineNote
                val currentSummary = buildPreviewCurrentSummary(tpl, pref)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${idx + 1}. ${tpl.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Surface(
                            onClick = { onEditNote(tpl.id, note) },
                            shape = CircleShape,
                            color = if (note.isNotBlank()) palette.brandBlueSoft else palette.pillNeutralBg,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = if (note.isNotBlank()) palette.brandBlue else palette.textTertiary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = note.ifBlank { "记档位" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (note.isNotBlank()) palette.brandBlue else palette.textSecondary,
                                )
                            }
                        }
                    }

                    Text(
                        text = "器材：${tpl.equipment}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = tpl.targetMuscles,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                    )
                    Text(
                        text = "计划：${tpl.baselineText} · 预填 $currentSummary",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.brandBlue,
                    )
                }

                if (idx < dayTemplates.lastIndex) {
                    ColorOsInsetDivider()
                }
            }
        }
    }
}

private fun buildPreviewCurrentSummary(tpl: ExerciseTemplate, pref: ExerciseUserPref?): String {
    return when (tpl.kind) {
        ExerciseKind.CARDIO -> {
            val eq = pref?.cardioEquipment ?: tpl.cardioEquipmentOptions.firstOrNull().orEmpty()
            val min = pref?.cardioDurationMin ?: tpl.defaultDurationMin
            val lv = pref?.cardioResistanceLevel ?: tpl.defaultResistanceLevel
            "$eq ${min}分/${lv}档"
        }
        ExerciseKind.BODYWEIGHT_PER_SIDE -> {
            val reps = pref?.lastReps ?: tpl.defaultReps
            "每侧 ${reps} 次"
        }
        ExerciseKind.WEIGHTED_STRENGTH -> {
            val kg = pref?.lastWeightKg ?: tpl.defaultWeightKg
            val reps = pref?.lastReps ?: tpl.defaultReps
            "${formatWeight(kg)}kg × ${reps}次"
        }
    }
}
