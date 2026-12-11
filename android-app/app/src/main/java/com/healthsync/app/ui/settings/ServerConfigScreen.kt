package com.healthsync.app.ui.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.healthsync.app.data.SyncSettings
import com.healthsync.app.ui.LocalColorOsPalette
import com.healthsync.app.ui.components.ColorOsCard
import com.healthsync.app.ui.components.ColorOsIconBadge
import com.healthsync.app.ui.components.ColorOsPrimaryPillButton
import com.healthsync.app.ui.components.ColorOsSecondaryPillButton
import com.healthsync.app.ui.components.ColorOsSectionTitle
import com.healthsync.app.ui.components.ColorOsSubPageTopBar
import com.healthsync.app.ui.components.ColorOsTextField

@Composable
fun ServerConfigScreen(
    settings: SyncSettings,
    isTestingConnection: Boolean,
    onSaveServerConfig: (url: String, token: String) -> Unit,
    onTestConnection: (url: String, token: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val clipboard = LocalClipboardManager.current

    var serverUrlInput by rememberSaveable { mutableStateOf(settings.serverUrl) }
    var bearerTokenInput by rememberSaveable { mutableStateOf(settings.bearerToken) }
    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    var showUnsavedDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.serverUrl, settings.bearerToken) {
        if (!initialized && (settings.serverUrl.isNotEmpty() || settings.bearerToken.isNotEmpty())) {
            serverUrlInput = settings.serverUrl
            bearerTokenInput = settings.bearerToken
            initialized = true
        }
    }

    val hasUnsavedChanges = serverUrlInput.trim().trimEnd('/') != settings.serverUrl ||
        bearerTokenInput.trim() != settings.bearerToken

    val handleBack = {
        if (hasUnsavedChanges) {
            showUnsavedDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
            .navigationBarsPadding(),
    ) {
        ColorOsSubPageTopBar(
            title = "同步服务器",
            onBack = handleBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorOsSectionTitle("接收端点")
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

            ColorOsSectionTitle("设备标识")
            ColorOsCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "本机 Device ID（用于服务端幂等去重）",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = settings.deviceId.ifBlank { "将在首次同步时自动生成" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = palette.textPrimary,
                    )
                    if (settings.deviceId.isNotBlank()) {
                        ColorOsSecondaryPillButton(
                            text = "复制设备 ID",
                            icon = Icons.Rounded.ContentCopy,
                            onClick = {
                                clipboard.setText(AnnotatedString(settings.deviceId))
                                onShowMessage("已复制设备 ID")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("保存服务器更改？") },
            text = { Text("当前服务器地址或 Token 已修改但尚未保存。") },
            confirmButton = {
                TextButton(onClick = {
                    showUnsavedDialog = false
                    onSaveServerConfig(serverUrlInput, bearerTokenInput)
                    onBack()
                }) {
                    Text("保存并返回")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUnsavedDialog = false
                    onBack()
                }) {
                    Text("放弃修改", color = palette.statusDanger)
                }
            },
        )
    }
}
