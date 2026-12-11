package com.healthsync.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.healthsync.app.ui.HealthSyncTheme
import com.healthsync.app.ui.HydrationActions
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.SyncActions
import com.healthsync.app.ui.WorkoutActions
import com.healthsync.app.ui.home.HomeScreen
import com.healthsync.app.ui.navigation.ColorOsBottomNavBar
import com.healthsync.app.ui.navigation.MainTab
import com.healthsync.app.ui.navigation.SettingsSubPage
import com.healthsync.app.ui.settings.OppoGuardScreen
import com.healthsync.app.ui.settings.PermissionsDataScreen
import com.healthsync.app.ui.settings.ServerConfigScreen
import com.healthsync.app.ui.settings.SettingsOverviewScreen
import com.healthsync.app.ui.settings.SyncLogsScreen
import com.healthsync.app.ui.settings.SyncPolicyScreen
import com.healthsync.app.ui.settings.WaterReminderSettingsScreen
import com.healthsync.app.ui.workout.WorkoutHistoryScreen
import com.healthsync.app.ui.workout.WorkoutScreen
import com.healthsync.app.widget.HydrationWidgetProvider
import com.healthsync.app.worker.SyncScheduler
import kotlinx.coroutines.launch

private sealed interface RootRoute {
    val depth: Int

    data object Main : RootRoute {
        override val depth: Int = 0
    }

    data object WorkoutHistory : RootRoute {
        override val depth: Int = 1
    }

    data class Settings(val page: SettingsSubPage, override val depth: Int) : RootRoute
}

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
            app.settingsRepository.ensureDeviceId()
            val current = app.settingsRepository.getSettings()
            SyncScheduler.applySchedule(applicationContext, current)
            val hydration = app.hydrationRepository.getState()
            if (hydration.reminderEnabled) {
                HydrationReminderManager.applySchedule(applicationContext, hydration)
            }
        }

        setContent {
            HealthSyncTheme {
                HealthSyncRoot()
            }
        }
    }

    @Composable
    private fun HealthSyncRoot() {
        val palette = LocalColorOsPalette.current
        val settings by app.settingsRepository.settingsFlow.collectAsState(initial = SyncSettings())
        val hydrationState by app.hydrationRepository.stateFlow.collectAsState(initial = HydrationState())
        val workoutState by app.workoutRepository.stateFlow.collectAsState(initial = WorkoutStoreState())
        val permStatus by permissionStatusState
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var settingsBackStack by remember { mutableStateOf<List<SettingsSubPage>>(emptyList()) }
        var showWorkoutHistory by rememberSaveable { mutableStateOf(false) }

        var isSyncing by remember { mutableStateOf(false) }
        var isTesting by remember { mutableStateOf(false) }

        val homeScrollState = rememberScrollState()
        val workoutIdleScrollState = rememberScrollState()

        LaunchedEffect(settings.enabledCategories) {
            refreshPermissionStatus(settings.enabledCategories)
        }

        val currentRoute: RootRoute = when {
            settingsBackStack.isNotEmpty() -> RootRoute.Settings(
                page = settingsBackStack.last(),
                depth = settingsBackStack.size,
            )
            showWorkoutHistory -> RootRoute.WorkoutHistory
            else -> RootRoute.Main
        }

        val popBack: () -> Unit = {
            if (settingsBackStack.isNotEmpty()) {
                settingsBackStack = settingsBackStack.dropLast(1)
            } else if (showWorkoutHistory) {
                showWorkoutHistory = false
            }
        }

        BackHandler(enabled = currentRoute != RootRoute.Main, onBack = popBack)

        val showSnackbar: (String) -> Unit = { msg ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }

        val hydrationActions = remember {
            HydrationActions(
                onLogWater = { ml ->
                    scope.launch {
                        val res = app.hydrationManager.logWater(ml)
                        val suffix = if (res.writtenToHealthConnect) "已写入 HC" else "已暂存本地"
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result = snackbarHostState.showSnackbar(
                            message = "已记 +${ml}ml（今日 ${res.todayTotalMl}ml · $suffix）",
                            actionLabel = "撤回",
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            val removed = app.hydrationManager.undoLastToday()
                            if (removed != null) {
                                snackbarHostState.showSnackbar("已撤回 ${removed.volumeMl}ml")
                            }
                        }
                    }
                },
                onUndoWater = {
                    scope.launch {
                        val removed = app.hydrationManager.undoLastToday()
                        if (removed != null) {
                            showSnackbar("已撤回 ${removed.volumeMl}ml")
                        } else {
                            showSnackbar("今日暂无可撤回的饮水记录")
                        }
                    }
                },
                onDeleteEntry = { entryId ->
                    scope.launch {
                        val removed = app.hydrationManager.deleteEntry(entryId)
                        if (removed != null) {
                            showSnackbar("已删除 ${removed.volumeMl}ml 饮水记录")
                        }
                    }
                },
                onUpdateGoal = { goalMl ->
                    scope.launch {
                        app.hydrationManager.updateDailyGoal(goalMl)
                        showSnackbar("每日饮水目标已更新为 ${goalMl}ml")
                    }
                },
                onPinWidget = {
                    val launched = HydrationWidgetProvider.requestPinWidget(this@MainActivity)
                    if (!launched) {
                        showSnackbar("请在 OPPO 桌面双指捏合 → 添加卡片/小组件 → 搜索「HealthSync」添加")
                    }
                },
                onUpdateReminder = { enabled, intervalMin, startHour, endHour, skipWhenGoalMet ->
                    if (enabled && !HydrationReminderManager.hasNotificationPermission(this@MainActivity)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pendingEnableReminderAfterNotifPerm = true
                            requestNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            OppoColorOsHelper.openNotificationChannelSettings(this@MainActivity)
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
                        showSnackbar(hint)
                    }
                },
                onSendTestNotification = {
                    if (!HydrationReminderManager.hasNotificationPermission(this@MainActivity)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            OppoColorOsHelper.openNotificationChannelSettings(this@MainActivity)
                        }
                        showSnackbar("请先允许通知权限后再测试推送")
                    } else {
                        scope.launch {
                            val st = app.hydrationRepository.getState()
                            val sent = HydrationReminderManager.showReminderNotification(
                                applicationContext,
                                st,
                                isTest = true,
                            )
                            showSnackbar(
                                if (sent) "已发送测试推送，请在通知栏或 OPPO Watch S 上点击 +250ml 体验"
                                else "推送发送失败，请检查系统通知权限"
                            )
                        }
                    }
                },
                onOpenNotificationSettings = {
                    OppoColorOsHelper.openNotificationChannelSettings(this@MainActivity)
                },
            )
        }

        val syncActions = remember(settings.enabledCategories) {
            SyncActions(
                onSaveServerConfig = { url, token ->
                    scope.launch {
                        app.settingsRepository.updateServerConfig(url, token)
                        val updated = app.settingsRepository.getSettings()
                        SyncScheduler.applySchedule(applicationContext, updated)
                        showSnackbar("服务器配置已保存")
                    }
                },
                onTestConnection = { url, token ->
                    scope.launch {
                        isTesting = true
                        val result = app.apiClient.testConnection(url, token)
                        isTesting = false
                        result.onSuccess { resp ->
                            showSnackbar("连接成功！服务端已有 ${resp.activeRecords} 条有效记录")
                        }.onFailure { err ->
                            showSnackbar("连接失败: ${err.message}")
                        }
                    }
                },
                onRequestPermissions = {
                    launchHealthConnectPermissionFlow(settings.enabledCategories)
                },
                onOpenHealthConnectSettings = {
                    OppoColorOsHelper.openHealthConnectSettings(this@MainActivity)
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
                        showSnackbar(msg)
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
                        showSnackbar("节能与同步策略已更新")
                    }
                },
                onToggleCategory = { category, enabled ->
                    scope.launch {
                        app.settingsRepository.toggleCategory(category, enabled)
                    }
                },
                onRequestIgnoreBatteryOpt = {
                    OppoColorOsHelper.requestIgnoreBatteryOptimizations(this@MainActivity)
                },
                onOpenOppoAutoStart = {
                    OppoColorOsHelper.openOppoAutoStartSettings(this@MainActivity)
                },
                onOpenOppoBattery = {
                    OppoColorOsHelper.openOppoBatteryManagement(this@MainActivity)
                },
                onOpenAppDetails = {
                    OppoColorOsHelper.openAppDetailsSettings(this@MainActivity)
                },
                onShowMessage = showSnackbar,
            )
        }

        val workoutActions = remember {
            WorkoutActions(
                onStartWorkout = { day ->
                    scope.launch {
                        app.workoutRepository.startWorkout(day)
                        showSnackbar("已开始：${day.fullTitle}")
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
                            showSnackbar(
                                "训练已保存（完成 ${saved.totalSetsCompleted} 组，容量 ${saved.totalVolumeKg.toInt()} kg），将在下次同步自动上传"
                            )
                        }
                    }
                },
                onDiscardWorkout = {
                    scope.launch {
                        app.workoutRepository.saveActiveDraft(null)
                        showSnackbar("已放弃本次未保存训练")
                    }
                },
                onUpdateMachineNote = { templateId, note ->
                    scope.launch {
                        app.workoutRepository.updateExerciseMachineNote(templateId, note)
                        showSnackbar("已记住器材档位：$note")
                    }
                },
                onDeleteHistory = { sessionId ->
                    scope.launch {
                        app.workoutRepository.deleteHistorySession(sessionId)
                        showSnackbar("已删除该条训练记录")
                    }
                },
            )
        }

        Scaffold(
            containerColor = palette.canvasBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (currentRoute == RootRoute.Main) {
                    ColorOsBottomNavBar(
                        selectedTab = selectedTab,
                        hasActiveWorkout = workoutState.activeDraft != null,
                        onSelect = { selectedTab = it },
                    )
                }
            },
        ) { innerPadding ->
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = {
                    val forward = targetState.depth >= initialState.depth
                    if (forward) {
                        (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 6 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(220)) { -it / 6 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(160)))
                    }
                },
                label = "root_navigation",
            ) { route ->
                when (route) {
                    RootRoute.Main -> {
                        val bottomMod = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                        Crossfade(
                            targetState = selectedTab,
                            animationSpec = tween(180),
                            label = "main_tab_crossfade",
                        ) { tab ->
                            when (tab) {
                                MainTab.HOME -> HomeScreen(
                                    settings = settings,
                                    hydrationState = hydrationState,
                                    workoutState = workoutState,
                                    permStatus = permStatus,
                                    isSyncing = isSyncing,
                                    scrollState = homeScrollState,
                                    hydrationActions = hydrationActions,
                                    syncActions = syncActions,
                                    onOpenSettings = { page ->
                                        settingsBackStack = listOf(page)
                                    },
                                    onJumpToWorkout = { selectedTab = MainTab.WORKOUT },
                                    modifier = bottomMod,
                                )
                                MainTab.WORKOUT -> WorkoutScreen(
                                    storeState = workoutState,
                                    idleScrollState = workoutIdleScrollState,
                                    workoutActions = workoutActions,
                                    onOpenHistory = { showWorkoutHistory = true },
                                    modifier = bottomMod,
                                )
                            }
                        }
                    }

                    RootRoute.WorkoutHistory -> WorkoutHistoryScreen(
                        history = workoutState.history,
                        onDelete = workoutActions.onDeleteHistory,
                        onBack = popBack,
                    )

                    is RootRoute.Settings -> when (route.page) {
                        SettingsSubPage.OVERVIEW -> SettingsOverviewScreen(
                            settings = settings,
                            hydrationState = hydrationState,
                            permStatus = permStatus,
                            onNavigate = { target ->
                                settingsBackStack = settingsBackStack + target
                            },
                            onCopyDeviceId = { showSnackbar("已复制设备 ID") },
                            onBack = popBack,
                        )
                        SettingsSubPage.SERVER -> ServerConfigScreen(
                            settings = settings,
                            isTestingConnection = isTesting,
                            onSaveServerConfig = syncActions.onSaveServerConfig,
                            onTestConnection = syncActions.onTestConnection,
                            onShowMessage = syncActions.onShowMessage,
                            onBack = popBack,
                        )
                        SettingsSubPage.SYNC_POLICY -> SyncPolicyScreen(
                            settings = settings,
                            onUpdatePolicy = syncActions.onUpdatePolicy,
                            onBack = popBack,
                        )
                        SettingsSubPage.PERMISSIONS_DATA -> PermissionsDataScreen(
                            enabledCategories = settings.enabledCategories,
                            permStatus = permStatus,
                            onRequestPermissions = syncActions.onRequestPermissions,
                            onOpenHealthConnectSettings = syncActions.onOpenHealthConnectSettings,
                            onToggleCategory = syncActions.onToggleCategory,
                            onBack = popBack,
                        )
                        SettingsSubPage.WATER_REMINDER -> WaterReminderSettingsScreen(
                            state = hydrationState,
                            notificationGranted = permStatus.notificationPermissionGranted,
                            hydrationActions = hydrationActions,
                            onBack = popBack,
                        )
                        SettingsSubPage.OPPO_GUARD -> OppoGuardScreen(
                            permStatus = permStatus,
                            onRequestIgnoreBatteryOpt = syncActions.onRequestIgnoreBatteryOpt,
                            onOpenOppoAutoStart = syncActions.onOpenOppoAutoStart,
                            onOpenOppoBattery = syncActions.onOpenOppoBattery,
                            onOpenAppDetails = syncActions.onOpenAppDetails,
                            onBack = popBack,
                        )
                        SettingsSubPage.SYNC_LOGS -> SyncLogsScreen(
                            settings = settings,
                            isSyncing = isSyncing,
                            onManualSync = syncActions.onManualSync,
                            onShowMessage = syncActions.onShowMessage,
                            onBack = popBack,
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
