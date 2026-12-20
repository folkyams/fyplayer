package com.convx.music.ui.tv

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.convx.music.db.entities.Album
import com.convx.music.db.entities.Artist
import com.convx.music.db.entities.Playlist
import com.convx.music.db.entities.Song
import com.convx.music.native.FyNativeAccelerator

/**
 * Unified TV Search Screen across all connected servers (Songs, Albums, Artists, Playlists),
 * ranked using [FyNativeAccelerator.scoreBatch] (Rust-accelerated when bundled) for instant 60fps filtering.
 */
@Composable
fun TvSearchScreen(
    songs: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    playlists: List<Playlist>,
    palette: TvPalette,
    onPlaySong: (Song) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()

    val matchedSongs = remember(songs, trimmed) {
        if (trimmed.isEmpty()) songs.take(15)
        else {
            val candidates = Array(songs.size) { i ->
                "${songs[i].song.title} ${songs[i].artists.joinToString(" ") { it.name }} ${songs[i].song.albumName.orEmpty()}"
            }
            val scores = FyNativeAccelerator.scoreBatch(trimmed, candidates)
            songs.indices
                .filter { scores[it] > 0 }
                .sortedByDescending { scores[it] }
                .take(40)
                .map { songs[it] }
        }
    }

    val matchedAlbums = remember(albums, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else {
            val candidates = Array(albums.size) { i ->
                "${albums[i].album.title} ${albums[i].artists.joinToString(" ") { it.name }}"
            }
            val scores = FyNativeAccelerator.scoreBatch(trimmed, candidates)
            albums.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(20).map { albums[it] }
        }
    }

    val matchedArtists = remember(artists, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else {
            val candidates = Array(artists.size) { artists[it].artist.name }
            val scores = FyNativeAccelerator.scoreBatch(trimmed, candidates)
            artists.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(15).map { artists[it] }
        }
    }

    val matchedPlaylists = remember(playlists, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else {
            val candidates = Array(playlists.size) { playlists[it].playlist.name }
            val scores = FyNativeAccelerator.scoreBatch(trimmed, candidates)
            playlists.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(15).map { playlists[it] }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 32.dp, vertical = 16.dp),
    ) {
        Text(
            text = "Search",
            fontFamily = FyInterFont,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(palette.surfacePill, RoundedCornerShape(999.dp))
                .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search songs, albums, artists, and playlists across all servers…",
                        fontFamily = FyInterFont,
                        fontSize = 15.sp,
                        color = palette.textTertiary,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = FyInterFont, fontSize = 16.sp, color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .tvFocusSurface(shape = RoundedCornerShape(999.dp), onClick = { query = "" }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (matchedSongs.isNotEmpty()) {
                item {
                    SectionHeading(if (trimmed.isEmpty()) "Recent in library" else "Songs (${matchedSongs.size})", palette)
                }
                items(matchedSongs, key = { "song_${it.id}" }) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface, RoundedCornerShape(12.dp))
                            .tvFocusSurface(shape = RoundedCornerShape(12.dp), focusedColor = palette.focusRing, onClick = { onPlaySong(song) })
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!song.song.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(song.song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textTertiary)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.song.title, fontFamily = FyInterFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artists.joinToString { it.name }.ifBlank { "Unknown Artist" }, fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (song.id.startsWith("convx-network://")) {
                            Box(
                                modifier = Modifier
                                    .background(palette.surfacePill, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text("SERVER", fontFamily = FyInterFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                            }
                        }
                    }
                }
            }

            if (matchedAlbums.isNotEmpty()) {
                item { SectionHeading("Albums (${matchedAlbums.size})", palette) }
                items(matchedAlbums, key = { "alb_${it.id}" }) { album ->
                    SimpleSearchRow(
                        icon = Icons.Rounded.Album,
                        title = album.album.title,
                        subtitle = "${album.artists.joinToString { it.name }} • ${album.album.songCount} tracks",
                        palette = palette,
                        onClick = { onOpenAlbum(album.id) },
                    )
                }
            }

            if (matchedArtists.isNotEmpty()) {
                item { SectionHeading("Artists (${matchedArtists.size})", palette) }
                items(matchedArtists, key = { "art_${it.id}" }) { artist ->
                    SimpleSearchRow(
                        icon = Icons.Rounded.Person,
                        title = artist.artist.name,
                        subtitle = "Artist",
                        palette = palette,
                        onClick = { onOpenArtist(artist.id) },
                    )
                }
            }

            if (matchedPlaylists.isNotEmpty()) {
                item { SectionHeading("Playlists (${matchedPlaylists.size})", palette) }
                items(matchedPlaylists, key = { "pl_${it.id}" }) { pl ->
                    SimpleSearchRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = pl.playlist.name,
                        subtitle = "${pl.songCount} tracks",
                        palette = palette,
                        onClick = { onOpenPlaylist(pl.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String, palette: TvPalette) {
    Text(
        text = text,
        fontFamily = FyInterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = palette.textSecondary,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun SimpleSearchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(12.dp))
            .tvFocusSurface(shape = RoundedCornerShape(12.dp), focusedColor = palette.focusRing, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = FyInterFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
