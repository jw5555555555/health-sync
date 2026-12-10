package com.healthsync.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.lifecycle.lifecycleScope
import com.healthsync.app.data.HydrationState
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.data.WorkoutStoreState
import com.healthsync.app.health.HealthDataCatalog
import com.healthsync.app.health.HydrationManager
import com.healthsync.app.health.SyncOutcome
import com.healthsync.app.notification.HydrationReminderManager
import com.healthsync.app.system.OppoColorOsHelper
import com.healthsync.app.ui.HealthSyncScreen
import com.healthsync.app.ui.HealthSyncTheme
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.WorkoutScreen
import com.healthsync.app.widget.HydrationWidgetProvider
import com.healthsync.app.worker.SyncScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app: HealthSyncApp
        get() = application as HealthSyncApp

    private val permissionStatusState = mutableStateOf(PermissionStatusUi())

    private val requestPermissionsLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        refreshPermissionStatus()
    }

    private var pendingEnableReminderAfterNotifPerm = false

    private val requestNotificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshPermissionStatus()
        if (granted && pendingEnableReminderAfterNotifPerm) {
            pendingEnableReminderAfterNotifPerm = false
            lifecycleScope.launch {
                val st = app.hydrationRepository.getState()
                app.hydrationRepository.updateReminderSettings(
                    enabled = true,
                    intervalMinutes = st.reminderIntervalMinutes,
                    startHour = st.reminderStartHour,
                    endHour = st.reminderEndHour,
                    skipWhenGoalMet = st.skipReminderWhenGoalMet,
                )
                val updated = app.hydrationRepository.getState()
                HydrationReminderManager.applySchedule(applicationContext, updated)
            }
        } else {
            pendingEnableReminderAfterNotifPerm = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HydrationReminderManager.ensureNotificationChannel(applicationContext)

        lifecycleScope.launch {
            val current = app.settingsRepository.getSettings()
            SyncScheduler.applySchedule(applicationContext, current)
            val hydration = app.hydrationRepository.getState()
            if (hydration.reminderEnabled) {
                HydrationReminderManager.applySchedule(applicationContext, hydration)
            }
        }

        setContent {
            HealthSyncTheme {
                val palette = LocalColorOsPalette.current
                val settings by app.settingsRepository.settingsFlow.collectAsState(initial = SyncSettings())
                val hydrationState by app.hydrationRepository.stateFlow.collectAsState(initial = HydrationState())
                val workoutState by app.workoutRepository.stateFlow.collectAsState(initial = WorkoutStoreState())
                val permStatus by permissionStatusState
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                var isSyncing by remember { mutableStateOf(false) }
                var isTesting by remember { mutableStateOf(false) }

                LaunchedEffect(settings.enabledCategories) {
                    refreshPermissionStatus(settings.enabledCategories)
                }

                Scaffold(
                    containerColor = palette.canvasBackground,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        ColorOsBottomNavBar(
                            selectedIndex = selectedTab,
                            hasActiveWorkout = workoutState.activeDraft != null,
                            onSelect = { selectedTab = it },
                        )
                    },
                ) { innerPadding ->
                    if (selectedTab == 0) {
                        HealthSyncScreen(
                            settings = settings,
                            hydrationState = hydrationState,
                            permStatus = permStatus,
                            isSyncing = isSyncing,
                            isTestingConnection = isTesting,
                            onLogWater = { ml ->
                                scope.launch {
                                    val res = app.hydrationManager.logWater(ml)
                                    val suffix = if (res.writtenToHealthConnect) {
                                        "已写入 Health Connect"
                                    } else {
                                        "已暂存本地（同步时将自动上传）"
                                    }
                                    snackbarHostState.showSnackbar("已记录 +${ml}ml（今日 ${res.todayTotalMl}ml，$suffix）")
                                }
                            },
                            onUndoWater = {
                                scope.launch {
                                    val removed = app.hydrationManager.undoLastToday()
                                    if (removed != null) {
                                        snackbarHostState.showSnackbar("已撤回 ${removed.volumeMl}ml")
                                    } else {
                                        snackbarHostState.showSnackbar("今日暂无可撤回的饮水记录")
                                    }
                                }
                            },
                            onDeleteWaterEntry = { entryId ->
                                scope.launch {
                                    val removed = app.hydrationManager.deleteEntry(entryId)
                                    if (removed != null) {
                                        snackbarHostState.showSnackbar("已删除 ${removed.volumeMl}ml 饮水记录")
                                    }
                                }
                            },
                            onUpdateWaterGoal = { goalMl ->
                                scope.launch {
                                    app.hydrationManager.updateDailyGoal(goalMl)
                                    snackbarHostState.showSnackbar("每日饮水目标已更新为 ${goalMl}ml")
                                }
                            },
                            onPinWaterWidget = {
                                val launched = HydrationWidgetProvider.requestPinWidget(this)
                                if (!launched) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "请在 OPPO 桌面双指捏合 → 添加卡片/小组件 → 搜索「HealthSync」添加"
                                        )
                                    }
                                }
                            },
                            onUpdateWaterReminder = { enabled, intervalMin, startHour, endHour, skipWhenGoalMet ->
                                if (enabled && !HydrationReminderManager.hasNotificationPermission(this)) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        pendingEnableReminderAfterNotifPerm = true
                                        requestNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        OppoColorOsHelper.openNotificationChannelSettings(this)
                                    }
                                }
                                scope.launch {
                                    app.hydrationRepository.updateReminderSettings(
                                        enabled = enabled,
                                        intervalMinutes = intervalMin,
                                        startHour = startHour,
                                        endHour = endHour,
                                        skipWhenGoalMet = skipWhenGoalMet,
                                    )
                                    val updated = app.hydrationRepository.getState()
                                    HydrationReminderManager.applySchedule(applicationContext, updated)
                                    val hint = if (enabled) {
                                        "定时喝水提醒已开启（每 ${intervalMin} 分钟，${startHour}:00–${endHour}:00）"
                                    } else {
                                        "定时喝水提醒已关闭"
                                    }
                                    snackbarHostState.showSnackbar(hint)
                                }
                            },
                            onSendTestWaterNotification = {
                                if (!HydrationReminderManager.hasNotificationPermission(this)) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        requestNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        OppoColorOsHelper.openNotificationChannelSettings(this)
                                    }
                                    scope.launch {
                                        snackbarHostState.showSnackbar("请先允许通知权限后再测试推送")
                                    }
                                } else {
                                    scope.launch {
                                        val st = app.hydrationRepository.getState()
                                        val sent = HydrationReminderManager.showReminderNotification(
                                            applicationContext,
                                            st,
                                            isTest = true,
                                        )
                                        snackbarHostState.showSnackbar(
                                            if (sent) "已发送测试推送，请在通知栏或 OPPO Watch S 上点击 +250ml 体验"
                                            else "推送发送失败，请检查系统通知权限"
                                        )
                                    }
                                }
                            },
                            onOpenNotificationSettings = {
                                OppoColorOsHelper.openNotificationChannelSettings(this)
                            },
                            onSaveServerConfig = { url, token ->
                                scope.launch {
                                    app.settingsRepository.updateServerConfig(url, token)
                                    val updated = app.settingsRepository.getSettings()
                                    SyncScheduler.applySchedule(applicationContext, updated)
                                    snackbarHostState.showSnackbar("服务器配置已保存")
                                }
                            },
                            onTestConnection = { url, token ->
                                scope.launch {
                                    isTesting = true
                                    val result = app.apiClient.testConnection(url, token)
                                    isTesting = false
                                    result.onSuccess { resp ->
                                        snackbarHostState.showSnackbar(
                                            "连接成功！服务端已有 ${resp.activeRecords} 条有效记录"
                                        )
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("连接失败: ${err.message}")
                                    }
                                }
                            },
                            onRequestPermissions = {
                                launchHealthConnectPermissionFlow(settings.enabledCategories)
                            },
                            onOpenHealthConnectSettings = {
                                OppoColorOsHelper.openHealthConnectSettings(this)
                            },
                            onManualSync = { forceFull ->
                                scope.launch {
                                    isSyncing = true
                                    val outcome = app.syncEngine.runSync(
                                        isBackground = false,
                                        forceFullResync = forceFull,
                                    )
                                    isSyncing = false
                                    val msg = when (outcome) {
                                        is SyncOutcome.Success -> outcome.message
                                        is SyncOutcome.Skipped -> outcome.reason
                                        is SyncOutcome.RetryableError -> outcome.reason
                                        is SyncOutcome.PermanentError -> outcome.reason
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                    refreshPermissionStatus(settings.enabledCategories)
                                }
                            },
                            onUpdatePolicy = { updated ->
                                scope.launch {
                                    app.settingsRepository.updateSyncPolicy(
                                        autoSyncEnabled = updated.autoSyncEnabled,
                                        syncIntervalMinutes = updated.syncIntervalMinutes,
                                        wifiOnly = updated.wifiOnly,
                                        requireBatteryNotLow = updated.requireBatteryNotLow,
                                        requireCharging = updated.requireCharging,
                                        quietHoursEnabled = updated.quietHoursEnabled,
                                        quietStartHour = updated.quietStartHour,
                                        quietEndHour = updated.quietEndHour,
                                        gzipEnabled = updated.gzipEnabled,
                                        initialLookbackDays = updated.initialLookbackDays,
                                    )
                                    SyncScheduler.applySchedule(applicationContext, updated)
                                    snackbarHostState.showSnackbar("节能与同步策略已更新")
                                }
                            },
                            onToggleCategory = { category, enabled ->
                                scope.launch {
                                    app.settingsRepository.toggleCategory(category, enabled)
                                }
                            },
                            onRequestIgnoreBatteryOpt = {
                                OppoColorOsHelper.requestIgnoreBatteryOptimizations(this)
                            },
                            onOpenOppoAutoStart = {
                                OppoColorOsHelper.openOppoAutoStartSettings(this)
                            },
                            onOpenOppoBattery = {
                                OppoColorOsHelper.openOppoBatteryManagement(this)
                            },
                            onOpenAppDetails = {
                                OppoColorOsHelper.openAppDetailsSettings(this)
                            },
                            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                        )
                    } else {
                        WorkoutScreen(
                            storeState = workoutState,
                            onStartWorkout = { day ->
                                scope.launch {
                                    app.workoutRepository.startWorkout(day)
                                    snackbarHostState.showSnackbar("已开始：${day.fullTitle}")
                                }
                            },
                            onUpdateDraft = { draft ->
                                scope.launch {
                                    app.workoutRepository.saveActiveDraft(draft)
                                }
                            },
                            onFinishWorkout = { notes ->
                                scope.launch {
                                    val saved = app.workoutRepository.finishActiveWorkout(notes)
                                    if (saved != null) {
                                        snackbarHostState.showSnackbar(
                                            "训练已保存（完成 ${saved.totalSetsCompleted} 组，容量 ${saved.totalVolumeKg.toInt()} kg），将在下次同步自动上传"
                                        )
                                    }
                                }
                            },
                            onDiscardWorkout = {
                                scope.launch {
                                    app.workoutRepository.saveActiveDraft(null)
                                    snackbarHostState.showSnackbar("已放弃本次未保存训练")
                                }
                            },
                            onUpdateMachineNote = { templateId, note ->
                                scope.launch {
                                    app.workoutRepository.updateExerciseMachineNote(templateId, note)
                                    snackbarHostState.showSnackbar("已记住器材档位：$note")
                                }
                            },
                            onDeleteHistory = { sessionId ->
                                scope.launch {
                                    app.workoutRepository.deleteHistorySession(sessionId)
                                    snackbarHostState.showSnackbar("已删除该条训练记录")
                                }
                            },
                            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        lifecycleScope.launch {
            app.hydrationManager.flushPendingToHealthConnect()
            app.hydrationManager.refreshExternalTodayFromHealthConnect()
        }
    }

    private fun launchHealthConnectPermissionFlow(enabledCategories: Set<String>) {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            OppoColorOsHelper.openHealthConnectSettings(this)
            return
        }
        val client = HealthConnectClient.getOrCreate(this)
        val perms = HealthDataCatalog.buildRequestPermissions(
            enabledCategoryNames = enabledCategories,
            client = client,
            includeBackgroundAndHistory = true,
        )
        if (perms.isNotEmpty()) {
            requestPermissionsLauncher.launch(perms)
        }
    }

    private fun refreshPermissionStatus(overrideCategories: Set<String>? = null) {
        lifecycleScope.launch {
            val categories = overrideCategories ?: app.settingsRepository.getSettings().enabledCategories
            val sdkStatus = HealthConnectClient.getSdkStatus(this@MainActivity)
            val sdkAvailable = sdkStatus == HealthConnectClient.SDK_AVAILABLE
            val sdkLabel = when (sdkStatus) {
                HealthConnectClient.SDK_AVAILABLE -> "可用"
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "需更新 Health Connect"
                else -> "当前系统未安装"
            }

            val ignoringBattery = OppoColorOsHelper.isIgnoringBatteryOptimizations(this@MainActivity)
            val notifGranted = HydrationReminderManager.hasNotificationPermission(this@MainActivity)
            val isOppo = OppoColorOsHelper.isOppoFamilyDevice()

            if (!sdkAvailable) {
                permissionStatusState.value = PermissionStatusUi(
                    sdkAvailable = false,
                    sdkStatusLabel = sdkLabel,
                    notificationPermissionGranted = notifGranted,
                    ignoringBatteryOptimizations = ignoringBattery,
                    isOppoFamily = isOppo,
                )
                return@launch
            }

            val client = HealthConnectClient.getOrCreate(this@MainActivity)
            val granted = runCatching { client.permissionController.getGrantedPermissions() }
                .getOrDefault(emptySet())
            val enabledSpecs = HealthDataCatalog.specsForCategories(categories, client)
            val grantedTypeCount = enabledSpecs.count { it.readPermission in granted }
            val bgSupported = HealthDataCatalog.isFeatureAvailable(
                client,
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND,
            )
            val historySupported = HealthDataCatalog.isFeatureAvailable(
                client,
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY,
            )

            permissionStatusState.value = PermissionStatusUi(
                sdkAvailable = true,
                sdkStatusLabel = sdkLabel,
                grantedTypeCount = grantedTypeCount,
                totalEnabledTypeCount = enabledSpecs.size,
                backgroundReadSupported = bgSupported,
                backgroundReadGranted = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted,
                historyReadSupported = historySupported,
                historyReadGranted = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted,
                writeHydrationGranted = HydrationManager.WRITE_HYDRATION_PERMISSION in granted,
                notificationPermissionGranted = notifGranted,
                ignoringBatteryOptimizations = ignoringBattery,
                isOppoFamily = isOppo,
            )
        }
    }
}

@Composable
private fun ColorOsBottomNavBar(
    selectedIndex: Int,
    hasActiveWorkout: Boolean,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        color = palette.cardBackground,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(thickness = 0.6.dp, color = palette.cardBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorOsNavTabItem(
                    title = "同步与饮水",
                    icon = Icons.Rounded.WaterDrop,
                    selected = selectedIndex == 0,
                    showBadgeDot = false,
                    onClick = { onSelect(0) },
                    modifier = Modifier.weight(1f),
                )
                ColorOsNavTabItem(
                    title = "健身锻炼",
                    icon = Icons.Rounded.FitnessCenter,
                    selected = selectedIndex == 1,
                    showBadgeDot = hasActiveWorkout,
                    onClick = { onSelect(1) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ColorOsNavTabItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    showBadgeDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val contentColor = if (selected) palette.brandBlue else palette.textSecondary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.brandBlueSoft.copy(alpha = 0.7f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(palette.statusSuccess)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
        )
    }
}
