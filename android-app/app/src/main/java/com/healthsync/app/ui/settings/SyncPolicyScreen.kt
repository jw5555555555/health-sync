package com.healthsync.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsSelectablePill
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.components.ColorOsSwitchRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncPolicyScreen(
    settings: SyncSettings,
    onUpdatePolicy: (SyncSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val intervalOptions = listOf(15L to "15分钟", 30L to "30分钟", 60L to "1小时", 120L to "2小时", 360L to "6小时")
    val lookbackOptions = listOf(7 to "7天", 30 to "30天", 90 to "90天", 365 to "365天")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "节能与同步策略",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("后台调度")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ColorOsSwitchRow(
                        title = "后台定时增量同步",
                        subtitle = "WorkManager 弹性合并唤醒，无变更时不联网",
                        checked = settings.autoSyncEnabled,
                        onCheckedChange = { onUpdatePolicy(settings.copy(autoSyncEnabled = it)) },
                    )
                    ColorOsInsetDivider()
                    Column(
                        modifier = Modifier
                            .alpha(if (settings.autoSyncEnabled) 1f else 0.45f)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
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
                                    enabled = settings.autoSyncEnabled,
                                    onClick = { onUpdatePolicy(settings.copy(syncIntervalMinutes = minutes)) },
                                )
                            }
                        }
                    }
                }
            }

            ColorOsSectionTitle("省电约束")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ColorOsSwitchRow(
                        title = "夜间静默省电 (23:00–07:00)",
                        subtitle = "夜间免唤醒，晨起后一次性增量补齐睡眠与心率",
                        checked = settings.quietHoursEnabled,
                        enabled = settings.autoSyncEnabled,
                        onCheckedChange = { onUpdatePolicy(settings.copy(quietHoursEnabled = it)) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSwitchRow(
                        title = "低电量自动暂停",
                        subtitle = "低电量时暂缓同步，优先保障续航",
                        checked = settings.requireBatteryNotLow,
                        enabled = settings.autoSyncEnabled,
                        onCheckedChange = { onUpdatePolicy(settings.copy(requireBatteryNotLow = it)) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSwitchRow(
                        title = "仅 Wi-Fi 下同步",
                        subtitle = "避免唤醒 4G/5G 基带射频，进一步降功耗",
                        checked = settings.wifiOnly,
                        enabled = settings.autoSyncEnabled,
                        onCheckedChange = { onUpdatePolicy(settings.copy(wifiOnly = it)) },
                    )
                    ColorOsInsetDivider()
                    ColorOsSwitchRow(
                        title = "仅充电时自动同步",
                        subtitle = "极致零掉电模式（日常可随时手动触发）",
                        checked = settings.requireCharging,
                        enabled = settings.autoSyncEnabled,
                        onCheckedChange = { onUpdatePolicy(settings.copy(requireCharging = it)) },
                    )
                }
            }

            ColorOsSectionTitle("传输与历史回溯")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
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
                            text = "首次同步 / 重拉历史回溯范围",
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

            Spacer(Modifier.height(20.dp))
        }
    }
}
