package com.healthsync.app.ui

import com.healthsync.app.data.ActiveWorkoutDraft
import com.healthsync.app.data.HydrationState
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.data.WorkoutPlanDay
import com.healthsync.app.health.HealthCategory
import com.healthsync.app.ui.navigation.SettingsSubPage
import java.text.SimpleDateFormat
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

data class ConfigIssue(
    val shortLabel: String,
    val targetPage: SettingsSubPage,
)

fun computeConfigIssues(
    settings: SyncSettings,
    hydrationState: HydrationState,
    permStatus: PermissionStatusUi,
): List<ConfigIssue> {
    val issues = mutableListOf<ConfigIssue>()
    if (settings.serverUrl.isBlank()) {
        issues += ConfigIssue("服务器未配置", SettingsSubPage.SERVER)
    }
    if (permStatus.sdkAvailable && (permStatus.grantedTypeCount == 0 || (permStatus.backgroundReadSupported && !permStatus.backgroundReadGranted))) {
        issues += ConfigIssue("HC 权限待补齐", SettingsSubPage.PERMISSIONS_DATA)
    }
    if (!permStatus.ignoringBatteryOptimizations) {
        issues += ConfigIssue("电池优化待放行", SettingsSubPage.OPPO_GUARD)
    }
    if (hydrationState.reminderEnabled && !permStatus.notificationPermissionGranted) {
        issues += ConfigIssue("通知权限未开", SettingsSubPage.WATER_REMINDER)
    }
    return issues
}

class HydrationActions(
    val onLogWater: (ml: Int) -> Unit,
    val onUndoWater: () -> Unit,
    val onDeleteEntry: (entryId: String) -> Unit,
    val onUpdateGoal: (goalMl: Int) -> Unit,
    val onPinWidget: () -> Unit,
    val onUpdateReminder: (
        enabled: Boolean,
        intervalMin: Int,
        startHour: Int,
        endHour: Int,
        skipWhenGoalMet: Boolean,
    ) -> Unit,
    val onSendTestNotification: () -> Unit,
    val onOpenNotificationSettings: () -> Unit,
)

class SyncActions(
    val onSaveServerConfig: (url: String, token: String) -> Unit,
    val onTestConnection: (url: String, token: String) -> Unit,
    val onRequestPermissions: () -> Unit,
    val onOpenHealthConnectSettings: () -> Unit,
    val onManualSync: (forceFullResync: Boolean) -> Unit,
    val onUpdatePolicy: (SyncSettings) -> Unit,
    val onToggleCategory: (HealthCategory, Boolean) -> Unit,
    val onRequestIgnoreBatteryOpt: () -> Unit,
    val onOpenOppoAutoStart: () -> Unit,
    val onOpenOppoBattery: () -> Unit,
    val onOpenAppDetails: () -> Unit,
    val onShowMessage: (String) -> Unit,
)

class WorkoutActions(
    val onStartWorkout: (WorkoutPlanDay) -> Unit,
    val onUpdateDraft: (ActiveWorkoutDraft) -> Unit,
    val onFinishWorkout: (notes: String) -> Unit,
    val onDiscardWorkout: () -> Unit,
    val onUpdateMachineNote: (templateId: String, note: String) -> Unit,
    val onDeleteHistory: (sessionId: String) -> Unit,
)

fun formatWeight(kg: Double): String {
    return if (kg % 1.0 == 0.0) kg.toInt().toString() else String.format(Locale.US, "%.1f", kg)
}

fun formatDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatShortDateTime(epochMs: Long): String {
    if (epochMs <= 0L) return "尚未同步"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
}

fun formatIntervalLabel(minutes: Int): String = when {
    minutes < 60 -> "${minutes}分钟"
    minutes % 60 == 0 -> "${minutes / 60}小时"
    else -> "${minutes / 60}.${(minutes % 60) * 10 / 60}小时"
}
