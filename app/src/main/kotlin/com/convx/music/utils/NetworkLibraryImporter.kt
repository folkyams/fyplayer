/**
 * FyPlayer Project (C) 2026
 * Licensed under GPL-3.0 | Based on Convx
 */

package com.convx.music.utils

import androidx.room.withTransaction
import com.convx.music.db.MusicDatabase
import com.convx.music.db.entities.AlbumEntity
import com.convx.music.db.entities.ArtistEntity
import com.convx.music.db.entities.PlaylistEntity
import com.convx.music.db.entities.PlaylistSongMap
import com.convx.music.db.entities.SongAlbumMap
import com.convx.music.db.entities.SongArtistMap
import com.convx.music.db.entities.SongEntity
import com.convx.music.native.FyNativeAccelerator
import com.convx.storage.data.NetworkMusicRepository
import com.convx.storage.data.SubsonicTrackMeta
import com.convx.storage.domain.NetworkLibraryRepository
import com.convx.storage.domain.NetworkMediaUri
import com.convx.storage.domain.NetworkServer
import com.convx.storage.domain.NetworkTrack
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.time.LocalDateTime

/**
 * Incremental multi-server library indexer for SMB, WebDAV, Navidrome/Subsonic, and FTP/FTPS.
 *
 * Each song's primary key is its `convx-network://<serverId>/<path>` URI so:
 * - No audio files are duplicated on the TV device.
 * - Re-syncing detects newly added files, updates changed metadata/artwork cleanly, and
 *   never creates duplicate rows.
 */
object NetworkLibraryImporter {

    data class Result(val added: Int, val updated: Int, val skipped: Int, val truncated: Boolean)

    const val DEFAULT_EXTENSIONS = "flac,mp3,m4a,opus,ogg,wav,aac,aiff,aif,wma"

    fun parseExtensions(raw: String?): Set<String> =
        (raw ?: DEFAULT_EXTENSIONS)
            .split(',', ';', ' ')
            .map { it.trim().trimStart('.').lowercase() }
            .filter(String::isNotEmpty)
            .toSet()
            .ifEmpty { DEFAULT_EXTENSIONS.split(',').toSet() }

    suspend fun import(
        database: MusicDatabase,
        repository: NetworkLibraryRepository,
        serverId: String,
        allowedExtensions: Set<String> = parseExtensions(DEFAULT_EXTENSIONS),
    ): Result {
        // Use rich API metadata directly when syncing a Navidrome / Subsonic server
        if (repository is NetworkMusicRepository) {
            val server = repository.loadServers().firstOrNull { it.id == serverId }
            if (server is NetworkServer.Subsonic) {
                return importSubsonic(database, repository, server, allowedExtensions)
            }
        }

        val library = repository.scan(serverId)
        var added = 0
        var updated = 0
        var skipped = 0
        val albumCounts = HashMap<String, Int>()
        val now = LocalDateTime.now()

        for (track in library.tracks) {
            val ext = track.id.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty() && ext !in allowedExtensions) {
                skipped++
                continue
            }
            val outcome = upsertTrack(database, track, now)
            when (outcome) {
                UpsertOutcome.ADDED -> added++
                UpsertOutcome.UPDATED -> updated++
                UpsertOutcome.UNCHANGED -> skipped++
            }
            val albumName = track.album.orEmpty()
            if (albumName.isNotBlank()) {
                val albumId = albumIdFor(serverId, albumName)
                albumCounts[albumId] = (albumCounts[albumId] ?: 0) + 1
            }
        }

        // Update accurate track counts for indexed albums
        albumCounts.forEach { (albumId, count) ->
            runCatching {
                val existing = database.album(albumId).first()?.album
                if (existing != null && existing.songCount != count) {
                    database.query {
                        update(existing.copy(songCount = count, lastUpdateTime = now))
                    }
                }
            }
        }
        return Result(added, updated, skipped, library.truncated)
    }

    private suspend fun importSubsonic(
        database: MusicDatabase,
        repository: NetworkMusicRepository,
        server: NetworkServer.Subsonic,
        allowedExtensions: Set<String>,
    ): Result {
        val tracks = repository.subsonic.fetchAllTracks(server)
        var added = 0
        var updated = 0
        var skipped = 0
        val albumCounts = HashMap<String, Int>()
        val albumDurations = HashMap<String, Int>()
        val now = LocalDateTime.now()

        for (meta in tracks) {
            val ext = meta.suffix?.lowercase().orEmpty()
            if (ext.isNotEmpty() && ext !in allowedExtensions) {
                skipped++
                continue
            }
            when (upsertSubsonicTrack(database, server.id, meta, now)) {
                UpsertOutcome.ADDED -> added++
                UpsertOutcome.UPDATED -> updated++
                UpsertOutcome.UNCHANGED -> skipped++
            }
            if (meta.album.isNotBlank()) {
                val aid = subsonicAlbumId(server.id, meta)
                albumCounts[aid] = (albumCounts[aid] ?: 0) + 1
                albumDurations[aid] = (albumDurations[aid] ?: 0) + meta.durationSec
            }
        }

        // Update album song counts & durations
        albumCounts.forEach { (aid, count) ->
            runCatching {
                val existing = database.album(aid).first()?.album
                val dur = albumDurations[aid] ?: existing?.duration ?: 0
                if (existing != null && (existing.songCount != count || existing.duration != dur)) {
                    database.query {
                        update(existing.copy(songCount = count, duration = dur, lastUpdateTime = now))
                    }
                }
            }
        }

        // Import Subsonic playlists incrementally
        runCatching {
            val playlists = repository.subsonic.fetchPlaylists(server)
            for (pDto in playlists) {
                val detail = repository.subsonic.fetchPlaylist(server, pDto.id)
                val pid = "subsonic_pl_${server.id}_${detail.id}"
                database.withTransaction {
                    insert(PlaylistEntity(id = pid, name = detail.name, isLocal = true, createdAt = now, lastUpdateTime = now))
                    detail.tracks.forEachIndexed { idx, track ->
                        val songId = NetworkMediaUri.create(server.id, "track/${track.id}.${track.suffix ?: "flac"}")
                        insert(PlaylistSongMap(playlistId = pid, songId = songId, position = idx))
                    }
                }
            }
        }.onFailure {
            Timber.tag("NetworkImport").w(it, "Subsonic playlist sync skipped for ${server.name}")
        }

        return Result(added, updated, skipped, truncated = false)
    }

    suspend fun insert(database: MusicDatabase, track: NetworkTrack): Boolean =
        upsertTrack(database, track, LocalDateTime.now()) == UpsertOutcome.ADDED

    private enum class UpsertOutcome { ADDED, UPDATED, UNCHANGED }

    private suspend fun upsertTrack(
        database: MusicDatabase,
        track: NetworkTrack,
        now: LocalDateTime,
    ): UpsertOutcome {
        val location = NetworkMediaUri.parse(track.id)
        val serverId = location?.serverId ?: "net"
        val stemTitle = track.title.ifBlank { "Untitled" }
        val (parsedArtist, parsedTitle) = if (track.artist.isNullOrBlank()) {
            FyNativeAccelerator.parseTrackStem(stemTitle)
        } else {
            track.artist!! to stemTitle
        }
        val artistName = parsedArtist.ifBlank { "Unknown Artist" }
        val albumName = track.album.orEmpty()
        val artistId = "network_artist_${serverId}_${artistName.lowercase().hashCode()}"
        val albumId = if (albumName.isNotBlank()) albumIdFor(serverId, albumName) else null

        val existing = database.getSongById(track.id)?.song
        if (existing != null) {
            val changed = existing.title != parsedTitle ||
                existing.thumbnailUrl != track.artwork ||
                existing.albumName != albumName.takeIf { it.isNotBlank() }
            if (!changed) return UpsertOutcome.UNCHANGED
            return try {
                database.withTransaction {
                    upsert(
                        existing.copy(
                            title = parsedTitle,
                            thumbnailUrl = track.artwork ?: existing.thumbnailUrl,
                            albumId = albumId ?: existing.albumId,
                            albumName = albumName.takeIf { it.isNotBlank() } ?: existing.albumName,
                            dateModified = now,
                        ),
                    )
                }
                UpsertOutcome.UPDATED
            } catch (e: Exception) {
                Timber.tag("NetworkImport").w(e, "Failed to update ${track.title}")
                UpsertOutcome.UNCHANGED
            }
        }

        return try {
            database.withTransaction {
                upsert(
                    SongEntity(
                        id = track.id,
                        title = parsedTitle,
                        thumbnailUrl = track.artwork,
                        albumId = albumId,
                        albumName = albumName.takeIf { it.isNotBlank() },
                        isLocal = true,
                        inLibrary = now,
                        dateModified = now,
                    ),
                )
                insert(ArtistEntity(id = artistId, name = artistName, isLocal = true))
                insert(SongArtistMap(songId = track.id, artistId = artistId, position = 0))
                if (albumId != null && albumName.isNotBlank()) {
                    insert(
                        AlbumEntity(
                            id = albumId,
                            title = albumName,
                            thumbnailUrl = track.artwork,
                            songCount = 1,
                            duration = 0,
                            isLocal = true,
                            inLibrary = now,
                        ),
                    )
                    insert(SongAlbumMap(songId = track.id, albumId = albumId, index = 0))
                }
            }
            UpsertOutcome.ADDED
        } catch (e: Exception) {
            Timber.tag("NetworkImport").w(e, "Failed to insert ${track.title}")
            UpsertOutcome.UNCHANGED
        }
    }

    private suspend fun upsertSubsonicTrack(
        database: MusicDatabase,
        serverId: String,
        meta: SubsonicTrackMeta,
        now: LocalDateTime,
    ): UpsertOutcome {
        val ext = meta.suffix?.takeIf(String::isNotBlank) ?: "flac"
        val songId = NetworkMediaUri.create(serverId, "track/${meta.id}.$ext")
        val artistId = "network_artist_${serverId}_${(meta.artistId ?: meta.artist.lowercase()).hashCode()}"
        val albumId = if (meta.album.isNotBlank()) subsonicAlbumId(serverId, meta) else null
        val existing = database.getSongById(songId)?.song

        if (existing != null) {
            val changed = existing.title != meta.title ||
                existing.duration != meta.durationSec ||
                existing.thumbnailUrl != meta.coverArtUrl ||
                existing.albumName != meta.album.takeIf(String::isNotBlank) ||
                existing.year != meta.year
            if (!changed) return UpsertOutcome.UNCHANGED
            return try {
                database.withTransaction {
                    upsert(
                        existing.copy(
                            title = meta.title,
                            duration = meta.durationSec,
                            thumbnailUrl = meta.coverArtUrl ?: existing.thumbnailUrl,
                            albumId = albumId ?: existing.albumId,
                            albumName = meta.album.takeIf(String::isNotBlank) ?: existing.albumName,
                            year = meta.year ?: existing.year,
                            dateModified = now,
                        ),
                    )
                }
                UpsertOutcome.UPDATED
            } catch (e: Exception) {
                Timber.tag("NetworkImport").w(e, "Failed to update Subsonic track ${meta.title}")
                UpsertOutcome.UNCHANGED
            }
        }

        return try {
            database.withTransaction {
                upsert(
                    SongEntity(
                        id = songId,
                        title = meta.title,
                        duration = meta.durationSec,
                        thumbnailUrl = meta.coverArtUrl,
                        albumId = albumId,
                        albumName = meta.album.takeIf(String::isNotBlank),
                        year = meta.year,
                        isLocal = true,
                        inLibrary = now,
                        dateModified = now,
                    ),
                )
                insert(ArtistEntity(id = artistId, name = meta.artist.ifBlank { "Unknown Artist" }, isLocal = true))
                insert(SongArtistMap(songId = songId, artistId = artistId, position = 0))
                if (albumId != null && meta.album.isNotBlank()) {
                    insert(
                        AlbumEntity(
                            id = albumId,
                            title = meta.album,
                            year = meta.year,
                            thumbnailUrl = meta.coverArtUrl,
                            songCount = 1,
                            duration = meta.durationSec,
                            isLocal = true,
                            inLibrary = now,
                        ),
                    )
                    insert(SongAlbumMap(songId = songId, albumId = albumId, index = meta.trackNumber ?: 0))
                }
            }
            UpsertOutcome.ADDED
        } catch (e: Exception) {
            Timber.tag("NetworkImport").w(e, "Failed to insert Subsonic track ${meta.title}")
            UpsertOutcome.UNCHANGED
        }
    }

    private fun albumIdFor(serverId: String, albumName: String): String =
        "network_album_${serverId}_${albumName.lowercase().hashCode()}"

    private fun subsonicAlbumId(serverId: String, meta: SubsonicTrackMeta): String =
        "network_album_${serverId}_${(meta.albumId ?: meta.album.lowercase()).hashCode()}"
}
