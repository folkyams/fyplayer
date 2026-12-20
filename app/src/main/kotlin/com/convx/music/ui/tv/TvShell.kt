package com.convx.music.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.convx.music.LocalDatabase
import com.convx.music.LocalPlayerConnection
import com.convx.music.constants.AlbumSortType
import com.convx.music.constants.ArtistSortType
import com.convx.music.constants.PlaylistSortType
import com.convx.music.constants.SongSortType
import com.convx.music.network.NetworkSyncWorker
import com.convx.music.playback.queues.ListQueue
import com.convx.music.extensions.toMediaItem
import com.convx.music.extensions.toggleRepeatMode
import com.convx.music.viewmodels.NetworkStorageViewModel
import com.convx.music.viewmodels.UpdateViewModel
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

/**
 * Complete TV-first shell hosting the fixed Spotify TV-style top bar, Home / Search / Library /
 * two-pane Settings screens, persistent compact bottom mini-player bar, and smart update prompt.
 */
@Composable
fun FyTvShell(
    onOpenFullPlayer: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenNetworkBrowser: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsSettings: () -> Unit,
    onOpenQueue: () -> Unit,
    networkViewModel: NetworkStorageViewModel = koinViewModel(),
    updateViewModel: UpdateViewModel = koinViewModel(),
) {
    val palette = rememberTvPalette()
    val context = LocalContext.current
    val database = LocalDatabase.current.get()
    val playerConnection = LocalPlayerConnection.current

    var selectedTab by remember { mutableStateOf(TvNavTab.HOME) }
    var settingsCategory by remember { mutableStateOf(TvSettingsCategory.SERVERS) }

    val servers by networkViewModel.servers.collectAsStateWithLifecycle()
    val syncStatus by NetworkSyncWorker.status.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        networkViewModel.load()
        updateViewModel.check(manual = false)
    }

    // Live Room library streams
    val songsFlow = remember(database) { database.songs(SongSortType.CREATE_DATE, descending = true) }
    val albumsFlow = remember(database) { database.albums(AlbumSortType.CREATE_DATE, descending = true) }
    val artistsFlow = remember(database) { database.artists(ArtistSortType.NAME, descending = false) }
    val playlistsFlow = remember(database) { database.playlists(PlaylistSortType.CREATE_DATE, descending = true) }

    val songs by songsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val albums by albumsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val artists by artistsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by playlistsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    // Playback state wired cleanly to existing PlayerConnection / Media3
    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(null) }
    val isPlaying by playerConnection?.isPlaying?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }
    val shuffleEnabled by playerConnection?.shuffleModeEnabled?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }
    val repeatMode by playerConnection?.repeatMode?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(Player.REPEAT_MODE_OFF) }

    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    LaunchedEffect(playerConnection, isPlaying, mediaMetadata?.id) {
        while (true) {
            val p = playerConnection?.player
            if (p != null) {
                positionMs = p.currentPosition.coerceAtLeast(0L)
                durationMs = p.duration.takeIf { it > 0L } ?: 0L
            }
            delay(if (isPlaying) 500L else 1500L)
        }
    }

    val nowPlaying = remember(mediaMetadata, isPlaying, positionMs, durationMs, shuffleEnabled, repeatMode, songs) {
        val meta = mediaMetadata
        if (meta != null) {
            TvNowPlayingState(
                mediaId = meta.id,
                title = meta.title,
                artist = meta.artists.joinToString { it.name }.ifBlank { "Unknown Artist" },
                album = meta.album?.title.orEmpty(),
                artworkUrl = meta.thumbnailUrl,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
            )
        } else {
            val first = songs.firstOrNull()
            TvNowPlayingState(
                mediaId = first?.id,
                title = first?.song?.title ?: "Nothing playing",
                artist = first?.artists?.joinToString { it.name } ?: "Choose music from your library",
                album = first?.song?.albumName.orEmpty(),
                artworkUrl = first?.song?.thumbnailUrl,
                isPlaying = false,
            )
        }
    }

    val playSong: (com.convx.music.db.entities.Song) -> Unit = { song ->
        val items = songs.map { it.toMediaItem() }
        val startIdx = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playerConnection?.playQueue(ListQueue(title = "Library", items = items, startIndex = startIdx))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        TvTopNavigationBar(
            selectedTab = selectedTab,
            serverCount = servers.size,
            isSyncing = syncStatus.syncing,
            palette = palette,
            onSelectTab = { selectedTab = it },
            onSyncClick = {
                if (servers.isEmpty()) {
                    settingsCategory = TvSettingsCategory.SERVERS
                    selectedTab = TvNavTab.SETTINGS
                } else {
                    NetworkSyncWorker.triggerManualSync(context)
                }
            },
        )

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                TvNavTab.HOME -> TvHomeScreen(
                    nowPlaying = nowPlaying,
                    quickPlaySongs = songs.take(24),
                    palette = palette,
                    onTogglePlayPause = {
                        val p = playerConnection?.player
                        if (p != null && p.currentMediaItem != null) {
                            if (p.isPlaying) p.pause() else p.play()
                        } else if (songs.isNotEmpty()) {
                            playSong(songs.first())
                        }
                    },
                    onOpenPlayer = onOpenFullPlayer,
                    onPlaySong = playSong,
                    onShuffleLibrary = {
                        if (songs.isNotEmpty()) {
                            val shuffled = songs.shuffled().map { it.toMediaItem() }
                            playerConnection?.playQueue(ListQueue(title = "Shuffle Library", items = shuffled))
                        }
                    },
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenStats = onOpenStats,
                    onOpenNetworkStorage = {
                        settingsCategory = TvSettingsCategory.SERVERS
                        selectedTab = TvNavTab.SETTINGS
                    },
                )

                TvNavTab.SEARCH -> TvSearchScreen(
                    songs = songs,
                    albums = albums,
                    artists = artists,
                    playlists = playlists,
                    palette = palette,
                    onPlaySong = playSong,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                )

                TvNavTab.LIBRARY -> TvLibraryScreen(
                    songs = songs,
                    albums = albums,
                    artists = artists,
                    playlists = playlists,
                    serverCount = servers.size,
                    palette = palette,
                    onPlaySong = playSong,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                    onBrowseFolders = onOpenNetworkBrowser,
                )

                TvNavTab.SETTINGS -> TvSettingsScreen(
                    palette = palette,
                    initialCategory = settingsCategory,
                    onOpenFullEqualizer = onOpenEqualizer,
                    onOpenLyricsSettings = onOpenLyricsSettings,
                    networkViewModel = networkViewModel,
                    updateViewModel = updateViewModel,
                )
            }
        }

        TvMiniPlayerBar(
            state = nowPlaying,
            palette = palette,
            onOpenPlayer = onOpenFullPlayer,
            onToggleShuffle = {
                playerConnection?.player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
            },
            onPrevious = { playerConnection?.seekToPrevious() },
            onTogglePlayPause = {
                val p = playerConnection?.player
                if (p != null && p.currentMediaItem != null) {
                    if (p.isPlaying) p.pause() else p.play()
                } else if (songs.isNotEmpty()) {
                    playSong(songs.first())
                }
            },
            onNext = { playerConnection?.seekToNext() },
            onToggleRepeat = { playerConnection?.player?.toggleRepeatMode() },
            onOpenLyrics = onOpenLyrics,
            onOpenQueue = onOpenQueue,
            onOpenCast = {
                settingsCategory = TvSettingsCategory.SERVERS
                selectedTab = TvNavTab.SETTINGS
            },
            onOpenEqualizer = onOpenEqualizer,
        )
    }

    // Smart updater prompt (Later / Skip this version / Update)
    val release = updateState.release
    if (updateState.enabled && updateState.floatingVisible && release != null) {
        TvUpdatePromptDialog(
            release = release,
            palette = palette,
            onLater = { updateViewModel.snooze() },
            onSkipVersion = { updateViewModel.dismiss() },
            onUpdate = { updateViewModel.download() },
        )
    }
}
