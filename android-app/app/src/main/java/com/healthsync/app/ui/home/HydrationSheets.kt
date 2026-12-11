package com.healthsync.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.HydrationState
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsSelectablePill
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomWaterBottomSheet(
    onDismiss: () -> Unit,
    onConfirm: (ml: Int) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mlInput by remember { mutableStateOf("") }
    val parsedMl = mlInput.toIntOrNull()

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
                text = "自定义饮水量",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            Text(
                text = "常用补充量",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(100, 200, 300, 400, 600, 750).forEach { ml ->
                    ColorOsSelectablePill(
                        text = "+${ml}ml",
                        selected = parsedMl == ml,
                        onClick = { mlInput = ml.toString() },
                    )
                }
            }

            OutlinedTextField(
                value = mlInput,
                onValueChange = { s -> mlInput = s.filter { it.isDigit() }.take(4) },
                placeholder = { Text("输入饮水量（10–3000 ml）") },
                suffix = { Text("ml", color = palette.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            ColorOsPrimaryPillButton(
                text = if (parsedMl != null && parsedMl >= 10) "记录 +${parsedMl} ml" else "记录饮水",
                enabled = parsedMl != null && parsedMl in 10..3000,
                onClick = {
                    val value = parsedMl ?: return@ColorOsPrimaryPillButton
                    onConfirm(value)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaterGoalBottomSheet(
    currentGoalMl: Int,
    onDismiss: () -> Unit,
    onConfirm: (goalMl: Int) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var goalInput by remember(currentGoalMl) { mutableStateOf(currentGoalMl.toString()) }
    val parsedGoal = goalInput.toIntOrNull()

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
                text = "每日饮水目标",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1500, 1800, 2000, 2500, 3000, 3500).forEach { target ->
                    ColorOsSelectablePill(
                        text = "${target} ml",
                        selected = parsedGoal == target,
                        onClick = { goalInput = target.toString() },
                    )
                }
            }

            OutlinedTextField(
                value = goalInput,
                onValueChange = { s -> goalInput = s.filter { it.isDigit() }.take(5) },
                placeholder = { Text("自定义目标（500–10000 ml）") },
                suffix = { Text("ml", color = palette.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.canvasBackground,
                    unfocusedContainerColor = palette.canvasBackground,
                    focusedBorderColor = palette.brandBlue,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            ColorOsPrimaryPillButton(
                text = "保存目标",
                enabled = parsedGoal != null && parsedGoal in 500..10000,
                onClick = {
                    val value = parsedGoal ?: return@ColorOsPrimaryPillButton
                    onConfirm(value)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterHistoryBottomSheet(
    state: HydrationState,
    onDeleteEntry: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayEntries = state.todayEntries()
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val externalToday = if (state.externalDateKey == state.todayDateKey()) {
        state.externalHealthConnectTodayMl
    } else {
        0
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "今日饮水明细",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "合计 ${state.todayTotalMl()} ml",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = palette.brandBlue,
                )
            }

            if (externalToday > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.brandBlueSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "包含其他应用写入 Health Connect 的 +${externalToday} ml",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.brandBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }

            if (todayEntries.isEmpty()) {
                Text(
                    text = "今日尚未在 HealthSync 内记录饮水",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((todayEntries.size.coerceAtMost(7)) * 56).dp),
                ) {
                    items(todayEntries, key = { it.id }) { entry ->
                        val t = timeFormatter.format(
                            Instant.ofEpochMilli(entry.epochMillis).atZone(ZoneId.systemDefault())
                        )
                        val (tagText, tagBg, tagColor) = when {
                            entry.writtenToHealthConnect -> Triple(
                                "已写入 HC",
                                palette.statusSuccessSoft,
                                palette.statusSuccess,
                            )
                            entry.syncedDirectToServer -> Triple(
                                "已传服务端",
                                palette.brandBlueSoft,
                                palette.brandBlue,
                            )
                            else -> Triple(
                                "待同步",
                                palette.pillNeutralBg,
                                palette.textSecondary,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.canvasBackground)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = t,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = palette.textSecondary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "+${entry.volumeMl} ml",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = palette.textPrimary,
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = tagBg,
                                ) {
                                    Text(
                                        text = tagText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tagColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
