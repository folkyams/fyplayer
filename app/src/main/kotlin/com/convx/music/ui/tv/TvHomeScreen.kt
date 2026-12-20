package com.convx.music.ui.tv

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.convx.music.constants.FyDynamicArtworkTintKey
import com.convx.music.db.entities.Song
import com.convx.music.native.FyNativeAccelerator
import com.convx.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * TV Home Screen ("Keep the vibe going"):
 * - Two-column Hero Row:
 *   - Left ("Continue listening"): rounded dominant-color-tinted card with square art,
 *     title/artist/album, thin progress bar, and circular Play/Pause button.
 *   - Right ("Shortcuts"): 4 sleek rounded pill buttons with icons & right chevrons.
 * - Bottom horizontal carousel: "Quick play" square rounded cards.
 */
@Composable
fun TvHomeScreen(
    nowPlaying: TvNowPlayingState,
    quickPlaySongs: List<Song>,
    palette: TvPalette,
    onTogglePlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlaySong: (Song) -> Unit,
    onShuffleLibrary: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenNetworkStorage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val (dynamicTintEnabled) = rememberPreference(FyDynamicArtworkTintKey, defaultValue = true)
    var heroTint by remember { mutableStateOf(palette.surfaceElevated) }

    LaunchedEffect(nowPlaying.artworkUrl, dynamicTintEnabled, palette.surfaceElevated) {
        if (!dynamicTintEnabled || nowPlaying.artworkUrl.isNullOrBlank()) {
            heroTint = palette.surfaceElevated
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(nowPlaying.artworkUrl)
                    .size(64, 64)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(req) as? SuccessResult ?: return@runCatching null
                val bmp: Bitmap = result.image.toBitmap()
                val pixels = IntArray(bmp.width * bmp.height)
                bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                val argb = FyNativeAccelerator.dominantColorArgb(pixels, step = 2)
                Color(argb)
            }.getOrNull()
        }
        heroTint = if (extracted != null) {
            lerp(palette.surfaceElevated, extracted, if (palette.isDark) 0.42f else 0.22f)
        } else {
            palette.surfaceElevated
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        item {
            Text(
                text = "Keep the vibe going",
                fontFamily = FyInterFont,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                color = palette.textPrimary,
            )
        }

        // Two-column Hero Row: Continue Listening (left) + Shortcuts (right)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1.45f)) {
                    Text(
                        text = "Continue listening",
                        fontFamily = FyInterFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    ContinueListeningCard(
                        nowPlaying = nowPlaying,
                        tintColor = heroTint,
                        palette = palette,
                        onCardClick = onOpenPlayer,
                        onPlayPauseClick = onTogglePlayPause,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Shortcuts",
                        fontFamily = FyInterFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    ShortcutPill("Shuffle library", Icons.Rounded.Shuffle, palette, onShuffleLibrary)
                    ShortcutPill("Equalizer", Icons.Rounded.Equalizer, palette, onOpenEqualizer)
                    ShortcutPill("Listening statistics", Icons.Rounded.BarChart, palette, onOpenStats)
                    ShortcutPill("Network storage", Icons.Rounded.Dns, palette, onOpenNetworkStorage)
                }
            }
        }

        // Bottom horizontal carousel: Quick play
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Quick play",
                    fontFamily = FyInterFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = palette.textPrimary,
                )
                if (quickPlaySongs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(palette.surface, RoundedCornerShape(18.dp))
                            .tvFocusSurface(shape = RoundedCornerShape(18.dp), onClick = onOpenNetworkStorage)
                            .padding(24.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column {
                            Text(
                                text = "Connect a music server to fill Quick play",
                                fontFamily = FyInterFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = palette.textPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Supports SMB 2/3, Navidrome/Subsonic, WebDAV, and FTP/FTPS.",
                                fontFamily = FyInterFont,
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(end = 16.dp),
                    ) {
                        items(quickPlaySongs, key = { it.id }) { song ->
                            QuickPlayCard(song = song, palette = palette, onClick = { onPlaySong(song) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(
    nowPlaying: TvNowPlayingState,
    tintColor: Color,
    palette: TvPalette,
    onCardClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
) {
    val gradient = Brush.horizontalGradient(listOf(tintColor, palette.surfaceElevated))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .background(gradient, RoundedCornerShape(22.dp))
            .tvFocusSurface(
                shape = RoundedCornerShape(22.dp),
                focusedColor = palette.focusRing,
                onClick = onCardClick,
            )
            .padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface),
            contentAlignment = Alignment.Center,
        ) {
            if (!nowPlaying.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = nowPlaying.artworkUrl,
                    contentDescription = nowPlaying.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(56.dp),
                )
            }
        }

        Spacer(Modifier.width(22.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = nowPlaying.title,
                fontFamily = FyInterFont,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = buildString {
                    append(nowPlaying.artist)
                    if (nowPlaying.album.isNotBlank()) {
                        append("  •  ")
                        append(nowPlaying.album)
                    }
                },
                fontFamily = FyInterFont,
                fontSize = 14.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(22.dp))

            // Thin progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.textPrimary.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(nowPlaying.progress)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
            }
        }

        Spacer(Modifier.width(20.dp))

        Box(
            modifier = Modifier
                .size(58.dp)
                .background(palette.textPrimary, CircleShape)
                .tvFocusSurface(
                    shape = CircleShape,
                    focusedColor = palette.focusRing,
                    onClick = onPlayPauseClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (nowPlaying.isPlaying) "Pause" else "Play",
                tint = palette.background,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun ShortcutPill(
    label: String,
    icon: ImageVector,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(palette.surfacePill, RoundedCornerShape(999.dp))
            .tvFocusSurface(
                shape = RoundedCornerShape(999.dp),
                focusedColor = palette.focusRing,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            fontFamily = FyInterFont,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun QuickPlayCard(
    song: Song,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(168.dp)
            .tvFocusSurface(
                shape = RoundedCornerShape(16.dp),
                focusedColor = palette.focusRing,
                onClick = onClick,
            )
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (!song.song.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = song.song.thumbnailUrl,
                    contentDescription = song.song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = song.song.title,
            fontFamily = FyInterFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = song.artists.joinToString { it.name }.ifBlank { "Unknown Artist" },
            fontFamily = FyInterFont,
            fontSize = 12.sp,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
