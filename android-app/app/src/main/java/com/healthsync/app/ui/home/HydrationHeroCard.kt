package com.healthsync.app.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthsync.app.data.HydrationState
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsHeroCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.formatIntervalLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HydrationHeroCard(
    state: HydrationState,
    writeHydrationGranted: Boolean,
    onLogWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onOpenCustomSheet: () -> Unit,
    onOpenGoalSheet: () -> Unit,
    onOpenHistorySheet: () -> Unit,
    onOpenReminderSettings: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val haptic = LocalHapticFeedback.current
    val todayTotal = state.todayTotalMl()
    val goal = state.dailyGoalMl.coerceAtLeast(1)
    val rawProgress = (todayTotal.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 360),
        label = "water_progress",
    )
    val percent = ((todayTotal * 100L) / goal).toInt()
    val todayEntries = state.todayEntries()
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val subtitle = buildString {
        append(if (writeHydrationGranted) "HC 已连" else "本地暂存")
        append(" · ")
        if (state.reminderEnabled) {
            append("每${formatIntervalLabel(state.reminderIntervalMinutes)}提醒")
        } else {
            append("提醒关")
        }
    }

    ColorOsHeroCard {
        Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenReminderSettings)
                        .padding(end = 8.dp),
                ) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.WaterDrop,
                        tint = palette.waterCyan,
                        bg = palette.cardBackground.copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "今日饮水",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (todayEntries.isNotEmpty()) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUndoWater()
                            },
                            shape = CircleShape,
                            color = palette.cardBackground.copy(alpha = 0.9f),
                            border = BorderStroke(0.5.dp, palette.cardBorder),
                        ) {
                            Box(
                                modifier = Modifier.size(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = "撤回上一杯",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = onOpenGoalSheet,
                        shape = CircleShape,
                        color = if (percent >= 100) palette.statusSuccessSoft else palette.brandBlueSoft,
                    ) {
                        Text(
                            text = "$percent% · 目标",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (percent >= 100) palette.statusSuccess else palette.brandBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Big Aquamorphic numeric readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$todayTotal",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp),
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "/ $goal ml",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                if (todayTotal < goal) {
                    Text(
                        text = "还差 ${goal - todayTotal} ml",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textTertiary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                } else {
                    Text(
                        text = "已达标",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.statusSuccess,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            // Fluid capsule gradient progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground.copy(alpha = 0.78f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (percent >= 100) {
                                    listOf(palette.statusSuccess, palette.waterCyan)
                                } else {
                                    listOf(palette.waterCyan, palette.brandBlue)
                                }
                            )
                        ),
                )
            }

            // 4 Capsule Quick-Add Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(150, 250, 350, 500).forEach { ml ->
                    val isPrimary = ml == 250
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLogWater(ml)
                        },
                        shape = CircleShape,
                        color = if (isPrimary) palette.brandBlue else palette.cardBackground,
                        border = if (isPrimary) null else BorderStroke(0.5.dp, palette.cardBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+$ml",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isPrimary) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.6.dp,
                color = palette.cardBorder.copy(alpha = 0.75f),
            )

            // Footer: today's log summary (left -> history sheet) + custom ml pill (right -> custom sheet)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val summaryText = if (todayEntries.isNotEmpty()) {
                    val last = todayEntries.first()
                    val lastTime = timeFormatter.format(
                        Instant.ofEpochMilli(last.epochMillis).atZone(ZoneId.systemDefault())
                    )
                    "今日 ${todayEntries.size} 次 · 最近 $lastTime (+${last.volumeMl}ml)"
                } else {
                    "今日暂无记录 · 点上方一键记水"
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = todayEntries.isNotEmpty() || state.externalHealthConnectTodayMl > 0) {
                            onOpenHistorySheet()
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (todayEntries.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "查看明细",
                            tint = palette.textTertiary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = onOpenCustomSheet,
                    shape = CircleShape,
                    color = palette.cardBackground.copy(alpha = 0.92f),
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = palette.brandBlue,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "自定",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.brandBlue,
                        )
                    }
                }
            }
        }
    }
}
