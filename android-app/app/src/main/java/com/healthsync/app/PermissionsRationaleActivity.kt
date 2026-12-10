package com.healthsync.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.healthsync.app.ui.HealthSyncTheme
import com.healthsync.app.ui.LocalColorOsPalette

/**
 * Required by Health Connect to explain how health data permissions are used.
 * Styled in OPPO ColorOS Aquamorphic design language.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HealthSyncTheme {
                RationaleScreen(onClose = { finish() })
            }
        }
    }
}

@Composable
private fun RationaleScreen(onClose: () -> Unit) {
    val palette = LocalColorOsPalette.current
    Scaffold(
        containerColor = palette.canvasBackground,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "隐私与权限说明",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            Text(
                text = "HealthSync · 个人私有健康数据同步工具",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.cardBackground,
                border = BorderStroke(0.6.dp, palette.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "为什么需要这些 Health Connect 权限？",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "HealthSync 仅读取你明确授权的 Health Connect 原始健康数据（步数、心率、睡眠、血氧、体征、运动记录、身体测量、营养等），并以 GZIP 压缩批量同步到你自己在 App 内配置的私有服务器。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "• 数据归属：所有数据仅发送至你填写的服务器地址，不含任何广告、统计 SDK 或第三方云上传。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "• 后台访问权限：用于退到后台时通过 WorkManager 定期增量拉取变更（ChangesToken），无变动时不联网，兼顾实时与续航。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "• 历史数据权限：允许首次同步时回溯超过 30 天的历史记录；未授予时仅同步近 30 天及后续新增数据。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "• 饮水写入权限（WRITE_HYDRATION）：仅用于将你在 App 或桌面小组件中手动点击记录的喝水数据写入 Health Connect，不会修改其他任何健康数据。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onClose,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.brandBlue,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("我知道了", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
