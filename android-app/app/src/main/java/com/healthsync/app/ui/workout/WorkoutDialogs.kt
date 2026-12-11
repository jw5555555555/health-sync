package com.healthsync.app.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.ActiveWorkoutDraft
import com.healthsync.app.data.ExerciseKind
import com.healthsync.app.data.ExerciseSessionEntry
import com.healthsync.app.data.WorkoutSetLog
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsSecondaryPillButton
import com.healthsync.app.ui.formatDuration
import com.healthsync.app.ui.formatWeight
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinishWorkoutBottomSheet(
    draft: ActiveWorkoutDraft,
    elapsedSeconds: Long,
    onDismiss: () -> Unit,
    onConfirmFinish: (notes: String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var notesInput by remember(draft.id) { mutableStateOf(draft.notes) }
    val completed = draft.completedUnits()
    val total = draft.totalUnits()
    val volume = draft.totalVolumeKg().roundToInt()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "完成本次训练？",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.canvasBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SummaryMetricCol("用时", formatDuration(elapsedSeconds))
                    SummaryMetricCol("完成组数", "$completed / $total")
                    SummaryMetricCol("总容量", "$volume kg")
                }
            }

            if (completed == 0) {
                Text(
                    text = "提示：当前尚未勾选完成任何组，仍可保存或返回继续打卡。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.statusWarning,
                )
            }

            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it.take(200) },
                label = { Text("训练备注（可选）") },
                placeholder = { Text("例如：右肩略紧，推胸可下次加至 19kg") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorOsSecondaryPillButton(
                    text = "继续练",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.75f),
                )
                ColorOsPrimaryPillButton(
                    text = "保存并结束",
                    onClick = { onConfirmFinish(notesInput.trim()) },
                    modifier = Modifier.weight(1.25f),
                )
            }
        }
    }
}

@Composable
private fun SummaryMetricCol(label: String, value: String) {
    val palette = LocalColorOsPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = palette.textPrimary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExactWeightBottomSheet(
    initialKg: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kgInput by remember(initialKg) { mutableStateOf(formatWeight(initialKg)) }
    val parsed = kgInput.toDoubleOrNull()?.coerceIn(0.0, 500.0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "输入精确配重",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            OutlinedTextField(
                value = kgInput,
                onValueChange = { s ->
                    kgInput = s.filter { it.isDigit() || it == '.' }.take(6)
                },
                singleLine = true,
                suffix = { Text("kg", color = palette.textSecondary) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(-2.5, -1.0, 1.0, 2.5).forEach { delta ->
                    val label = if (delta > 0) "+${formatWeight(delta)}" else formatWeight(delta)
                    ColorOsSecondaryPillButton(
                        text = label,
                        onClick = {
                            val base = kgInput.toDoubleOrNull() ?: initialKg
                            val next = (base + delta).coerceIn(0.0, 500.0)
                            kgInput = formatWeight(next)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            ColorOsPrimaryPillButton(
                text = "确定配重",
                enabled = parsed != null,
                onClick = {
                    val v = parsed ?: return@ColorOsPrimaryPillButton
                    onConfirm(v)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExerciseBottomSheet(
    onDismiss: () -> Unit,
    onAdd: (ExerciseSessionEntry) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameInput by remember { mutableStateOf("") }
    var equipInput by remember { mutableStateOf("") }
    var weightInput by remember { mutableStateOf("10") }
    var repsInput by remember { mutableStateOf("12") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "添加临时动作",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("动作名称") },
                placeholder = { Text("如：哑铃侧平举 / 平板支撑") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = equipInput,
                onValueChange = { equipInput = it },
                label = { Text("器材（可选）") },
                placeholder = { Text("如：哑铃 / 瑜伽垫") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { s -> weightInput = s.filter { it.isDigit() || it == '.' }.take(5) },
                    label = { Text("配重 kg") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.canvasBackground,
                        unfocusedContainerColor = palette.canvasBackground,
                        focusedBorderColor = palette.brandBlue,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = repsInput,
                    onValueChange = { s -> repsInput = s.filter { it.isDigit() }.take(3) },
                    label = { Text("次数") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.canvasBackground,
                        unfocusedContainerColor = palette.canvasBackground,
                        focusedBorderColor = palette.brandBlue,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.width(4.dp))
            ColorOsPrimaryPillButton(
                text = "添加到本次训练",
                enabled = nameInput.isNotBlank(),
                onClick = {
                    val kg = weightInput.toDoubleOrNull() ?: 0.0
                    val reps = (repsInput.toIntOrNull() ?: 12).coerceIn(1, 200)
                    val entry = ExerciseSessionEntry(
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
                    onAdd(entry)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun MachineNoteDialog(
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var noteText by remember(initialNote) { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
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
            TextButton(onClick = {
                onSave(noteText)
                onDismiss()
            }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
fun DiscardWorkoutDialog(
    onDismiss: () -> Unit,
    onConfirmDiscard: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("放弃本次训练？") },
        text = { Text("当前尚未保存的组数记录将被清空，已保存的历史记录不受影响。") },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirmDiscard()
            }) {
                Text("确认放弃", color = palette.statusDanger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("继续训练")
            }
        },
    )
}

@Composable
fun DeleteHistoryConfirmDialog(
    sessionTitle: String,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除训练记录？") },
        text = { Text("确认删除「$sessionTitle」？删除后本地记录不可恢复。") },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirmDelete()
            }) {
                Text("删除", color = palette.statusDanger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
