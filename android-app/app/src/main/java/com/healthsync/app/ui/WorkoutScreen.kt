package com.healthsync.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthsync.app.data.ActiveWorkoutDraft
import com.healthsync.app.data.CompletedWorkoutSession
import com.healthsync.app.data.ExerciseKind
import com.healthsync.app.data.ExerciseSessionEntry
import com.healthsync.app.data.ExerciseTemplate
import com.healthsync.app.data.ExerciseUserPref
import com.healthsync.app.data.WorkoutPlanDay
import com.healthsync.app.data.WorkoutPresets
import com.healthsync.app.data.WorkoutSetLog
import com.healthsync.app.data.WorkoutStoreState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun WorkoutScreen(
    storeState: WorkoutStoreState,
    onStartWorkout: (WorkoutPlanDay) -> Unit,
    onUpdateDraft: (ActiveWorkoutDraft) -> Unit,
    onFinishWorkout: (notes: String) -> Unit,
    onDiscardWorkout: () -> Unit,
    onUpdateMachineNote: (templateId: String, note: String) -> Unit,
    onDeleteHistory: (sessionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val activeDraft = storeState.activeDraft

    var selectedDay by rememberSaveable {
        mutableStateOf(
            if (activeDraft?.dayId == WorkoutPlanDay.THURSDAY.id) WorkoutPlanDay.THURSDAY
            else if (activeDraft?.dayId == WorkoutPlanDay.MONDAY.id) WorkoutPlanDay.MONDAY
            else WorkoutPresets.recommendedPlanDay()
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
    LaunchedEffect(restRemainingSeconds > 0) {
        while (restRemainingSeconds > 0) {
            delay(1000L)
            restRemainingSeconds = (restRemainingSeconds - 1).coerceAtLeast(0)
        }
    }

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showAddExerciseDialog by remember { mutableStateOf(false) }
    var editingNoteTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // templateId to currentNote
    var editingWeightTarget by remember { mutableStateOf<Triple<Int, Int, Double>?>(null) } // exIdx, setIdx, currentKg

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(4.dp))

        // Header
        WorkoutHeader(
            activeDraft = activeDraft,
            elapsedSeconds = if (activeDraft != null) {
                ((nowMs - activeDraft.startedAtMs) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            },
        )

        // Rest timer Fluid Cloud banner when active
        if (restRemainingSeconds > 0) {
            RestTimerFluidBanner(
                remainingSeconds = restRemainingSeconds,
                onAdd30s = { restRemainingSeconds += 30 },
                onSkip = { restRemainingSeconds = 0 },
            )
        }

        if (activeDraft == null) {
            // Plan day switcher (ColorOS segmented capsule)
            PlanDaySegmentedSelector(
                selectedDay = selectedDay,
                onSelect = { selectedDay = it },
            )

            // Preview card for chosen day + big start button
            WorkoutDayPreviewSection(
                day = selectedDay,
                userPrefs = storeState.userPrefs,
                onStart = { onStartWorkout(selectedDay) },
                onEditNote = { tplId, note -> editingNoteTarget = tplId to note },
            )
        } else {
            // Active workout progress hero card
            ActiveWorkoutHeroCard(
                draft = activeDraft,
                defaultRestSeconds = defaultRestSeconds,
                onToggleDefaultRest = { defaultRestSeconds = if (defaultRestSeconds == 60) 90 else 60 },
                onFinish = {
                    restRemainingSeconds = 0
                    onFinishWorkout(activeDraft.notes)
                },
                onRequestDiscard = { showDiscardDialog = true },
            )

            // Exercise logging cards
            activeDraft.exercises.forEachIndexed { exIndex, entry ->
                if (entry.kind == ExerciseKind.CARDIO) {
                    ActiveCardioCard(
                        entry = entry,
                        onUpdateEntry = { updated ->
                            val newList = activeDraft.exercises.toMutableList()
                            newList[exIndex] = updated
                            onUpdateDraft(activeDraft.copy(exercises = newList))
                        },
                        onEditNote = { editingNoteTarget = entry.templateId to entry.machineNote },
                    )
                } else {
                    ActiveStrengthExerciseCard(
                        entry = entry,
                        onUpdateEntry = { updated, didCompleteNewSet ->
                            val newList = activeDraft.exercises.toMutableList()
                            newList[exIndex] = updated
                            onUpdateDraft(activeDraft.copy(exercises = newList))
                            if (didCompleteNewSet) {
                                restRemainingSeconds = defaultRestSeconds
                            }
                        },
                        onEditNote = { editingNoteTarget = entry.templateId to entry.machineNote },
                        onEditExactWeight = { setIdx, currentKg ->
                            editingWeightTarget = Triple(exIndex, setIdx, currentKg)
                        },
                    )
                }
            }

            // Add custom exercise mid-workout
            Surface(
                onClick = { showAddExerciseDialog = true },
                shape = CircleShape,
                color = palette.cardBackground,
                border = BorderStroke(0.6.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = palette.brandBlue,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "添加临时动作",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.brandBlue,
                    )
                }
            }
        }

        // Recent workout history
        Text(
            text = "最近训练记录（完成后自动随同步上传）",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = palette.textTertiary,
            modifier = Modifier.padding(start = 10.dp, top = 4.dp),
        )
        WorkoutHistorySection(
            history = storeState.history,
            onDelete = onDeleteHistory,
        )

        Spacer(Modifier.height(24.dp))
    }

    // Dialog: Confirm discard
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃本次训练？") },
            text = { Text("当前尚未保存的组数记录将被清空，已保存的历史记录不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        restRemainingSeconds = 0
                        onDiscardWorkout()
                    }
                ) {
                    Text("放弃", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("继续训练")
                }
            },
        )
    }

    // Dialog: Edit machine / seat note
    editingNoteTarget?.let { (templateId, initialNote) ->
        var noteText by remember(templateId, initialNote) { mutableStateOf(initialNote) }
        AlertDialog(
            onDismissRequest = { editingNoteTarget = null },
            title = { Text("器材档位 / 座椅备注") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("例如：座椅 3 档、靠背 2 档") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateMachineNote(templateId, noteText)
                        editingNoteTarget = null
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteTarget = null }) {
                    Text("取消")
                }
            },
        )
    }

    // Dialog: Edit exact weight
    editingWeightTarget?.let { (exIdx, setIdx, initialKg) ->
        var kgInput by remember(exIdx, setIdx, initialKg) { mutableStateOf(formatWeight(initialKg)) }
        AlertDialog(
            onDismissRequest = { editingWeightTarget = null },
            title = { Text("输入精确配重 (kg)") },
            text = {
                OutlinedTextField(
                    value = kgInput,
                    onValueChange = { s ->
                        kgInput = s.filter { it.isDigit() || it == '.' }.take(6)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    suffix = { Text("kg") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val v = kgInput.toDoubleOrNull()?.coerceIn(0.0, 500.0)
                        if (v != null && activeDraft != null && exIdx in activeDraft.exercises.indices) {
                            val ex = activeDraft.exercises[exIdx]
                            val newSets = ex.sets.mapIndexed { idx, set ->
                                if (idx == setIdx) set.copy(weightKg = v) else set
                            }
                            val newExercises = activeDraft.exercises.toMutableList()
                            newExercises[exIdx] = ex.copy(sets = newSets)
                            onUpdateDraft(activeDraft.copy(exercises = newExercises))
                        }
                        editingWeightTarget = null
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingWeightTarget = null }) {
                    Text("取消")
                }
            },
        )
    }

    // Dialog: Add custom exercise mid-workout
    if (showAddExerciseDialog && activeDraft != null) {
        var nameInput by remember { mutableStateOf("") }
        var equipInput by remember { mutableStateOf("") }
        var weightInput by remember { mutableStateOf("10") }
        var repsInput by remember { mutableStateOf("12") }
        AlertDialog(
            onDismissRequest = { showAddExerciseDialog = false },
            title = { Text("添加临时动作") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("动作名称") },
                        placeholder = { Text("如：平板支撑 / 哑铃侧平举") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = equipInput,
                        onValueChange = { equipInput = it },
                        label = { Text("器材（可选）") },
                        placeholder = { Text("如：哑铃 / 瑜伽垫") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weightInput,
                            onValueChange = { s -> weightInput = s.filter { it.isDigit() || it == '.' }.take(5) },
                            label = { Text("配重 kg") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = repsInput,
                            onValueChange = { s -> repsInput = s.filter { it.isDigit() }.take(3) },
                            label = { Text("次数") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameInput.isNotBlank(),
                    onClick = {
                        val kg = weightInput.toDoubleOrNull() ?: 0.0
                        val reps = (repsInput.toIntOrNull() ?: 12).coerceIn(1, 200)
                        val newEntry = ExerciseSessionEntry(
                            templateId = "custom_${UUID.randomUUID().toString().take(8)}",
                            name = nameInput.trim(),
                            equipment = equipInput.trim().ifBlank { "自由器械" },
                            targetMuscles = "临时加练动作",
                            baselineText = "3 组 × $reps 次",
                            kind = ExerciseKind.WEIGHTED_STRENGTH,
                            weightStepKg = 2.5,
                            sets = (1..3).map { idx ->
                                WorkoutSetLog(setIndex = idx, weightKg = kg, reps = reps, completed = false)
                            },
                        )
                        onUpdateDraft(activeDraft.copy(exercises = activeDraft.exercises + newEntry))
                        showAddExerciseDialog = false
                    },
                ) {
                    Text("添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddExerciseDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun WorkoutHeader(
    activeDraft: ActiveWorkoutDraft?,
    elapsedSeconds: Long,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "健身锻炼",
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
            shape = CircleShape,
            color = palette.fluidCapsuleBg,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (activeDraft != null) palette.statusSuccess else palette.textTertiary)
                )
                Text(
                    text = if (activeDraft != null) "训练中 ${formatDuration(elapsedSeconds)}" else "未开始",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = palette.fluidCapsuleContent,
                )
            }
        }
    }
}

@Composable
private fun RestTimerFluidBanner(
    remainingSeconds: Int,
    onAdd30s: () -> Unit,
    onSkip: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = palette.fluidCapsuleBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = palette.waterCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "组间休息",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.fluidCapsuleContent.copy(alpha = 0.8f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = formatDuration(remainingSeconds.toLong()),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.waterCyan,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onAdd30s,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "+30s",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    onClick = onSkip,
                    shape = CircleShape,
                    color = palette.brandBlue,
                ) {
                    Text(
                        text = "跳过",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanDaySegmentedSelector(
    selectedDay: WorkoutPlanDay,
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
                Surface(
                    onClick = { onSelect(day) },
                    shape = CircleShape,
                    color = if (selected) palette.brandBlue else Color.Transparent,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day.shortTitle,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) Color.White else palette.textSecondary,
                        )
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

    // Hero start card
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(listOf(palette.waterHeroStart, palette.waterHeroEnd))
            )
            .border(0.8.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cardBackground.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FitnessCenter,
                        contentDescription = null,
                        tint = palette.brandBlue,
                        modifier = Modifier.size(20.dp),
                    )
                }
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

    // Preview list of exercises for this training day
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBackground,
        border = BorderStroke(0.6.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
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
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        thickness = 0.6.dp,
                        color = palette.hairlineDivider,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveWorkoutHeroCard(
    draft: ActiveWorkoutDraft,
    defaultRestSeconds: Int,
    onToggleDefaultRest: () -> Unit,
    onFinish: () -> Unit,
    onRequestDiscard: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val completed = draft.completedUnits()
    val total = draft.totalUnits().coerceAtLeast(1)
    val progress by animateFloatAsState(
        targetValue = (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "workout_progress",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(listOf(palette.waterHeroStart, palette.waterHeroEnd))
            )
            .border(0.8.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = draft.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "总容量 ${draft.totalVolumeKg().roundToInt()} kg · 已完成 $completed/$total 组",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                    )
                }

                Surface(
                    onClick = onToggleDefaultRest,
                    shape = CircleShape,
                    color = palette.cardBackground.copy(alpha = 0.9f),
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                ) {
                    Text(
                        text = "组休 ${defaultRestSeconds}s",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.brandBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground.copy(alpha = 0.75f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(palette.waterCyan, palette.brandBlue))),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onFinish,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandBlue,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.weight(1.3f),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("完成并保存训练", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onRequestDiscard,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.cardBackground,
                        contentColor = palette.textSecondary,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.weight(0.7f),
                ) {
                    Text("放弃", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ActiveStrengthExerciseCard(
    entry: ExerciseSessionEntry,
    onUpdateEntry: (ExerciseSessionEntry, didCompleteNewSet: Boolean) -> Unit,
    onEditNote: () -> Unit,
    onEditExactWeight: (setIndex: Int, currentKg: Double) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val doneCount = entry.completedUnitCount()
    val allDone = doneCount == entry.sets.size && entry.sets.isNotEmpty()
    val isWeighted = entry.kind == ExerciseKind.WEIGHTED_STRENGTH

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBackground,
        border = BorderStroke(
            width = if (allDone) 1.dp else 0.6.dp,
            color = if (allDone) palette.statusSuccess.copy(alpha = 0.6f) else palette.cardBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Exercise header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = entry.equipment,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (allDone) palette.statusSuccessSoft else palette.pillNeutralBg,
                ) {
                    Text(
                        text = "$doneCount/${entry.sets.size} 组",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (allDone) palette.statusSuccess else palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Target & seat note row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.targetMuscles,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                    onClick = onEditNote,
                    shape = CircleShape,
                    color = if (entry.machineNote.isNotBlank()) palette.brandBlueSoft else palette.pillNeutralBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = if (entry.machineNote.isNotBlank()) palette.brandBlue else palette.textTertiary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = entry.machineNote.ifBlank { "座椅/档位" },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (entry.machineNote.isNotBlank()) palette.brandBlue else palette.textSecondary,
                        )
                    }
                }
            }

            // Set rows
            entry.sets.forEachIndexed { idx, set ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (set.completed) palette.statusSuccessSoft.copy(alpha = 0.7f)
                            else palette.canvasBackground
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "S${set.setIndex}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (set.completed) palette.statusSuccess else palette.textSecondary,
                        modifier = Modifier.width(26.dp),
                    )

                    if (isWeighted) {
                        CompactStepperPill(
                            label = "${formatWeight(set.weightKg)}kg",
                            onMinus = {
                                val nextKg = (set.weightKg - entry.weightStepKg).coerceAtLeast(0.0)
                                val newSets = entry.sets.toMutableList()
                                newSets[idx] = set.copy(weightKg = nextKg)
                                onUpdateEntry(entry.copy(sets = newSets), false)
                            },
                            onPlus = {
                                val nextKg = (set.weightKg + entry.weightStepKg).coerceAtMost(500.0)
                                val newSets = entry.sets.toMutableList()
                                newSets[idx] = set.copy(weightKg = nextKg)
                                onUpdateEntry(entry.copy(sets = newSets), false)
                            },
                            onTapValue = { onEditExactWeight(idx, set.weightKg) },
                        )
                    } else {
                        Text(
                            text = "自重 · 每侧",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }

                    CompactStepperPill(
                        label = "${set.reps}次",
                        onMinus = {
                            val nextReps = (set.reps - 1).coerceAtLeast(1)
                            val newSets = entry.sets.toMutableList()
                            newSets[idx] = set.copy(reps = nextReps)
                            onUpdateEntry(entry.copy(sets = newSets), false)
                        },
                        onPlus = {
                            val nextReps = (set.reps + 1).coerceAtMost(200)
                            val newSets = entry.sets.toMutableList()
                            newSets[idx] = set.copy(reps = nextReps)
                            onUpdateEntry(entry.copy(sets = newSets), false)
                        },
                    )

                    // Big one-thumb checkmark button
                    Surface(
                        onClick = {
                            val nowDone = !set.completed
                            val newSets = entry.sets.toMutableList()
                            newSets[idx] = set.copy(completed = nowDone)
                            onUpdateEntry(entry.copy(sets = newSets), nowDone)
                        },
                        shape = CircleShape,
                        color = if (set.completed) palette.statusSuccess else palette.cardBackground,
                        border = if (set.completed) null else BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "完成该组",
                                tint = if (set.completed) Color.White else palette.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Add / remove set footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.baselineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entry.sets.size > 1) {
                        Surface(
                            onClick = {
                                onUpdateEntry(entry.copy(sets = entry.sets.dropLast(1)), false)
                            },
                            shape = CircleShape,
                            color = palette.pillNeutralBg,
                        ) {
                            Text(
                                text = "- 减组",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            val last = entry.sets.lastOrNull()
                            val next = WorkoutSetLog(
                                setIndex = entry.sets.size + 1,
                                weightKg = last?.weightKg ?: 0.0,
                                reps = last?.reps ?: 12,
                                completed = false,
                            )
                            onUpdateEntry(entry.copy(sets = entry.sets + next), false)
                        },
                        shape = CircleShape,
                        color = palette.brandBlueSoft,
                    ) {
                        Text(
                            text = "+ 加一组",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.brandBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveCardioCard(
    entry: ExerciseSessionEntry,
    onUpdateEntry: (ExerciseSessionEntry) -> Unit,
    onEditNote: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    var hrInput by remember(entry.templateId, entry.avgHeartRateBpm) {
        mutableStateOf(entry.avgHeartRateBpm?.toString().orEmpty())
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBackground,
        border = BorderStroke(
            width = if (entry.cardioCompleted) 1.dp else 0.6.dp,
            color = if (entry.cardioCompleted) palette.statusSuccess.copy(alpha = 0.6f) else palette.cardBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.brandBlueSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsRun,
                            contentDescription = null,
                            tint = palette.brandBlue,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "目标心率 ${entry.targetHrRange}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                Surface(
                    onClick = onEditNote,
                    shape = CircleShape,
                    color = palette.pillNeutralBg,
                ) {
                    Text(
                        text = entry.machineNote.ifBlank { "备注" },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Equipment selector (椭圆机 vs 风阻单车)
            if (entry.cardioEquipmentOptions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    entry.cardioEquipmentOptions.forEach { eq ->
                        val selected = entry.cardioEquipment == eq
                        Surface(
                            onClick = { onUpdateEntry(entry.copy(cardioEquipment = eq)) },
                            shape = CircleShape,
                            color = if (selected) palette.brandBlue else palette.pillNeutralBg,
                        ) {
                            Text(
                                text = eq,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            // Duration & Resistance steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("时长（目标 12–15 分钟）", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    CompactStepperPill(
                        label = "${entry.durationMinutes} 分钟",
                        onMinus = {
                            onUpdateEntry(entry.copy(durationMinutes = (entry.durationMinutes - 1).coerceAtLeast(1)))
                        },
                        onPlus = {
                            onUpdateEntry(entry.copy(durationMinutes = (entry.durationMinutes + 1).coerceAtMost(180)))
                        },
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("阻力（参考 5–6/${entry.maxResistanceLevel}）", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    CompactStepperPill(
                        label = "${entry.resistanceLevel}/${entry.maxResistanceLevel} 档",
                        onMinus = {
                            onUpdateEntry(entry.copy(resistanceLevel = (entry.resistanceLevel - 1).coerceAtLeast(1)))
                        },
                        onPlus = {
                            onUpdateEntry(
                                entry.copy(
                                    resistanceLevel = (entry.resistanceLevel + 1).coerceAtMost(entry.maxResistanceLevel)
                                )
                            )
                        },
                    )
                }
            }

            // Average heart rate input + Complete toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = hrInput,
                    onValueChange = { s ->
                        val digits = s.filter { it.isDigit() }.take(3)
                        hrInput = digits
                        onUpdateEntry(entry.copy(avgHeartRateBpm = digits.toIntOrNull()))
                    },
                    placeholder = { Text("平均心率 bpm（可选）", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.canvasBackground,
                        unfocusedContainerColor = palette.canvasBackground,
                        focusedBorderColor = palette.brandBlue,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )

                Button(
                    onClick = { onUpdateEntry(entry.copy(cardioCompleted = !entry.cardioCompleted)) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (entry.cardioCompleted) palette.statusSuccess else palette.brandBlue,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (entry.cardioCompleted) "已完成" else "完成有氧")
                }
            }
        }
    }
}

@Composable
private fun CompactStepperPill(
    label: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onTapValue: (() -> Unit)? = null,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        shape = CircleShape,
        color = palette.cardBackground,
        border = BorderStroke(0.6.dp, palette.cardBorder),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
        ) {
            IconButton(onClick = onMinus, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "减少",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.textPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (onTapValue != null) Modifier.clickable(onClick = onTapValue) else Modifier)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
            IconButton(onClick = onPlus, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "增加",
                    tint = palette.brandBlue,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun WorkoutHistorySection(
    history: List<CompletedWorkoutSession>,
    onDelete: (String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    if (history.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.cardBackground,
            border = BorderStroke(0.6.dp, palette.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "暂无已保存的训练记录，点击上方「开始本次训练」即可记录每组配重与档位",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                modifier = Modifier.padding(18.dp),
            )
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        history.take(15).forEach { session ->
            var expanded by remember(session.id) { mutableStateOf(false) }
            val durationMin = ((session.finishedAtMs - session.startedAtMs) / 60_000L).coerceAtLeast(1L)

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.cardBackground,
                border = BorderStroke(0.6.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${dateFmt.format(Date(session.finishedAtMs))} · ${durationMin}分钟 · ${session.totalSetsCompleted}组 · ${session.totalVolumeKg.roundToInt()}kg",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = palette.textSecondary,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = if (session.syncedToServer) palette.statusSuccessSoft else palette.statusWarningSoft,
                            ) {
                                Text(
                                    text = if (session.syncedToServer) "已同步" else "待同步",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (session.syncedToServer) palette.statusSuccess else palette.statusWarning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    if (expanded) {
                        HorizontalDivider(thickness = 0.6.dp, color = palette.hairlineDivider)
                        session.exercises.forEach { ex ->
                            val line = when (ex.kind) {
                                ExerciseKind.CARDIO -> {
                                    val hr = ex.avgHeartRateBpm?.let { " · 均心率 ${it}bpm" }.orEmpty()
                                    val status = if (ex.cardioCompleted) "✓" else "未完成"
                                    "${ex.name} (${ex.cardioEquipment})：${ex.durationMinutes}分 · ${ex.resistanceLevel}/${ex.maxResistanceLevel}档$hr [$status]"
                                }
                                ExerciseKind.BODYWEIGHT_PER_SIDE -> {
                                    val done = ex.sets.filter { it.completed }
                                    "${ex.name}：完成 ${done.size}/${ex.sets.size} 组（每侧 ${done.joinToString("/") { "${it.reps}" }.ifBlank { "-" }} 次）"
                                }
                                ExerciseKind.WEIGHTED_STRENGTH -> {
                                    val done = ex.sets.filter { it.completed }
                                    val note = if (ex.machineNote.isNotBlank()) " [${ex.machineNote}]" else ""
                                    val detail = done.joinToString("，") { "${formatWeight(it.weightKg)}kg×${it.reps}" }
                                    "${ex.name}$note：${detail.ifBlank { "未打卡" }}"
                                }
                            }
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = palette.textSecondary,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { onDelete(session.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("删除记录", color = palette.textSecondary)
                            }
                        }
                    }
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

private fun formatWeight(kg: Double): String {
    return if (kg % 1.0 == 0.0) kg.toInt().toString() else String.format(Locale.US, "%.1f", kg)
}

private fun formatDuration(totalSeconds: Long): String {
    val m = totalSeconds / 60L
    val s = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}
