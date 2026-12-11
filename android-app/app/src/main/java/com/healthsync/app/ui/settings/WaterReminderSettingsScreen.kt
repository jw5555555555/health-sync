package com.healthsync.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.HydrationState
import com.healthsync.app.ui.HydrationActions
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsInsetDivider
import com.healthsync.app.ui.components.ColorOsNavigationRow
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsSecondaryPillButton
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsSelectablePill
import com.healthsync.app.ui.components.ColorOsStatusRow
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.components.ColorOsSwitchRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaterReminderSettingsScreen(
    state: HydrationState,
    notificationGranted: Boolean,
    hydrationActions: HydrationActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val goalOptions = listOf(1500, 1800, 2000, 2500, 3000, 3500)
    val intervalOptions = listOf(45 to "45分钟", 60 to "1小时", 90 to "1.5小时", 120 to "2小时", 180 to "3小时")
    val windowOptions = listOf(
        Triple(8, 21, "08:00–21:00"),
        Triple(9, 22, "09:00–22:00"),
        Triple(9, 23, "09:00–23:00"),
        Triple(10, 22, "10:00–22:00"),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "饮水目标与手表提醒",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("日常目标与桌面组件")
            ColorOsCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "每日饮水目标（当前 ${state.dailyGoalMl} ml）",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            goalOptions.forEach { target ->
                                ColorOsSelectablePill(
                                    text = "${target}ml",
                                    selected = state.dailyGoalMl == target,
                                    onClick = { hydrationActions.onUpdateGoal(target) },
                                )
                            }
                        }
                    }

                    ColorOsInsetDivider()
                    ColorOsNavigationRow(
                        title = "添加 ColorOS 桌面饮水小组件",
                        subtitle = "零轮询零后台耗电，桌面一键 +150 / +250 / +500ml",
                        onClick = hydrationActions.onPinWidget,
                    )
                }
            }

            ColorOsSectionTitle("定时推送提醒")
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
                                    text = "定时喝水提醒",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "推送带 +150/+250/+500ml 快捷按钮",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = state.reminderEnabled,
                            onCheckedChange = { enabled ->
                                hydrationActions.onUpdateReminder(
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
                            value = "未开启（点击下方设置）",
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
                                        hydrationActions.onUpdateReminder(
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
                                        hydrationActions.onUpdateReminder(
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
                            hydrationActions.onUpdateReminder(
                                state.reminderEnabled,
                                state.reminderIntervalMinutes,
                                state.reminderStartHour,
                                state.reminderEndHour,
                                skip,
                            )
                        },
                    )
                }
            }

            ColorOsSectionTitle("OPPO Watch S 联动")
            ColorOsCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorOsIconBadge(
                            icon = Icons.Rounded.Watch,
                            tint = palette.waterCyan,
                            bg = palette.brandBlueSoft,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "手表抬腕一键记水",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                    }
                    Text(
                        text = "请在手机「健康 (HeyTap Health) → 设备 → 消息通知」中勾选 HealthSync，手表收到提醒后可直接点 +150ml / +250ml / +500ml 静默记水。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ColorOsPrimaryPillButton(
                            text = "测试手表推送",
                            onClick = hydrationActions.onSendTestNotification,
                            modifier = Modifier.weight(1.1f),
                        )
                        ColorOsSecondaryPillButton(
                            text = "通知渠道设置",
                            onClick = hydrationActions.onOpenNotificationSettings,
                            modifier = Modifier.weight(0.9f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
