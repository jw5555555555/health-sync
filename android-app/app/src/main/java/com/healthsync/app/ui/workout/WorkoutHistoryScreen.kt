package com.healthsync.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.CompletedWorkoutSession
import com.healthsync.app.data.ExerciseKind
import com.healthsync.app.data.WorkoutPlanDay
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsSelectablePill
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.formatShortDateTime
import com.healthsync.app.ui.formatWeight
import kotlin.math.roundToInt

@Composable
fun WorkoutHistoryScreen(
    history: List<CompletedWorkoutSession>,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    var filterDayId by rememberSaveable { mutableStateOf("all") }
    var pendingDelete by remember { mutableStateOf<CompletedWorkoutSession?>(null) }

    val filtered = remember(history, filterDayId) {
        if (filterDayId == "all") history else history.filter { it.dayId == filterDayId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "训练历史（${history.size}）",
            onBack = onBack,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ColorOsSelectablePill(
                text = "全部",
                selected = filterDayId == "all",
                onClick = { filterDayId = "all" },
            )
            ColorOsSelectablePill(
                text = "周一 · 下肢+核心",
                selected = filterDayId == WorkoutPlanDay.MONDAY.id,
                onClick = { filterDayId = WorkoutPlanDay.MONDAY.id },
            )
            ColorOsSelectablePill(
                text = "周四 · 上肢+心肺",
                selected = filterDayId == WorkoutPlanDay.THURSDAY.id,
                onClick = { filterDayId = WorkoutPlanDay.THURSDAY.id },
            )
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                ColorOsCard {
                    Text(
                        text = if (history.isEmpty()) {
                            "暂无已保存的训练记录，完成训练后将自动记录在此并随同步上传。"
                        } else {
                            "该分组下暂无训练记录。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { session ->
                    var expanded by remember(session.id) { mutableStateOf(false) }
                    val durationMin = ((session.finishedAtMs - session.startedAtMs) / 60_000L).coerceAtLeast(1L)

                    ColorOsCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded = !expanded },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary,
                                    )
                                    Text(
                                        text = "${formatShortDateTime(session.finishedAtMs)} · ${durationMin}分钟 · ${session.totalSetsCompleted}组 · ${session.totalVolumeKg.roundToInt()}kg",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = palette.textSecondary,
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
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
                                if (session.notes.isNotBlank()) {
                                    Text(
                                        text = "备注：${session.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.brandBlue,
                                    )
                                }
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
                                    TextButton(onClick = { pendingDelete = session }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = palette.statusDanger,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("删除记录", color = palette.statusDanger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        DeleteHistoryConfirmDialog(
            sessionTitle = "${target.title} (${formatShortDateTime(target.finishedAtMs)})",
            onDismiss = { pendingDelete = null },
            onConfirmDelete = { onDelete(target.id) },
        )
    }
}
