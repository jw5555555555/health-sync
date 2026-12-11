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
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthsync.app.health.HealthCategory
import com.healthsync.app.health.HealthDataCatalog
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.PermissionStatusUi
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsSecondaryPillButton
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsStatusRow
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.components.ColorOsSwitchRow

@Composable
fun PermissionsDataScreen(
    enabledCategories: Set<String>,
    permStatus: PermissionStatusUi,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onToggleCategory: (HealthCategory, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val categoryCounts = remember {
        HealthCategory.entries.associateWith { cat ->
            HealthDataCatalog.allSpecs.count { it.category == cat }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "权限与数据范围",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("Health Connect 授权状态")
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
                        Column {
                            Text(
                                text = "Health Connect 授权",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "更改下方数据分组后，可随时点一键补齐权限",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    ColorOsStatusRow("Health Connect 服务", permStatus.sdkStatusLabel, permStatus.sdkAvailable)
                    ColorOsInsetDivider()
                    ColorOsStatusRow(
                        "已授权数据类型",
                        "${permStatus.grantedTypeCount} / ${permStatus.totalEnabledTypeCount}",
                        permStatus.grantedTypeCount > 0 && permStatus.grantedTypeCount == permStatus.totalEnabledTypeCount,
                    )
                    ColorOsInsetDivider()
                    ColorOsStatusRow(
                        "后台自动读取",
                        when {
                            !permStatus.backgroundReadSupported -> "系统不支持"
                            permStatus.backgroundReadGranted -> "已开启"
                            else -> "未开启"
                        },
                        permStatus.backgroundReadGranted,
                    )
                    ColorOsInsetDivider()
                    ColorOsStatusRow(
                        "30天前历史数据",
                        when {
                            !permStatus.historyReadSupported -> "系统不支持"
                            permStatus.historyReadGranted -> "已开启"
                            else -> "仅近30天"
                        },
                        permStatus.historyReadGranted,
                    )
                    ColorOsInsetDivider()
                    ColorOsStatusRow(
                        "饮水写入（快捷记水）",
                        if (permStatus.writeHydrationGranted) "已开启" else "未开启",
                        permStatus.writeHydrationGranted,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ColorOsPrimaryPillButton(
                            text = "一键申请权限",
                            enabled = permStatus.sdkAvailable,
                            onClick = onRequestPermissions,
                            modifier = Modifier.weight(1.2f),
                        )
                        ColorOsSecondaryPillButton(
                            text = "系统设置",
                            onClick = onOpenHealthConnectSettings,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                }
            }

            ColorOsSectionTitle("同步数据类型分组（共 ${HealthDataCatalog.allSpecs.size} 项）")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    HealthCategory.entries.forEachIndexed { index, category ->
                        val count = categoryCounts[category] ?: 0
                        ColorOsSwitchRow(
                            title = "${category.displayName}（${count}项）",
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

            Spacer(Modifier.height(20.dp))
        }
    }
}
