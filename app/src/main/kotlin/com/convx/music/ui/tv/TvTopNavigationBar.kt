package com.convx.music.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class TvNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

/**
 * Fixed clean Spotify TV-style horizontal top navigation bar:
 * `FyPlayer` wordmark + `Home`, `Search`, `Library`, `Settings` + Server/Sync status button.
 */
@Composable
fun TvTopNavigationBar(
    selectedTab: TvNavTab,
    serverCount: Int,
    isSyncing: Boolean,
    palette: TvPalette,
    onSelectTab: (TvNavTab) -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(palette.background)
            .padding(horizontal = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FyBrandWordmark(
            color = palette.textPrimary,
            fySize = 28.sp,
            playerSize = 19.sp,
        )

        Spacer(Modifier.width(36.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvNavTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val pillBg = if (isSelected) palette.surfaceElevated else Color.Transparent
                val fg = if (isSelected) palette.textPrimary else palette.textSecondary

                Row(
                    modifier = Modifier
                        .background(pillBg, RoundedCornerShape(999.dp))
                        .tvFocusSurface(
                            shape = RoundedCornerShape(999.dp),
                            focusedColor = palette.focusRing,
                            onClick = { onSelectTab(tab) },
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) palette.accent else fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tab.label,
                        fontFamily = FyInterFont,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 15.sp,
                        color = fg,
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Quick server & sync status pill
        Row(
            modifier = Modifier
                .background(palette.surfacePill, CircleShape)
                .tvFocusSurface(
                    shape = CircleShape,
                    focusedColor = palette.focusRing,
                    onClick = onSyncClick,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = palette.accent,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Sync servers",
                    tint = if (serverCount > 0) palette.accent else palette.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(7.dp))
            Text(
                text = when {
                    isSyncing -> "Syncing…"
                    serverCount == 0 -> "Add server"
                    serverCount == 1 -> "1 server"
                    else -> "$serverCount servers"
                },
                fontFamily = FyInterFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
            if (serverCount > 0 && !isSyncing) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(Color(0xFF22C55E), CircleShape),
                )
            }
        }
    }
}
