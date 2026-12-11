package com.healthsync.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthsync.app.ui.LocalColorOsPalette

enum class MainTab {
    HOME,
    WORKOUT,
}

enum class SettingsSubPage {
    OVERVIEW,
    SERVER,
    SYNC_POLICY,
    PERMISSIONS_DATA,
    WATER_REMINDER,
    OPPO_GUARD,
    SYNC_LOGS,
}

@Composable
fun ColorOsBottomNavBar(
    selectedTab: MainTab,
    hasActiveWorkout: Boolean,
    onSelect: (MainTab) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Surface(
        color = palette.cardBackground,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(thickness = 0.6.dp, color = palette.cardBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorOsNavTabItem(
                    title = "今日",
                    icon = Icons.Rounded.WaterDrop,
                    selected = selectedTab == MainTab.HOME,
                    showBadgeDot = false,
                    onClick = { onSelect(MainTab.HOME) },
                    modifier = Modifier.weight(1f),
                )
                ColorOsNavTabItem(
                    title = "锻炼",
                    icon = Icons.Rounded.FitnessCenter,
                    selected = selectedTab == MainTab.WORKOUT,
                    showBadgeDot = hasActiveWorkout,
                    onClick = { onSelect(MainTab.WORKOUT) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ColorOsNavTabItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    showBadgeDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val contentColor = if (selected) palette.brandBlue else palette.textSecondary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.brandBlueSoft.copy(alpha = 0.72f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(palette.statusSuccess)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
        )
    }
}
