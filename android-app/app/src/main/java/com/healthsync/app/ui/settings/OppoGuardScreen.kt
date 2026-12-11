package com.healthsync.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.components.ColorOsNavigationRow
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsStatusRow
import com.healthsync.app.ui.components.ColorOsSubPageTopBar

@Composable
fun OppoGuardScreen(
    permStatus: PermissionStatusUi,
    onRequestIgnoreBatteryOpt: () -> Unit,
    onOpenOppoAutoStart: () -> Unit,
    onOpenOppoBattery: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val pageTitle = if (permStatus.isOppoFamily) "ColorOS 后台保活" else "系统后台保活"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = pageTitle,
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("低功耗运行原理")
            ColorOsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ColorOsIconBadge(
                        icon = Icons.Rounded.BatterySaver,
                        tint = palette.statusWarning,
                        bg = palette.statusWarningSoft,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "无常驻服务 · 零变动不联网",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "应用仅依赖系统 WorkManager 弹性合并唤醒与 5 分钟省电窗口，放行白名单可避免定时增量任务被 ColorOS 冻结。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            ColorOsSectionTitle("系统保活配置")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    ColorOsStatusRow(
                        label = "忽略系统电池优化",
                        value = if (permStatus.ignoringBatteryOptimizations) "已放行" else "待配置",
                        ok = permStatus.ignoringBatteryOptimizations,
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
                        onClick = { if (permStatus.isOppoFamily) onOpenOppoBattery() else onOpenAppDetails() },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
