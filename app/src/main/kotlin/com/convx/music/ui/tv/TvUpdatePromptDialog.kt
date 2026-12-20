package com.convx.music.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.convx.music.BuildConfig
import com.convx.music.core.updater.UpdateRelease

/**
 * TV D-pad-optimized update prompt triggered when `folkyams/fyplayer` publishes a release
 * whose build number is strictly higher than `BuildConfig.BUILD_NUMBER`.
 * Offers the exact three options requested: **Later**, **Skip this version**, and **Update**.
 */
@Composable
fun TvUpdatePromptDialog(
    release: UpdateRelease,
    palette: TvPalette,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit,
    onUpdate: () -> Unit,
) {
    val label = "${release.version}(${release.buildNumber.toString().padStart(2, '0')})"
    val installedLabel = "${BuildConfig.VERSION_NAME}(${BuildConfig.BUILD_NUMBER.toString().padStart(2, '0')})"

    Dialog(onDismissRequest = onLater) {
        Column(
            modifier = Modifier
                .widthIn(min = 420.dp, max = 560.dp)
                .background(palette.surface, RoundedCornerShape(22.dp))
                .padding(28.dp),
        ) {
            Text(
                text = "Update available",
                fontFamily = FyInterFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$installedLabel  →  $label",
                fontFamily = FyInterFont,
                fontSize = 14.sp,
                color = palette.accent,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val items = release.changelog.flatMap { it.items }
                if (items.isNotEmpty()) {
                    items.forEach { line ->
                        Text(
                            text = "• $line",
                            fontFamily = FyInterFont,
                            fontSize = 14.sp,
                            color = palette.textPrimary,
                        )
                    }
                } else {
                    Text(
                        text = release.description,
                        fontFamily = FyInterFont,
                        fontSize = 14.sp,
                        color = palette.textPrimary,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvDialogAction(label = "Skip this version", background = Color.Transparent, textColor = palette.textSecondary, palette = palette, onClick = onSkipVersion)
                Spacer(Modifier.width(10.dp))
                TvDialogAction(label = "Later", background = palette.surfacePill, textColor = palette.textPrimary, palette = palette, onClick = onLater)
                Spacer(Modifier.width(10.dp))
                TvDialogAction(label = "Update", background = palette.accent, textColor = Color.Black, palette = palette, onClick = onUpdate)
            }
        }
    }
}

@Composable
private fun TvDialogAction(
    label: String,
    background: Color,
    textColor: Color,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontFamily = FyInterFont,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = textColor,
        modifier = Modifier
            .background(background, RoundedCornerShape(999.dp))
            .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
