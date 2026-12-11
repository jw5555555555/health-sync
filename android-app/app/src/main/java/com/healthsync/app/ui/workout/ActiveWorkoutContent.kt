package com.healthsync.app.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.ActiveWorkoutDraft
import com.healthsync.app.data.ExerciseKind
import com.healthsync.app.data.ExerciseSessionEntry
import com.healthsync.app.data.WorkoutSetLog
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsFluidPill
import com.healthsync.app.ui.components.ColorOsHeroCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsStepperPill
import com.healthsync.app.ui.formatDuration
import com.healthsync.app.ui.formatWeight
import kotlin.math.roundToInt

@Composable
fun ActiveWorkoutContent(
    draft: ActiveWorkoutDraft,
    elapsedSeconds: Long,
    defaultRestSeconds: Int,
    restRemainingSeconds: Int,
    restTotalSeconds: Int,
    onCycleDefaultRest: () -> Unit,
    onAdjustRest: (deltaSeconds: Int) -> Unit,
    onSkipRest: () -> Unit,
    onUpdateDraft: (ActiveWorkoutDraft) -> Unit,
    onStartRestTimer: () -> Unit,
    onEditNote: (templateId: String, currentNote: String) -> Unit,
    onEditExactWeight: (exIdx: Int, setIdx: Int, currentKg: Double) -> Unit,
    onRequestAddExercise: () -> Unit,
    onRequestFinish: () -> Unit,
    onRequestDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (restRemainingSeconds > 0) 96.dp else 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "训练中",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = draft.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    ColorOsFluidPill(
                        text = formatDuration(elapsedSeconds),
                        dotColor = palette.statusSuccess,
                    )
                }
            }

            // Active progress summary hero card
            item(key = "hero") {
                ActiveWorkoutHeroCard(
                    draft = draft,
                    defaultRestSeconds = defaultRestSeconds,
                    onCycleDefaultRest = onCycleDefaultRest,
                    onRequestFinish = onRequestFinish,
                )
            }

            // Exercise cards
            itemsIndexed(
                items = draft.exercises,
                key = { idx, ex -> "${ex.templateId}_$idx" },
            ) { exIndex, entry ->
                if (entry.kind == ExerciseKind.CARDIO) {
                    ActiveCardioCard(
                        entry = entry,
                        onUpdateEntry = { updated ->
                            val newList = draft.exercises.toMutableList()
                            newList[exIndex] = updated
                            onUpdateDraft(draft.copy(exercises = newList))
                        },
                        onEditNote = { onEditNote(entry.templateId, entry.machineNote) },
                    )
                } else {
                    ActiveStrengthExerciseCard(
                        entry = entry,
                        onUpdateEntry = { updated, didCompleteNewSet ->
                            val newList = draft.exercises.toMutableList()
                            newList[exIndex] = updated
                            onUpdateDraft(draft.copy(exercises = newList))
                            if (didCompleteNewSet) {
                                onStartRestTimer()
                            }
                        },
                        onEditNote = { onEditNote(entry.templateId, entry.machineNote) },
                        onEditExactWeight = { setIdx, currentKg ->
                            onEditExactWeight(exIndex, setIdx, currentKg)
                        },
                    )
                }
            }

            // Bottom action cluster (natural end-of-workout position)
            item(key = "bottom_actions") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        onClick = onRequestAddExercise,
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

                    ColorOsPrimaryPillButton(
                        text = "完成并保存训练",
                        icon = Icons.Rounded.Check,
                        onClick = onRequestFinish,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    TextButton(onClick = onRequestDiscard) {
                        Text(
                            text = "放弃本次训练",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.statusDanger,
                        )
                    }
                }
            }
        }

        // Sticky floating Fluid Cloud Rest Timer at thumb-reach bottom
        AnimatedVisibility(
            visible = restRemainingSeconds > 0,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(200)),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            FloatingRestTimerPill(
                remainingSeconds = restRemainingSeconds,
                totalSeconds = restTotalSeconds.coerceAtLeast(restRemainingSeconds).coerceAtLeast(1),
                onMinus15s = { onAdjustRest(-15) },
                onAdd30s = { onAdjustRest(30) },
                onSkip = onSkipRest,
            )
        }
    }
}

@Composable
private fun ActiveWorkoutHeroCard(
    draft: ActiveWorkoutDraft,
    defaultRestSeconds: Int,
    onCycleDefaultRest: () -> Unit,
    onRequestFinish: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val completed = draft.completedUnits()
    val total = draft.totalUnits().coerceAtLeast(1)
    val progress by animateFloatAsState(
        targetValue = (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "workout_progress",
    )

    ColorOsHeroCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "已完成 $completed / $total 组",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "总容量 ${draft.totalVolumeKg().roundToInt()} kg",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onCycleDefaultRest,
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

                    Surface(
                        onClick = onRequestFinish,
                        shape = CircleShape,
                        color = palette.brandBlue,
                    ) {
                        Text(
                            text = "结束",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground.copy(alpha = 0.78f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (completed >= total) {
                                    listOf(palette.statusSuccess, palette.waterCyan)
                                } else {
                                    listOf(palette.waterCyan, palette.brandBlue)
                                }
                            )
                        ),
                )
            }
        }
    }
}

@Composable
private fun FloatingRestTimerPill(
    remainingSeconds: Int,
    totalSeconds: Int,
    onMinus15s: () -> Unit,
    onAdd30s: () -> Unit,
    onSkip: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val progress by animateFloatAsState(
        targetValue = (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(250),
        label = "rest_progress",
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.fluidCapsuleBg,
        border = BorderStroke(0.8.dp, palette.fluidCapsuleBorder),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatDuration(remainingSeconds.toLong()),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.waterCyan,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = onMinus15s,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "-15s",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        onClick = onAdd30s,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "+30s",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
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

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(palette.waterCyan),
                )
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
    val haptic = LocalHapticFeedback.current
    val doneCount = entry.completedUnitCount()
    val allDone = doneCount == entry.sets.size && entry.sets.isNotEmpty()
    val isWeighted = entry.kind == ExerciseKind.WEIGHTED_STRENGTH

    var collapsed by rememberSaveable(entry.templateId) { mutableStateOf(false) }
    var lastEditedWeightSetIdx by remember(entry.templateId) { mutableStateOf<Int?>(null) }

    // Auto-collapse once all sets are completed (user can tap header anytime to re-expand)
    LaunchedEffect(allDone) {
        if (allDone) {
            collapsed = true
            lastEditedWeightSetIdx = null
        }
    }

    // Check if we should offer one-tap "sync weight to remaining sets"
    val syncWeightCandidate: Pair<Double, Int>? = remember(entry.sets, lastEditedWeightSetIdx, isWeighted) {
        if (!isWeighted) return@remember null
        val srcIdx = lastEditedWeightSetIdx ?: return@remember null
        if (srcIdx !in entry.sets.indices) return@remember null
        val targetKg = entry.sets[srcIdx].weightKg
        val diffRemaining = entry.sets.drop(srcIdx + 1).count { !it.completed && it.weightKg != targetKg }
        if (diffRemaining > 0) targetKg to diffRemaining else null
    }

    ColorOsCard(
        borderColor = if (allDone) palette.statusSuccess.copy(alpha = 0.55f) else palette.cardBorder,
        borderWidth = if (allDone) 1.dp else 0.6.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Exercise header (clickable to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { collapsed = !collapsed },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    if (collapsed && allDone) {
                        val summary = if (isWeighted) {
                            entry.sets.joinToString(" · ") { "${formatWeight(it.weightKg)}kg×${it.reps}" }
                        } else {
                            "每侧 " + entry.sets.joinToString("/") { "${it.reps}" } + " 次"
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.statusSuccess,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = entry.equipment,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                    Icon(
                        imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = if (collapsed) "展开" else "收起",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (!collapsed) {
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
                            ColorOsStepperPill(
                                label = "${formatWeight(set.weightKg)}kg",
                                onMinus = {
                                    val nextKg = (set.weightKg - entry.weightStepKg).coerceAtLeast(0.0)
                                    val newSets = entry.sets.toMutableList()
                                    newSets[idx] = set.copy(weightKg = nextKg)
                                    lastEditedWeightSetIdx = idx
                                    onUpdateEntry(entry.copy(sets = newSets), false)
                                },
                                onPlus = {
                                    val nextKg = (set.weightKg + entry.weightStepKg).coerceAtMost(500.0)
                                    val newSets = entry.sets.toMutableList()
                                    newSets[idx] = set.copy(weightKg = nextKg)
                                    lastEditedWeightSetIdx = idx
                                    onUpdateEntry(entry.copy(sets = newSets), false)
                                },
                                onTapValue = {
                                    lastEditedWeightSetIdx = idx
                                    onEditExactWeight(idx, set.weightKg)
                                },
                            )
                        } else {
                            Text(
                                text = "自重 · 每侧",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }

                        ColorOsStepperPill(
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

                        // One-thumb checkmark button with haptic feedback
                        Surface(
                            onClick = {
                                val nowDone = !set.completed
                                haptic.performHapticFeedback(
                                    if (nowDone) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                                )
                                val newSets = entry.sets.toMutableList()
                                newSets[idx] = set.copy(completed = nowDone)
                                onUpdateEntry(entry.copy(sets = newSets), nowDone)
                            },
                            shape = CircleShape,
                            color = if (set.completed) palette.statusSuccess else palette.cardBackground,
                            border = if (set.completed) null else BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(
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

                // One-tap sync weight to remaining uncompleted sets
                if (syncWeightCandidate != null) {
                    val (targetKg, count) = syncWeightCandidate
                    val srcIdx = lastEditedWeightSetIdx ?: 0
                    Surface(
                        onClick = {
                            val newSets = entry.sets.mapIndexed { i, s ->
                                if (i > srcIdx && !s.completed) s.copy(weightKg = targetKg) else s
                            }
                            lastEditedWeightSetIdx = null
                            onUpdateEntry(entry.copy(sets = newSets), false)
                        },
                        shape = CircleShape,
                        color = palette.brandBlueSoft,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "将 ${formatWeight(targetKg)} kg 同步至后续 $count 组",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = palette.brandBlue,
                            )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveCardioCard(
    entry: ExerciseSessionEntry,
    onUpdateEntry: (ExerciseSessionEntry) -> Unit,
    onEditNote: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val haptic = LocalHapticFeedback.current
    var hrInput by remember(entry.templateId, entry.avgHeartRateBpm) {
        mutableStateOf(entry.avgHeartRateBpm?.toString().orEmpty())
    }
    var collapsed by rememberSaveable(entry.templateId) { mutableStateOf(false) }

    LaunchedEffect(entry.cardioCompleted) {
        if (entry.cardioCompleted) collapsed = true
    }

    ColorOsCard(
        borderColor = if (entry.cardioCompleted) palette.statusSuccess.copy(alpha = 0.55f) else palette.cardBorder,
        borderWidth = if (entry.cardioCompleted) 1.dp else 0.6.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { collapsed = !collapsed },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    ColorOsIconBadge(
                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                        tint = if (entry.cardioCompleted) palette.statusSuccess else palette.brandBlue,
                        bg = if (entry.cardioCompleted) palette.statusSuccessSoft else palette.brandBlueSoft,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (collapsed && entry.cardioCompleted) {
                                val hr = entry.avgHeartRateBpm?.let { " · 均心率 ${it}bpm" }.orEmpty()
                                "${entry.cardioEquipment} · ${entry.durationMinutes}分 · ${entry.resistanceLevel}档$hr"
                            } else {
                                "目标心率 ${entry.targetHrRange}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (collapsed && entry.cardioCompleted) palette.statusSuccess else palette.textSecondary,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!collapsed) {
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
                    } else if (entry.cardioCompleted) {
                        Surface(
                            shape = CircleShape,
                            color = palette.statusSuccessSoft,
                        ) {
                            Text(
                                text = "已完成",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.statusSuccess,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (!collapsed) {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("时长（目标 12–15 分钟）", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        ColorOsStepperPill(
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
                        ColorOsStepperPill(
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
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onUpdateEntry(entry.copy(cardioCompleted = !entry.cardioCompleted))
                        },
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
}
