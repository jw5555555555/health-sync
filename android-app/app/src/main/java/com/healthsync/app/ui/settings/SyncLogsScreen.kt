package com.healthsync.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsDangerPillButton
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.formatShortDateTime

@Composable
fun SyncLogsScreen(
    settings: SyncSettings,
    isSyncing: Boolean,
    onManualSync: (forceFullResync: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val clipboard = LocalClipboardManager.current
    var showFullResyncConfirm by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "同步日志与维护",
            onBack = onBack,
            trailing = if (settings.recentLogs.isNotEmpty()) {
                {
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(settings.recentLogs.joinToString("\n")))
                            onShowMessage("已复制 ${settings.recentLogs.size} 条同步日志")
                        },
                        shape = CircleShape,
                        color = palette.cardBackground,
                        border = BorderStroke(0.6.dp, palette.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = palette.brandBlue,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "复制日志",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.brandBlue,
                            )
                        }
                    }
                }
            } else null,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("维护操作")
            ColorOsCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "最近状态：${settings.lastSyncStatus}（${formatShortDateTime(settings.lastSyncTimeMs)}）",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = settings.lastSyncMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )

                    Button(
                        onClick = { onManualSync(false) },
                        enabled = !isSyncing,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.brandBlue,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth(),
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

                    ColorOsDangerPillButton(
                        text = "重拉历史数据（全量重同步）",
                        icon = Icons.Rounded.Refresh,
                        enabled = !isSyncing,
                        onClick = { showFullResyncConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            ColorOsSectionTitle("最近运行记录（${settings.recentLogs.size}）")
            ColorOsCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (settings.recentLogs.isEmpty()) {
                        Text(
                            text = "暂无同步记录，配置好服务器与权限后点击上方「立即增量同步」即可查看诊断日志。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    } else {
                        settings.recentLogs.forEach { line ->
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

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showFullResyncConfirm) {
        AlertDialog(
            onDismissRequest = { showFullResyncConfirm = false },
            title = { Text("确认全量重拉历史？") },
            text = {
                Text(
                    "将清空本地增量游标（ChangesToken），并按回溯范围（近 ${settings.initialLookbackDays} 天）重新拉取全部 Health Connect 记录。服务端会幂等去重，但本次同步耗时与耗电会明显增加。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showFullResyncConfirm = false
                    onManualSync(true)
                }) {
                    Text("确认重拉", color = palette.statusDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullResyncConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }
}
