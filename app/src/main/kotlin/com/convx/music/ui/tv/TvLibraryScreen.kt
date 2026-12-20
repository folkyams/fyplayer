package com.convx.music.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.graphics.Color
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

enum class TvLibraryCategory(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    PLAYLISTS("Playlists"),
    FOLDERS("Folders"),
}

private enum class AlbumReleaseFilter(val label: String) {
    ALBUMS("Albums"),
    SINGLES("Singles"),
}

private enum class AlbumSortMode(val label: String) {
    LATEST("Latest"),
    TITLE("A–Z"),
    TRACKS("Most tracks"),
}

/**
 * TV Library Screen split into compact composables for reliable Kotlin/Compose compilation
 * and smooth 60fps scoped recomposition on low-power Android TV hardware.
 */
@Composable
fun TvLibraryScreen(
    songs: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    playlists: List<Playlist>,
    serverCount: Int,
    palette: TvPalette,
    onPlaySong: (Song) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onBrowseFolders: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TvLibraryCategory.ALBUMS) }
    var releaseFilter by remember { mutableStateOf(AlbumReleaseFilter.ALBUMS) }
    var sortMode by remember { mutableStateOf(AlbumSortMode.LATEST) }
    var networkOnly by remember { mutableStateOf(false) }

    val q = query.trim().lowercase()
    val filteredSongs = remember(songs, q, networkOnly) {
        songs.filter { s ->
            (!networkOnly || s.id.startsWith("convx-network://")) &&
                (q.isEmpty() || s.song.title.lowercase().contains(q) || s.artists.any { it.name.lowercase().contains(q) })
        }
    }
    val filteredAlbums = remember(albums, q, releaseFilter, sortMode, networkOnly) {
        albums.filter { a ->
            val matchesKind = when (releaseFilter) {
                AlbumReleaseFilter.ALBUMS -> a.album.songCount > 2 || a.album.songCount == 0
                AlbumReleaseFilter.SINGLES -> a.album.songCount in 1..2
            }
            val matchesQuery = q.isEmpty() ||
                a.album.title.lowercase().contains(q) ||
                a.artists.any { it.name.lowercase().contains(q) }
            val matchesSource = !networkOnly || a.id.startsWith("network_album_")
            matchesKind && matchesQuery && matchesSource
        }.let { list ->
            when (sortMode) {
                AlbumSortMode.LATEST -> list.sortedByDescending { it.album.lastUpdateTime }
                AlbumSortMode.TITLE -> list.sortedBy { it.album.title.lowercase() }
                AlbumSortMode.TRACKS -> list.sortedByDescending { it.album.songCount }
            }
        }
    }
    val filteredArtists = remember(artists, q) {
        artists.filter { q.isEmpty() || it.artist.name.lowercase().contains(q) }
    }
    val filteredPlaylists = remember(playlists, q) {
        playlists.filter { q.isEmpty() || it.playlist.name.lowercase().contains(q) }
    }
    val genres = remember(songs, q) {
        songs.mapNotNull { it.song.albumName?.takeIf(String::isNotBlank) }
            .distinct()
            .filter { q.isEmpty() || it.lowercase().contains(q) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 32.dp, vertical = 16.dp),
    ) {
        LibraryHeaderRow(palette, onBrowseFolders)
        Spacer(Modifier.height(14.dp))
        LibrarySearchBar(query, { query = it }, palette)
        Spacer(Modifier.height(14.dp))
        LibraryCategoryTabs(
            selected = category,
            songsCount = filteredSongs.size,
            albumsCount = albums.size,
            artistsCount = filteredArtists.size,
            genresCount = genres.size,
            playlistsCount = filteredPlaylists.size,
            serversCount = serverCount,
            palette = palette,
            onSelect = { category = it },
        )
        Spacer(Modifier.height(14.dp))

        if (category == TvLibraryCategory.ALBUMS) {
            AlbumsFilterBar(
                releaseFilter = releaseFilter,
                sortMode = sortMode,
                networkOnly = networkOnly,
                palette = palette,
                onReleaseFilterChange = { releaseFilter = it },
                onCycleSort = {
                    val all = AlbumSortMode.entries
                    sortMode = all[(sortMode.ordinal + 1) % all.size]
                },
                onToggleNetworkOnly = { networkOnly = !networkOnly },
            )
            Spacer(Modifier.height(14.dp))
        }

        when (category) {
            TvLibraryCategory.ALBUMS -> LibraryAlbumsGrid(filteredAlbums, palette, onOpenAlbum)
            TvLibraryCategory.SONGS -> LibrarySongsList(filteredSongs, palette, onPlaySong)
            TvLibraryCategory.ARTISTS -> LibraryArtistsGrid(filteredArtists, palette, onOpenArtist)
            TvLibraryCategory.PLAYLISTS -> LibraryPlaylistsGrid(filteredPlaylists, palette, onOpenPlaylist)
            TvLibraryCategory.GENRES -> LibraryGenresGrid(genres, palette) { selectedGenre ->
                query = selectedGenre
                category = TvLibraryCategory.SONGS
            }
            TvLibraryCategory.FOLDERS -> LibraryFoldersCard(serverCount, palette, onBrowseFolders)
        }
    }
}

@Composable
private fun LibraryHeaderRow(palette: TvPalette, onBrowseFolders: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Library",
            fontFamily = FyInterFont,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(palette.surfacePill, CircleShape)
                .tvFocusSurface(shape = CircleShape, focusedColor = palette.focusRing, onClick = onBrowseFolders),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = "Browse server folders",
                tint = palette.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun LibrarySearchBar(query: String, onQueryChange: (String) -> Unit, palette: TvPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(palette.surfacePill, RoundedCornerShape(999.dp))
            .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Search your library", fontFamily = FyInterFont, fontSize = 15.sp, color = palette.textTertiary)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = FyInterFont, fontSize = 15.sp, color = palette.textPrimary),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LibraryCategoryTabs(
    selected: TvLibraryCategory,
    songsCount: Int,
    albumsCount: Int,
    artistsCount: Int,
    genresCount: Int,
    playlistsCount: Int,
    serversCount: Int,
    palette: TvPalette,
    onSelect: (TvLibraryCategory) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(TvLibraryCategory.entries) { cat ->
            val count = when (cat) {
                TvLibraryCategory.SONGS -> songsCount
                TvLibraryCategory.ALBUMS -> albumsCount
                TvLibraryCategory.ARTISTS -> artistsCount
                TvLibraryCategory.GENRES -> genresCount
                TvLibraryCategory.PLAYLISTS -> playlistsCount
                TvLibraryCategory.FOLDERS -> serversCount
            }
            val isSelected = cat == selected
            Row(
                modifier = Modifier
                    .background(if (isSelected) palette.textPrimary else palette.surfacePill, RoundedCornerShape(999.dp))
                    .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = { onSelect(cat) })
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = cat.label,
                    fontFamily = FyInterFont,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                    color = if (isSelected) palette.background else palette.textPrimary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = count.toString(),
                    fontFamily = FyInterFont,
                    fontSize = 12.sp,
                    color = if (isSelected) palette.background.copy(alpha = 0.7f) else palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun AlbumsFilterBar(
    releaseFilter: AlbumReleaseFilter,
    sortMode: AlbumSortMode,
    networkOnly: Boolean,
    palette: TvPalette,
    onReleaseFilterChange: (AlbumReleaseFilter) -> Unit,
    onCycleSort: () -> Unit,
    onToggleNetworkOnly: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .background(palette.surfacePill, RoundedCornerShape(999.dp))
                .padding(3.dp),
        ) {
            AlbumReleaseFilter.entries.forEach { opt ->
                val active = opt == releaseFilter
                Text(
                    text = opt.label,
                    fontFamily = FyInterFont,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) palette.background else palette.textSecondary,
                    modifier = Modifier
                        .background(if (active) palette.textPrimary else Color.Transparent, RoundedCornerShape(999.dp))
                        .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = { onReleaseFilterChange(opt) })
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .background(palette.surfacePill, RoundedCornerShape(999.dp))
                .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = onCycleSort)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(sortMode.label, fontFamily = FyInterFont, fontSize = 13.sp, color = palette.textPrimary)
        }

        Spacer(Modifier.width(8.dp))

        Row(
            modifier = Modifier
                .background(if (networkOnly) palette.accent else palette.surfacePill, RoundedCornerShape(999.dp))
                .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = onToggleNetworkOnly)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.FilterList, contentDescription = null, tint = if (networkOnly) Color.Black else palette.textPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (networkOnly) "Network" else "Filters",
                fontFamily = FyInterFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (networkOnly) Color.Black else palette.textPrimary,
            )
        }
    }
}

@Composable
private fun LibraryAlbumsGrid(albums: List<Album>, palette: TvPalette, onOpenAlbum: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 158.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }) { album ->
            TvAlbumGridCard(album = album, palette = palette, onClick = { onOpenAlbum(album.id) })
        }
    }
}

@Composable
private fun LibrarySongsList(songs: List<Song>, palette: TvPalette, onPlaySong: (Song) -> Unit) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(songs, key = { it.id }) { song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(12.dp))
                    .tvFocusSurface(shape = RoundedCornerShape(12.dp), focusedColor = palette.focusRing, onClick = { onPlaySong(song) })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!song.song.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(song.song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.song.title, fontFamily = FyInterFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artists.joinToString { it.name }.ifBlank { "Unknown Artist" }, fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun LibraryArtistsGrid(artists: List<Artist>, palette: TvPalette, onOpenArtist: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(artists, key = { it.id }) { artist ->
            Column(
                modifier = Modifier
                    .tvFocusSurface(shape = RoundedCornerShape(16.dp), focusedColor = palette.focusRing, onClick = { onOpenArtist(artist.id) })
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.size(110.dp).clip(CircleShape).background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!artist.artist.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(artist.artist.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(40.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(artist.artist.name, fontFamily = FyInterFont, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LibraryPlaylistsGrid(playlists: List<Playlist>, palette: TvPalette, onOpenPlaylist: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(playlists, key = { it.id }) { pl ->
            Row(
                modifier = Modifier
                    .background(palette.surface, RoundedCornerShape(14.dp))
                    .tvFocusSurface(shape = RoundedCornerShape(14.dp), focusedColor = palette.focusRing, onClick = { onOpenPlaylist(pl.id) })
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = palette.accent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(pl.playlist.name, fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pl.songCount} tracks", fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun LibraryGenresGrid(genres: List<String>, palette: TvPalette, onSelectGenre: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 180.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(genres) { name ->
            Box(
                modifier = Modifier
                    .height(72.dp)
                    .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
                    .tvFocusSurface(shape = RoundedCornerShape(14.dp), focusedColor = palette.focusRing, onClick = { onSelectGenre(name) })
                    .padding(16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(name, fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LibraryFoldersCard(serverCount: Int, palette: TvPalette, onBrowseFolders: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .background(palette.surface, RoundedCornerShape(18.dp))
            .tvFocusSurface(shape = RoundedCornerShape(18.dp), focusedColor = palette.focusRing, onClick = onBrowseFolders)
            .padding(24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.accent, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Browse Connected Servers", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = palette.textPrimary)
                Text(
                    if (serverCount == 0) "No servers added yet — press OK to configure SMB, Navidrome, WebDAV, or FTP."
                    else "$serverCount configured server(s) ready to browse.",
                    fontFamily = FyInterFont,
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun TvAlbumGridCard(album: Album, palette: TvPalette, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .tvFocusSurface(shape = RoundedCornerShape(14.dp), focusedColor = palette.focusRing, onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceElevated),
        ) {
            if (!album.album.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = album.album.thumbnailUrl,
                    contentDescription = album.album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(44.dp).align(Alignment.Center),
                )
            }
            if (album.album.songCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = album.album.songCount.toString(),
                        fontFamily = FyInterFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(album.album.title, fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artists.joinToString { it.name }.ifBlank { "Various Artists" }, fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
