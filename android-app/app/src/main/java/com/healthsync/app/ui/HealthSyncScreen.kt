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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthsync.app.data.HydrationState
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.health.HealthCategory
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class PermissionStatusUi(
    val sdkAvailable: Boolean = false,
    val sdkStatusLabel: String = "检测中",
    val grantedTypeCount: Int = 0,
    val totalEnabledTypeCount: Int = 0,
    val backgroundReadSupported: Boolean = false,
    val backgroundReadGranted: Boolean = false,
    val historyReadSupported: Boolean = false,
    val historyReadGranted: Boolean = false,
    val writeHydrationGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val isOppoFamily: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthSyncScreen(
    settings: SyncSettings,
    hydrationState: HydrationState,
    permStatus: PermissionStatusUi,
    isSyncing: Boolean,
    isTestingConnection: Boolean,
    onLogWater: (ml: Int) -> Unit,
    onUndoWater: () -> Unit,
    onDeleteWaterEntry: (entryId: String) -> Unit,
    onUpdateWaterGoal: (goalMl: Int) -> Unit,
    onPinWaterWidget: () -> Unit,
    onUpdateWaterReminder: (
        enabled: Boolean,
        intervalMin: Int,
        startHour: Int,
        endHour: Int,
        skipWhenGoalMet: Boolean,
    ) -> Unit,
    onSendTestWaterNotification: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSaveServerConfig: (url: String, token: String) -> Unit,
    onTestConnection: (url: String, token: String) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onManualSync: (forceFullResync: Boolean) -> Unit,
    onUpdatePolicy: (SyncSettings) -> Unit,
    onToggleCategory: (HealthCategory, Boolean) -> Unit,
    onRequestIgnoreBatteryOpt: () -> Unit,
    onOpenOppoAutoStart: () -> Unit,
    onOpenOppoBattery: () -> Unit,
    onOpenAppDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    var serverUrlInput by rememberSaveable { mutableStateOf(settings.serverUrl) }
    var bearerTokenInput by rememberSaveable { mutableStateOf(settings.bearerToken) }
    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    var initializedFields by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.serverUrl, settings.bearerToken) {
        if (!initializedFields && (settings.serverUrl.isNotEmpty() || settings.bearerToken.isNotEmpty())) {
            serverUrlInput = settings.serverUrl
            bearerTokenInput = settings.bearerToken
            initializedFields = true
        }
    }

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

            // ColorOS Large Title + Fluid Cloud Status Capsule
            ColorOsHeader(
                statusText = if (isSyncing) "同步中" else settings.lastSyncStatus,
                isHealthy = settings.lastSyncStatus == "同步成功" || settings.lastSyncStatus == "已是最新",
                isSyncing = isSyncing,
            )

            // 1. Aquamorphic Hero Water Card (OPPO 健康饮水风格)
            ColorOsHydrationHeroCard(
                state = hydrationState,
                writeHydrationGranted = permStatus.writeHydrationGranted,
                onLogWater = onLogWater,
                onUndoWater = onUndoWater,
                onDeleteEntry = onDeleteWaterEntry,
                onUpdateGoal = onUpdateWaterGoal,
                onPinWidget = onPinWaterWidget,
            )

            // 1.5 Scheduled Water Reminder & OPPO Watch S Interactive Push
            ColorOsSectionTitle("定时喝水提醒 · 手表联动")
            ColorOsWaterReminderCard(
                state = hydrationState,
                notificationGranted = permStatus.notificationPermissionGranted,
                onUpdateReminder = onUpdateWaterReminder,
                onSendTestNotification = onSendTestWaterNotification,
                onOpenNotificationSettings = onOpenNotificationSettings,
            )

            // 2. Sync Overview KPI Card
            ColorOsSyncOverviewCard(
                settings = settings,
                isSyncing = isSyncing,
                onSyncNow = { onManualSync(false) },
                onForceFullSync = { onManualSync(true) },
            )

            // 3. Permissions & OPPO ColorOS Background Guard
            ColorOsSectionTitle("权限与后台保障")
            ColorOsPermissionsCard(
                status = permStatus,
                onRequestPermissions = onRequestPermissions,
                onOpenHealthConnect = onOpenHealthConnectSettings,
            )
            ColorOsOppoGuardCard(
                status = permStatus,
                onRequestIgnoreBatteryOpt = onRequestIgnoreBatteryOpt,
                onOpenOppoAutoStart = onOpenOppoAutoStart,
                onOpenOppoBattery = onOpenOppoBattery,
                onOpenAppDetails = onOpenAppDetails,
            )

            // 4. Server Config
            ColorOsSectionTitle("同步服务器")
            ColorOsCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorOsIconBadge(
                            icon = Icons.Rounded.CloudUpload,
                            tint = palette.brandBlue,
                            bg = palette.brandBlueSoft,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "目标接收端点",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "支持自托管 HTTP/HTTPS 与 Bearer Token",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    ColorOsTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = "服务器地址 (Base URL)",
                        placeholder = "http://192.168.1.100:8765",
                        keyboardType = KeyboardType.Uri,
                    )

                    ColorOsTextField(
                        value = bearerTokenInput,
                        onValueChange = { bearerTokenInput = it },
                        label = "Bearer Token（可选）",
                        placeholder = "与服务端 --token 一致",
                        isSecret = true,
                        secretVisible = tokenVisible,
                        onToggleSecret = { tokenVisible = !tokenVisible },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ColorOsPrimaryPillButton(
                            text = "保存配置",
                            onClick = { onSaveServerConfig(serverUrlInput, bearerTokenInput) },
                            modifier = Modifier.weight(1f),
                        )
                        ColorOsSecondaryPillButton(
                            text = if (isTestingConnection) "测试中..." else "测试连接",
                            enabled = !isTestingConnection,
                            onClick = { onTestConnection(serverUrlInput, bearerTokenInput) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 5. Energy & Sync Policy
            ColorOsSectionTitle("节能与同步策略")
            ColorOsSyncPolicyCard(
                settings = settings,
                onUpdatePolicy = onUpdatePolicy,
            )

            // 6. Data Categories
            ColorOsSectionTitle("数据类型分组（40 项）")
            ColorOsCategoriesCard(
                enabledCategories = settings.enabledCategories,
                onToggleCategory = onToggleCategory,
            )

            // 7. Recent Logs
            ColorOsSectionTitle("同步日志")
            ColorOsLogsCard(logs = settings.recentLogs)

            Spacer(Modifier.height(28.dp))
        }
}

@Composable
private fun ColorOsHeader(
    statusText: String,
    isHealthy: Boolean,
    isSyncing: Boolean,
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
                text = "HealthSync",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            Text(
                text = "健康数据节能同步 · 快捷喝水",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }

        // ColorOS Fluid Cloud inspired status pill
        Surface(
            shape = CircleShape,
            color = palette.fluidCapsuleBg,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.waterCyan,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isHealthy) palette.statusSuccess else palette.statusWarning)
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.fluidCapsuleContent,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorOsHydrationHeroCard(
    state: HydrationState,
    writeHydrationGranted: Boolean,
    onLogWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onDeleteEntry: (String) -> Unit,
    onUpdateGoal: (Int) -> Unit,
    onPinWidget: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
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

    var customMlInput by rememberSaveable { mutableStateOf("") }
    var showGoalPicker by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.waterHeroStart, palette.waterHeroEnd)
                )
            )
            .border(0.8.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.WaterDrop,
                        tint = palette.waterCyan,
                        bg = palette.cardBackground.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "今日饮水",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (writeHydrationGranted) "已连接 Health Connect" else "本地记录 · 同步时上传",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                // Pin desktop widget capsule
                Surface(
                    onClick = onPinWidget,
                    shape = CircleShape,
                    color = palette.cardBackground.copy(alpha = 0.9f),
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                            tint = palette.brandBlue,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "桌面组件",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.brandBlue,
                        )
                    }
                }
            }

            // Big Aquamorphic numeric readout + goal pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$todayTotal",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp),
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "/ $goal ml",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }

                Surface(
                    onClick = { showGoalPicker = !showGoalPicker },
                    shape = CircleShape,
                    color = palette.brandBlueSoft,
                ) {
                    Text(
                        text = "$percent% · 目标",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.brandBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Fluid capsule gradient progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground.copy(alpha = 0.75f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.waterCyan, palette.brandBlue)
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
                        onClick = { onLogWater(ml) },
                        shape = CircleShape,
                        color = if (isPrimary) palette.brandBlue else palette.cardBackground,
                        border = if (isPrimary) null else BorderStroke(0.5.dp, palette.cardBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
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

            // Custom volume input + undo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customMlInput,
                    onValueChange = { input -> customMlInput = input.filter { it.isDigit() }.take(4) },
                    placeholder = { Text("自定义 ml", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.cardBackground,
                        unfocusedContainerColor = palette.cardBackground.copy(alpha = 0.9f),
                        focusedBorderColor = palette.brandBlue,
                        unfocusedBorderColor = palette.cardBorder,
                    ),
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    onClick = {
                        val ml = customMlInput.toIntOrNull()
                        if (ml != null && ml >= 10) {
                            onLogWater(ml)
                            customMlInput = ""
                        }
                    },
                    shape = CircleShape,
                    color = if ((customMlInput.toIntOrNull() ?: 0) >= 10) palette.brandBlue else palette.pillNeutralBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "记录",
                            tint = if ((customMlInput.toIntOrNull() ?: 0) >= 10) Color.White else palette.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "记水",
                            style = MaterialTheme.typography.labelLarge,
                            color = if ((customMlInput.toIntOrNull() ?: 0) >= 10) Color.White else palette.textTertiary,
                        )
                    }
                }

                Surface(
                    onClick = { if (todayEntries.isNotEmpty()) onUndoWater() },
                    shape = CircleShape,
                    color = palette.cardBackground,
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                ) {
                    Box(
                        modifier = Modifier.size(46.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "撤回上一杯",
                            tint = if (todayEntries.isNotEmpty()) palette.textPrimary else palette.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (showGoalPicker) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(1500, 2000, 2500, 3000, 3500).forEach { target ->
                        ColorOsSelectablePill(
                            text = "${target}ml",
                            selected = goal == target,
                            onClick = {
                                onUpdateGoal(target)
                                showGoalPicker = false
                            },
                        )
                    }
                }
            }

            if (todayEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showHistory = !showHistory }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val last = todayEntries.first()
                    val lastTime = timeFormatter.format(
                        Instant.ofEpochMilli(last.epochMillis).atZone(ZoneId.systemDefault())
                    )
                    Text(
                        text = "今日 ${todayEntries.size} 次 · 最近 $lastTime (+${last.volumeMl}ml)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Icon(
                        imageVector = if (showHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (showHistory) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        todayEntries.take(8).forEach { entry ->
                            val t = timeFormatter.format(
                                Instant.ofEpochMilli(entry.epochMillis).atZone(ZoneId.systemDefault())
                            )
                            val tag = when {
                                entry.writtenToHealthConnect -> "已写入 HC"
                                entry.syncedDirectToServer -> "已传服务端"
                                else -> "待同步"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.cardBackground.copy(alpha = 0.8f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$t   +${entry.volumeMl} ml",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = palette.textPrimary,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textTertiary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { onDeleteEntry(entry.id) },
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp),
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorOsWaterReminderCard(
    state: HydrationState,
    notificationGranted: Boolean,
    onUpdateReminder: (Boolean, Int, Int, Int, Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val intervalOptions = listOf(45 to "45分钟", 60 to "1小时", 90 to "1.5小时", 120 to "2小时", 180 to "3小时")
    val windowOptions = listOf(
        Triple(8, 21, "08:00–21:00"),
        Triple(9, 22, "09:00–22:00"),
        Triple(9, 23, "09:00–23:00"),
        Triple(10, 22, "10:00–22:00"),
    )

    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.NotificationsActive,
                        tint = palette.brandBlue,
                        bg = palette.brandBlueSoft,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "定时推送提醒",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "推送带 +150/+250/+500ml 按钮，支持手表操作",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                Switch(
                    checked = state.reminderEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateReminder(
                            enabled,
                            state.reminderIntervalMinutes,
                            state.reminderStartHour,
                            state.reminderEndHour,
                            state.skipReminderWhenGoalMet,
                        )
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.brandBlue,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = palette.pillNeutralBg,
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }

            if (!notificationGranted) {
                ColorOsInsetDivider()
                ColorOsStatusRow(
                    label = "系统通知权限",
                    value = "未开启（点击下方开启）",
                    ok = false,
                )
            }

            ColorOsInsetDivider()
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "提醒间隔（5 分钟省电合并窗口，刚喝水自动顺延）",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    intervalOptions.forEach { (min, label) ->
                        ColorOsSelectablePill(
                            text = label,
                            selected = state.reminderIntervalMinutes == min,
                            onClick = {
                                onUpdateReminder(
                                    state.reminderEnabled,
                                    min,
                                    state.reminderStartHour,
                                    state.reminderEndHour,
                                    state.skipReminderWhenGoalMet,
                                )
                            },
                        )
                    }
                }
            }

            ColorOsInsetDivider()
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "提醒时段（夜间完全免唤醒）",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    windowOptions.forEach { (sH, eH, label) ->
                        ColorOsSelectablePill(
                            text = label,
                            selected = state.reminderStartHour == sH && state.reminderEndHour == eH,
                            onClick = {
                                onUpdateReminder(
                                    state.reminderEnabled,
                                    state.reminderIntervalMinutes,
                                    sH,
                                    eH,
                                    state.skipReminderWhenGoalMet,
                                )
                            },
                        )
                    }
                }
            }

            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "达标后自动免打扰",
                subtitle = "今日饮水达到 ${state.dailyGoalMl}ml 目标后自动暂停推送",
                checked = state.skipReminderWhenGoalMet,
                onCheckedChange = { skip ->
                    onUpdateReminder(
                        state.reminderEnabled,
                        state.reminderIntervalMinutes,
                        state.reminderStartHour,
                        state.reminderEndHour,
                        skip,
                    )
                },
            )

            ColorOsInsetDivider()
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "OPPO Watch S 联动提示：请在手机「健康 (HeyTap Health) → 设备 → 消息通知」中勾选 HealthSync，手表收到提醒后可直接点 +150ml / +250ml / +500ml 静默记水。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ColorOsPrimaryPillButton(
                        text = "测试手表推送",
                        onClick = onSendTestNotification,
                        modifier = Modifier.weight(1.1f),
                    )
                    ColorOsSecondaryPillButton(
                        text = "通知渠道设置",
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.weight(0.9f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorOsSyncOverviewCard(
    settings: SyncSettings,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onForceFullSync: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val timeText = remember(settings.lastSyncTimeMs) {
        if (settings.lastSyncTimeMs <= 0L) {
            "尚未同步"
        } else {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(settings.lastSyncTimeMs))
        }
    }

    ColorOsCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "累计上传记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${settings.totalUploadedRecords}",
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "条",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "最近同步时间",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                    )
                    if (settings.lastSyncDurationMs > 0L) {
                        Text(
                            text = "耗时 ${settings.lastSyncDurationMs}ms",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    }
                }
            }

            Text(
                text = settings.lastSyncMessage,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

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
                    modifier = Modifier.weight(1.3f),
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
                    text = "重拉历史",
                    icon = Icons.Rounded.Refresh,
                    enabled = !isSyncing,
                    onClick = onForceFullSync,
                    modifier = Modifier.weight(0.9f),
                )
            }
        }
    }
}

@Composable
private fun ColorOsPermissionsCard(
    status: PermissionStatusUi,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnect: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorOsIconBadge(
                    icon = Icons.Rounded.Security,
                    tint = palette.statusSuccess,
                    bg = palette.statusSuccessSoft,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Health Connect 授权",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
            }

            ColorOsStatusRow("Health Connect 服务", status.sdkStatusLabel, status.sdkAvailable)
            ColorOsInsetDivider()
            ColorOsStatusRow(
                "已授权数据类型",
                "${status.grantedTypeCount} / ${status.totalEnabledTypeCount}",
                status.grantedTypeCount > 0,
            )
            ColorOsInsetDivider()
            ColorOsStatusRow(
                "后台自动读取",
                when {
                    !status.backgroundReadSupported -> "系统不支持"
                    status.backgroundReadGranted -> "已开启"
                    else -> "未开启"
                },
                status.backgroundReadGranted,
            )
            ColorOsInsetDivider()
            ColorOsStatusRow(
                "30天前历史数据",
                when {
                    !status.historyReadSupported -> "系统不支持"
                    status.historyReadGranted -> "已开启"
                    else -> "仅近30天"
                },
                status.historyReadGranted,
            )
            ColorOsInsetDivider()
            ColorOsStatusRow(
                "饮水写入（快捷记水）",
                if (status.writeHydrationGranted) "已开启" else "未开启",
                status.writeHydrationGranted,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorOsPrimaryPillButton(
                    text = "一键申请权限",
                    enabled = status.sdkAvailable,
                    onClick = onRequestPermissions,
                    modifier = Modifier.weight(1.2f),
                )
                ColorOsSecondaryPillButton(
                    text = "系统设置",
                    onClick = onOpenHealthConnect,
                    modifier = Modifier.weight(0.8f),
                )
            }
        }
    }
}

@Composable
private fun ColorOsOppoGuardCard(
    status: PermissionStatusUi,
    onRequestIgnoreBatteryOpt: () -> Unit,
    onOpenOppoAutoStart: () -> Unit,
    onOpenOppoBattery: () -> Unit,
    onOpenAppDetails: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val title = if (status.isOppoFamily) "ColorOS 后台与续航优化" else "系统后台与续航优化"

    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorOsIconBadge(
                    icon = Icons.Rounded.BatterySaver,
                    tint = palette.statusWarning,
                    bg = palette.statusWarningSoft,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "无常驻服务 · 零变动不联网 · 15~30分钟稳态唤醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            ColorOsStatusRow(
                label = "忽略系统电池优化",
                value = if (status.ignoringBatteryOptimizations) "已放行" else "待配置",
                ok = status.ignoringBatteryOptimizations,
            )
            ColorOsInsetDivider()

            ColorOsNavigationRow(
                title = "忽略电池优化白名单",
                subtitle = "防止 15~30 分钟定时增量任务被系统冻结",
                onClick = onRequestIgnoreBatteryOpt,
            )
            ColorOsInsetDivider()
            ColorOsNavigationRow(
                title = "自启动与完全后台行为",
                subtitle = "ColorOS 耗电管理 → 开启「允许完全后台行为」与「允许自启动」",
                onClick = onOpenOppoAutoStart,
            )
            ColorOsInsetDivider()
            ColorOsNavigationRow(
                title = "应用电池管理 / 应用详情",
                subtitle = "快速跳转系统设置核查权限与耗电策略",
                onClick = { if (status.isOppoFamily) onOpenOppoBattery() else onOpenAppDetails() },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorOsSyncPolicyCard(
    settings: SyncSettings,
    onUpdatePolicy: (SyncSettings) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val intervalOptions = listOf(15L to "15分钟", 30L to "30分钟", 60L to "1小时", 120L to "2小时", 360L to "6小时")
    val lookbackOptions = listOf(7 to "7天", 30 to "30天", 90 to "90天", 365 to "365天")

    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            ColorOsSwitchRow(
                title = "后台定时增量同步",
                subtitle = "WorkManager 弹性合并唤醒，无变更时不联网",
                checked = settings.autoSyncEnabled,
                onCheckedChange = { onUpdatePolicy(settings.copy(autoSyncEnabled = it)) },
            )
            ColorOsInsetDivider()

            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "同步间隔（推荐 30 分钟兼顾实时与续航）",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    intervalOptions.forEach { (minutes, label) ->
                        ColorOsSelectablePill(
                            text = label,
                            selected = settings.syncIntervalMinutes == minutes,
                            onClick = { onUpdatePolicy(settings.copy(syncIntervalMinutes = minutes)) },
                        )
                    }
                }
            }

            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "夜间静默省电 (23:00–07:00)",
                subtitle = "夜间免唤醒，晨起后一次性增量补齐睡眠与心率",
                checked = settings.quietHoursEnabled,
                onCheckedChange = { onUpdatePolicy(settings.copy(quietHoursEnabled = it)) },
            )
            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "低电量自动暂停",
                subtitle = "低电量时暂缓同步，优先保障续航",
                checked = settings.requireBatteryNotLow,
                onCheckedChange = { onUpdatePolicy(settings.copy(requireBatteryNotLow = it)) },
            )
            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "仅 Wi-Fi 下同步",
                subtitle = "避免唤醒 4G/5G 基带射频，进一步降功耗",
                checked = settings.wifiOnly,
                onCheckedChange = { onUpdatePolicy(settings.copy(wifiOnly = it)) },
            )
            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "仅充电时自动同步",
                subtitle = "极致零掉电模式（日常可随时手动触发）",
                checked = settings.requireCharging,
                onCheckedChange = { onUpdatePolicy(settings.copy(requireCharging = it)) },
            )
            ColorOsInsetDivider()
            ColorOsSwitchRow(
                title = "GZIP 压缩传输",
                subtitle = "原始 JSON 压缩约 80%~90%，缩短射频开启时间",
                checked = settings.gzipEnabled,
                onCheckedChange = { onUpdatePolicy(settings.copy(gzipEnabled = it)) },
            )
            ColorOsInsetDivider()

            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "首次同步回溯范围",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    lookbackOptions.forEach { (days, label) ->
                        ColorOsSelectablePill(
                            text = label,
                            selected = settings.initialLookbackDays == days,
                            onClick = { onUpdatePolicy(settings.copy(initialLookbackDays = days)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorOsCategoriesCard(
    enabledCategories: Set<String>,
    onToggleCategory: (HealthCategory, Boolean) -> Unit,
) {
    ColorOsCard {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            HealthCategory.entries.forEachIndexed { index, category ->
                ColorOsSwitchRow(
                    title = category.displayName,
                    subtitle = category.subtitle,
                    checked = category.name in enabledCategories,
                    onCheckedChange = { onToggleCategory(category, it) },
                )
                if (index < HealthCategory.entries.lastIndex) {
                    ColorOsInsetDivider()
                }
            }
        }
    }
}

@Composable
private fun ColorOsLogsCard(logs: List<String>) {
    val palette = LocalColorOsPalette.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    ColorOsCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = logs.size > 4) { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近运行记录（${logs.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                if (logs.size > 4) {
                    Text(
                        text = if (expanded) "收起" else "展开全部",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.brandBlue,
                    )
                }
            }

            if (logs.isEmpty()) {
                Text(
                    text = "暂无同步记录，配置完成后可点击上方「立即增量同步」测试",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                )
            } else {
                val visible = if (expanded) logs.take(20) else logs.take(4)
                visible.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}

// ---------- ColorOS Reusable Primitives ----------

@Composable
private fun ColorOsSectionTitle(title: String) {
    val palette = LocalColorOsPalette.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
        color = palette.textTertiary,
        modifier = Modifier.padding(start = 10.dp, top = 4.dp),
    )
}

@Composable
private fun ColorOsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBackground,
        border = BorderStroke(0.6.dp, palette.cardBorder),
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
private fun ColorOsInsetDivider() {
    val palette = LocalColorOsPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        thickness = 0.6.dp,
        color = palette.hairlineDivider,
    )
}

@Composable
private fun ColorOsIconBadge(icon: ImageVector, tint: Color, bg: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ColorOsStatusRow(label: String, value: String, ok: Boolean) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
        )
        Surface(
            shape = CircleShape,
            color = if (ok) palette.statusSuccessSoft else palette.statusWarningSoft,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (ok) palette.statusSuccess else palette.statusWarning,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ColorOsNavigationRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ColorOsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.brandBlue,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = palette.pillNeutralBg,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun ColorOsSelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.brandBlue else palette.pillNeutralBg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else palette.textSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ColorOsPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalColorOsPalette.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.brandBlue,
            contentColor = Color.White,
        ),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = modifier,
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ColorOsSecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val palette = LocalColorOsPalette.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.pillNeutralBg,
            contentColor = palette.textPrimary,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = modifier,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ColorOsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isSecret: Boolean = false,
    secretVisible: Boolean = false,
    onToggleSecret: (() -> Unit)? = null,
) {
    val palette = LocalColorOsPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isSecret && !secretVisible) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        trailingIcon = if (isSecret && onToggleSecret != null) {
            {
                IconButton(onClick = onToggleSecret) {
                    Icon(
                        imageVector = if (secretVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "切换显示",
                        tint = palette.textSecondary,
                    )
                }
            }
        } else {
            null
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = palette.canvasBackground,
            unfocusedContainerColor = palette.canvasBackground,
            focusedBorderColor = palette.brandBlue,
            unfocusedBorderColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
