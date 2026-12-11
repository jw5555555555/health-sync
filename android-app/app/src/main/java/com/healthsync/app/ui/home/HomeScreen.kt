package com.healthsync.app.ui.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthsync.app.data.HydrationState
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.data.WorkoutPresets
import com.healthsync.app.data.WorkoutStoreState
import com.healthsync.app.ui.ConfigIssue
import com.healthsync.app.ui.HydrationActions
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.SyncActions
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsFluidPill
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsSecondaryPillButton
import com.healthsync.app.ui.computeConfigIssues
import com.healthsync.app.ui.formatShortDateTime
import com.healthsync.app.ui.navigation.SettingsSubPage
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    settings: SyncSettings,
    hydrationState: HydrationState,
    workoutState: WorkoutStoreState,
    permStatus: PermissionStatusUi,
    isSyncing: Boolean,
    scrollState: ScrollState,
    hydrationActions: HydrationActions,
    syncActions: SyncActions,
    onOpenSettings: (SettingsSubPage) -> Unit,
    onJumpToWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val issues = remember(settings, hydrationState, permStatus) {
        computeConfigIssues(settings, hydrationState, permStatus)
    }

    var showCustomWaterSheet by rememberSaveable { mutableStateOf(false) }
    var showGoalSheet by rememberSaveable { mutableStateOf(false) }
    var showHistorySheet by rememberSaveable { mutableStateOf(false) }

    val dateSubtitle = remember {
        val today = LocalDate.now()
        val weekLabel = when (today.dayOfWeek) {
            DayOfWeek.MONDAY -> "周一"
            DayOfWeek.TUESDAY -> "周二"
            DayOfWeek.WEDNESDAY -> "周三"
            DayOfWeek.THURSDAY -> "周四"
            DayOfWeek.FRIDAY -> "周五"
            DayOfWeek.SATURDAY -> "周六"
            DayOfWeek.SUNDAY -> "周日"
        }
        "${today.monthValue}月${today.dayOfMonth}日 · $weekLabel"
    }

    val isSyncHealthy = settings.lastSyncStatus == "同步成功" || settings.lastSyncStatus == "已是最新"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(4.dp))

        // Top Bar: Large Title + Fluid Cloud Sync Pill + Top-right Settings Gear with badge dot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "今日",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = dateSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ColorOsFluidPill(
                    text = if (isSyncing) "同步中" else settings.lastSyncStatus,
                    dotColor = if (isSyncHealthy) palette.statusSuccess else palette.statusWarning,
                    isLoading = isSyncing,
                    onClick = if (isSyncing) null else ({ onOpenSettings(SettingsSubPage.SYNC_LOGS) }),
                )

                Surface(
                    onClick = { onOpenSettings(SettingsSubPage.OVERVIEW) },
                    shape = CircleShape,
                    color = palette.cardBackground,
                    border = BorderStroke(0.6.dp, palette.cardBorder),
                ) {
                    Box(
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "设置",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        if (issues.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(palette.statusWarning)
                            )
                        }
                    }
                }
            }
        }

        // Conditional Smart Config Guidance Banner (completely hidden when everything is healthy)
        if (issues.isNotEmpty()) {
            ConfigIssueBanner(
                issues = issues,
                onClick = {
                    if (issues.size == 1) {
                        onOpenSettings(issues.first().targetPage)
                    } else {
                        onOpenSettings(SettingsSubPage.OVERVIEW)
                    }
                },
            )
        }

        // 1. Hydration Hero Card (Streamlined, zero clutter)
        HydrationHeroCard(
            state = hydrationState,
            writeHydrationGranted = permStatus.writeHydrationGranted,
            onLogWater = hydrationActions.onLogWater,
            onUndoWater = hydrationActions.onUndoWater,
            onOpenCustomSheet = { showCustomWaterSheet = true },
            onOpenGoalSheet = { showGoalSheet = true },
            onOpenHistorySheet = { showHistorySheet = true },
            onOpenReminderSettings = { onOpenSettings(SettingsSubPage.WATER_REMINDER) },
        )

        // 2. Sync Pulse Card (Compact KPI + One-tap Incremental Sync + Logs entry)
        SyncPulseCard(
            settings = settings,
            isSyncing = isSyncing,
            onSyncNow = { syncActions.onManualSync(false) },
            onOpenLogs = { onOpenSettings(SettingsSubPage.SYNC_LOGS) },
        )

        // 3. Today Workout Quick Linkage Card
        TodayWorkoutQuickCard(
            workoutState = workoutState,
            onJumpToWorkout = onJumpToWorkout,
        )

        Spacer(Modifier.height(20.dp))
    }

    if (showCustomWaterSheet) {
        CustomWaterBottomSheet(
            onDismiss = { showCustomWaterSheet = false },
            onConfirm = { ml -> hydrationActions.onLogWater(ml) },
        )
    }

    if (showGoalSheet) {
        WaterGoalBottomSheet(
            currentGoalMl = hydrationState.dailyGoalMl,
            onDismiss = { showGoalSheet = false },
            onConfirm = { goal -> hydrationActions.onUpdateGoal(goal) },
        )
    }

    if (showHistorySheet) {
        WaterHistoryBottomSheet(
            state = hydrationState,
            onDeleteEntry = hydrationActions.onDeleteEntry,
            onDismiss = { showHistorySheet = false },
        )
    }
}

@Composable
private fun ConfigIssueBanner(
    issues: List<ConfigIssue>,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = palette.statusWarningSoft,
        border = BorderStroke(0.6.dp, palette.statusWarning.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = palette.statusWarning,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (issues.size == 1) {
                            "待完成配置：${issues.first().shortLabel}"
                        } else {
                            "${issues.size} 项配置待完成"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.statusWarning,
                    )
                    if (issues.size > 1) {
                        Text(
                            text = issues.joinToString(" · ") { it.shortLabel },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "前往配置",
                tint = palette.statusWarning,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SyncPulseCard(
    settings: SyncSettings,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val timeText = remember(settings.lastSyncTimeMs) { formatShortDateTime(settings.lastSyncTimeMs) }

    ColorOsCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.Sync,
                        tint = palette.brandBlue,
                        bg = palette.brandBlueSoft,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "健康数据同步",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (settings.autoSyncEnabled) {
                                "后台每 ${settings.syncIntervalMinutes} 分钟增量同步"
                            } else {
                                "后台自动同步已关闭"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                    )
                    if (settings.lastSyncDurationMs > 0L) {
                        Text(
                            text = "耗时 ${settings.lastSyncDurationMs}ms",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.textTertiary,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${settings.totalUploadedRecords}",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp),
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "条累计上传",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }

                Text(
                    text = settings.lastSyncMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandBlue,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.weight(1.35f),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSyncing) "正在同步..." else "立即增量同步")
                }

                ColorOsSecondaryPillButton(
                    text = "日志",
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    onClick = onOpenLogs,
                    modifier = Modifier.weight(0.65f),
                )
            }
        }
    }
}

@Composable
private fun TodayWorkoutQuickCard(
    workoutState: WorkoutStoreState,
    onJumpToWorkout: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val activeDraft = workoutState.activeDraft

    if (activeDraft != null) {
        Surface(
            onClick = onJumpToWorkout,
            shape = RoundedCornerShape(24.dp),
            color = palette.statusSuccessSoft,
            border = BorderStroke(0.8.dp, palette.statusSuccess.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                ) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.FitnessCenter,
                        tint = palette.statusSuccess,
                        bg = palette.cardBackground.copy(alpha = 0.9f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = activeDraft.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "训练中 · 已完成 ${activeDraft.completedUnits()}/${activeDraft.totalUnits()} 组 · ${activeDraft.totalVolumeKg().roundToInt()} kg",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.statusSuccess,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = palette.statusSuccess,
                ) {
                    Text(
                        text = "继续",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
        return
    }

    val recommendedDay = remember { WorkoutPresets.recommendedPlanDay() }
    val exerciseCount = remember(recommendedDay) {
        WorkoutPresets.templates.count { it.dayId == recommendedDay.id }
    }
    val lastSession = workoutState.history.firstOrNull()
    val subtitle = if (lastSession != null) {
        "上次：${formatShortDateTime(lastSession.finishedAtMs)} · ${lastSession.totalSetsCompleted} 组 · ${lastSession.totalVolumeKg.roundToInt()} kg"
    } else {
        "共 $exerciseCount 个预设动作 · 自动记忆器材配重与档位"
    }

    Surface(
        onClick = onJumpToWorkout,
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBackground,
        border = BorderStroke(0.6.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            ) {
                ColorOsIconBadge(
                    icon = Icons.Rounded.FitnessCenter,
                    tint = palette.brandBlue,
                    bg = palette.brandBlueSoft,
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "今日推荐 · ${recommendedDay.shortTitle}",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = palette.brandBlueSoft,
            ) {
                Text(
                    text = "去锻炼",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.brandBlue,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
