package com.convx.music.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage

data class TvNowPlayingState(
    val mediaId: String? = null,
    val title: String = "Nothing playing",
    val artist: String = "Choose music from your library",
    val album: String = "",
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Persistent compact bottom mini-player bar for Android TV:
 * Left: tiny cover art + title/artist
 * Center: Shuffle, Previous, circular Play/Pause, Next, Repeat
 * Right: Lyrics, Queue, Cast/Connect, Equalizer/More
 */
@Composable
fun TvMiniPlayerBar(
    state: TvNowPlayingState,
    palette: TvPalette,
    onOpenPlayer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface),
    ) {
        // Thin top playback progress line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.divider),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(state.progress)
                    .height(2.dp)
                    .background(palette.accent),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Artwork + Track info
            Row(
                modifier = Modifier
                    .weight(1f)
                    .tvFocusSurface(
                        shape = RoundedCornerShape(12.dp),
                        focusedColor = palette.focusRing,
                        onClick = onOpenPlayer,
                    )
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!state.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = state.artworkUrl,
                            contentDescription = state.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        fontFamily = FyInterFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.artist,
                        fontFamily = FyInterFont,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Center: Transport controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniIconButton(
                    icon = Icons.Rounded.Shuffle,
                    description = "Shuffle",
                    tint = if (state.shuffleEnabled) palette.accent else palette.textSecondary,
                    palette = palette,
                    onClick = onToggleShuffle,
                )
                MiniIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    description = "Previous",
                    tint = palette.textPrimary,
                    palette = palette,
                    onClick = onPrevious,
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(palette.textPrimary, CircleShape)
                        .tvFocusSurface(
                            shape = CircleShape,
                            focusedColor = palette.focusRing,
                            onClick = onTogglePlayPause,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = palette.background,
                        modifier = Modifier.size(24.dp),
                    )
                }
                MiniIconButton(
                    icon = Icons.Rounded.SkipNext,
                    description = "Next",
                    tint = palette.textPrimary,
                    palette = palette,
                    onClick = onNext,
                )
                MiniIconButton(
                    icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    description = "Repeat",
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) palette.accent else palette.textSecondary,
                    palette = palette,
                    onClick = onToggleRepeat,
                )
            }

            // Right: Utility icons
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniIconButton(icon = Icons.Rounded.Lyrics, description = "Lyrics", tint = palette.textSecondary, palette = palette, onClick = onOpenLyrics)
                Spacer(Modifier.width(4.dp))
                MiniIconButton(icon = Icons.AutoMirrored.Rounded.QueueMusic, description = "Queue", tint = palette.textSecondary, palette = palette, onClick = onOpenQueue)
                Spacer(Modifier.width(4.dp))
                MiniIconButton(icon = Icons.Rounded.Cast, description = "Connect", tint = palette.textSecondary, palette = palette, onClick = onOpenCast)
                Spacer(Modifier.width(4.dp))
                MiniIconButton(icon = Icons.Rounded.Equalizer, description = "Equalizer", tint = palette.textSecondary, palette = palette, onClick = onOpenEqualizer)
            }
        }
    }
}

@Composable
private fun MiniIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .tvFocusSurface(
                shape = CircleShape,
                focusedColor = palette.focusRing,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}
