package com.healthsync.app.ui.settings

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.healthsync.app.BuildConfig
import com.healthsync.app.data.HydrationState
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsSettingsEntryRow
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.formatIntervalLabel
import com.healthsync.app.ui.navigation.SettingsSubPage

@Composable
fun SettingsOverviewScreen(
    settings: SyncSettings,
    hydrationState: HydrationState,
    permStatus: PermissionStatusUi,
    onNavigate: (SettingsSubPage) -> Unit,
    onCopyDeviceId: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val clipboard = LocalClipboardManager.current

    val serverMissing = settings.serverUrl.isBlank()
    val serverSummary = if (serverMissing) {
        "未配置"
    } else {
        runCatching { Uri.parse(settings.serverUrl).host }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: settings.serverUrl.removePrefix("https://").removePrefix("http://").take(22)
    }

    val policySummary = if (!settings.autoSyncEnabled) {
        "仅手动"
    } else {
        buildString {
            append("每${formatIntervalLabel(settings.syncIntervalMinutes.toInt())}")
            if (settings.wifiOnly) append(" · Wi-Fi")
            else if (settings.quietHoursEnabled) append(" · 静默")
        }
    }

    val permWarning = permStatus.sdkAvailable && (
        permStatus.grantedTypeCount == 0 ||
            (permStatus.backgroundReadSupported && !permStatus.backgroundReadGranted)
        )
    val permSummary = if (!permStatus.sdkAvailable) {
        "未安装"
    } else {
        "${permStatus.grantedTypeCount}/${permStatus.totalEnabledTypeCount} 项"
    }

    val waterWarning = hydrationState.reminderEnabled && !permStatus.notificationPermissionGranted
    val waterSummary = if (hydrationState.reminderEnabled) {
        "${hydrationState.dailyGoalMl}ml · 每${formatIntervalLabel(hydrationState.reminderIntervalMinutes)}"
    } else {
        "${hydrationState.dailyGoalMl}ml · 提醒关"
    }

    val batteryWarning = !permStatus.ignoringBatteryOptimizations
    val batterySummary = if (permStatus.ignoringBatteryOptimizations) "已放行" else "待配置"

    val logWarning = settings.lastSyncStatus.contains("失败") || settings.lastSyncStatus.contains("错误")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "设置",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("连接与同步")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ColorOsSettingsEntryRow(
                        icon = Icons.Rounded.CloudUpload,
                        iconTint = palette.brandBlue,
                        iconBg = palette.brandBlueSoft,
                        title = "同步服务器",
                        summary = serverSummary,
                        showWarning = serverMissing,
                        onClick = { onNavigate(SettingsSubPage.SERVER) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSettingsEntryRow(
                        icon = Icons.Rounded.Bolt,
                        iconTint = palette.waterCyan,
                        iconBg = palette.brandBlueSoft,
                        title = "节能与同步",
                        summary = policySummary,
                        showWarning = false,
                        onClick = { onNavigate(SettingsSubPage.SYNC_POLICY) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSettingsEntryRow(
                        icon = Icons.Rounded.Security,
                        iconTint = palette.statusSuccess,
                        iconBg = palette.statusSuccessSoft,
                        title = "权限与数据范围",
                        summary = permSummary,
                        showWarning = permWarning,
                        onClick = { onNavigate(SettingsSubPage.PERMISSIONS_DATA) },
                    )
                }
            }

            ColorOsSectionTitle("手表与饮水")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ColorOsSettingsEntryRow(
                        icon = Icons.Rounded.WaterDrop,
                        iconTint = palette.waterCyan,
                        iconBg = palette.brandBlueSoft,
                        title = "饮水与手表提醒",
                        summary = waterSummary,
                        showWarning = waterWarning,
                        onClick = { onNavigate(SettingsSubPage.WATER_REMINDER) },
                    )
                }
            }

            ColorOsSectionTitle("系统与诊断")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ColorOsSettingsEntryRow(
                        icon = Icons.Rounded.BatterySaver,
                        iconTint = palette.statusWarning,
                        iconBg = palette.statusWarningSoft,
                        title = if (permStatus.isOppoFamily) "ColorOS 后台保活" else "系统后台保活",
                        summary = batterySummary,
                        showWarning = batteryWarning,
                        onClick = { onNavigate(SettingsSubPage.OPPO_GUARD) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSettingsEntryRow(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        iconTint = palette.textSecondary,
                        iconBg = palette.pillNeutralBg,
                        title = "同步日志与维护",
                        summary = settings.lastSyncStatus,
                        showWarning = logWarning,
                        onClick = { onNavigate(SettingsSubPage.SYNC_LOGS) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            val shortId = settings.deviceId.take(8).ifBlank { "初始化中" }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = settings.deviceId.isNotBlank()) {
                        clipboard.setText(AnnotatedString(settings.deviceId))
                        onCopyDeviceId(settings.deviceId)
                    }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "HealthSync v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "设备 ID: $shortId...（点击复制完整 ID）",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = palette.textTertiary,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
