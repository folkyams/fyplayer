package com.convx.music.ui.tv

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.convx.music.R
import com.convx.music.constants.DarkModeKey
import com.convx.music.constants.FyTvModeOverrideKey
import com.convx.music.constants.PureBlackKey
import com.convx.music.extensions.toEnum
import com.convx.music.ui.screens.settings.DarkMode
import com.convx.music.ui.theme.LocalAccentColor
import com.convx.music.utils.rememberPreference

val FyDancingScriptFont = FontFamily(Font(R.font.fy_dancing_script, FontWeight.Bold))
val FyInterFont = FontFamily(Font(R.font.fy_inter, FontWeight.Medium))

@Immutable
data class TvPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfacePill: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val focusRing: Color,
    val focusGlow: Color,
    val isDark: Boolean,
    val isAmoled: Boolean,
)

enum class FyThemeMode(val label: String) {
    AMOLED("AMOLED"),
    DARK("Dark"),
    LIGHT("Light"),
}

@Composable
fun rememberTvPalette(): TvPalette {
    val (darkModeRaw) = rememberPreference(DarkModeKey, defaultValue = DarkMode.ON.name)
    val (pureBlack) = rememberPreference(PureBlackKey, defaultValue = true)
    val accent = LocalAccentColor.current
    val darkMode = remember(darkModeRaw) { darkModeRaw.toEnum(DarkMode.ON) }
    val systemDark = isSystemInDarkTheme()
    val isDark = when (darkMode) {
        DarkMode.ON -> true
        DarkMode.OFF -> false
        DarkMode.AUTO -> systemDark
    }
    val isAmoled = isDark && pureBlack
    return remember(isDark, isAmoled, accent) {
        when {
            isAmoled -> TvPalette(
                background = Color(0xFF000000),
                surface = Color(0xFF0C0C0E),
                surfaceElevated = Color(0xFF151518),
                surfacePill = Color(0xFF1A1A1F),
                divider = Color(0xFF222228),
                textPrimary = Color(0xFFFFFFFF),
                textSecondary = Color(0xFFA8A8B3),
                textTertiary = Color(0xFF6E6E78),
                accent = accent,
                focusRing = accent.copy(alpha = 0.95f),
                focusGlow = accent.copy(alpha = 0.22f),
                isDark = true,
                isAmoled = true,
            )
            isDark -> TvPalette(
                background = Color(0xFF0E0E12),
                surface = Color(0xFF16161C),
                surfaceElevated = Color(0xFF1E1E26),
                surfacePill = Color(0xFF24242E),
                divider = Color(0xFF2C2C38),
                textPrimary = Color(0xFFF5F5F7),
                textSecondary = Color(0xFFA9A9B8),
                textTertiary = Color(0xFF727280),
                accent = accent,
                focusRing = accent.copy(alpha = 0.95f),
                focusGlow = accent.copy(alpha = 0.22f),
                isDark = true,
                isAmoled = false,
            )
            else -> TvPalette(
                background = Color(0xFFF4F4F8),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFECECF2),
                surfacePill = Color(0xFFE6E6EE),
                divider = Color(0xFFD5D5E0),
                textPrimary = Color(0xFF121216),
                textSecondary = Color(0xFF555562),
                textTertiary = Color(0xFF838391),
                accent = accent,
                focusRing = accent.copy(alpha = 0.95f),
                focusGlow = accent.copy(alpha = 0.18f),
                isDark = false,
                isAmoled = false,
            )
        }
    }
}

/**
 * Automatically detects Android TV (`UI_MODE_TYPE_TELEVISION`) or wide landscape viewport
 * so the Spotify TV-style top bar layout activates automatically on TVs.
 */
@Composable
fun rememberIsTvMode(): Boolean {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val (overrideTv) = rememberPreference(FyTvModeOverrideKey, defaultValue = true)
    return remember(context, config.screenWidthDp, config.screenHeightDp, config.orientation, overrideTv) {
        val uiMode = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        val isTelevision = uiMode == Configuration.UI_MODE_TYPE_TELEVISION
        val isWideLandscape = config.screenWidthDp >= 720 && config.screenWidthDp > config.screenHeightDp
        isTelevision || (overrideTv && isWideLandscape)
    }
}

/**
 * Crisp zero-jank D-pad focus ring (border + subtle glow, NO zoom/scale animations)
 * engineered for steady 60fps scrolling on low-power Android TV hardware.
 */
fun Modifier.tvFocusSurface(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedColor: Color? = null,
    strokeWidth: Dp = 2.dp,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val accent = LocalAccentColor.current
    val ringColor = focusedColor ?: accent
    val glowColor = ringColor.copy(alpha = 0.20f)
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }

    this
        .clip(shape)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .drawBehind {
            if (focused) {
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline = outline, color = glowColor, style = Stroke(width = (strokeWidth + 4.dp).toPx()))
            }
        }
        .then(
            if (focused) Modifier.border(BorderStroke(strokeWidth, ringColor), shape)
            else Modifier
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
            } else {
                Modifier.focusable(interactionSource = interaction)
            }
        )
}

/** Renders `Fy` in cursive Dancing Script + `Player` in Inter. */
@Composable
fun FyBrandWordmark(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fySize: TextUnit = 26.sp,
    playerSize: TextUnit = 19.sp,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Fy",
            fontFamily = FyDancingScriptFont,
            fontWeight = FontWeight.Bold,
            fontSize = fySize,
            color = color,
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = "Player",
            fontFamily = FyInterFont,
            fontWeight = FontWeight.Medium,
            fontSize = playerSize,
            color = color.copy(alpha = 0.88f),
        )
    }
}
