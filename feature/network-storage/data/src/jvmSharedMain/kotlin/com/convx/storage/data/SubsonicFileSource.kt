package com.convx.storage.data

import com.convx.storage.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

@Serializable
data class SubsonicTrackMeta(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String? = null,
    val artistId: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val durationSec: Int = 0,
    val sizeBytes: Long = -1L,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val coverArtId: String? = null,
    val streamUrl: String,
    val coverArtUrl: String? = null,
)

@Serializable
data class SubsonicPlaylistMeta(
    val id: String,
    val name: String,
    val songCount: Int = 0,
    val durationSec: Int = 0,
    val coverArtUrl: String? = null,
    val tracks: List<SubsonicTrackMeta> = emptyList(),
)

@Serializable
data class SubsonicSearchResults(
    val artists: List<String> = emptyList(),
    val albums: List<SubsonicTrackMeta> = emptyList(),
    val songs: List<SubsonicTrackMeta> = emptyList(),
)

/**
 * Navidrome / Subsonic REST API client (`v=1.16.1`, JSON).
 *
 * Supports:
 * - Salted MD5 token auth (`t=md5(password+salt)&s=salt`) by default
 * - Legacy hex-encoded password auth (`p=enc:...`) when [NetworkServer.Subsonic.useLegacyAuth] is true
 * - Direct stream & cover art URLs for low-overhead Coil/Media3 playback on Android TV
 * - Albums, artists, playlists, search3, and lyrics lookup
 */
class SubsonicFileSource(
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) : NetworkFileSource {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val rng = SecureRandom()

    override suspend fun list(server: NetworkServer, folder: String): List<NetworkEntry> = withContext(Dispatchers.IO) {
        val sub = server as? NetworkServer.Subsonic ?: throw StorageException(StorageError.INVALID_CONFIGURATION)
        val normalized = RemotePath.normalize(folder)
        if (normalized.isEmpty()) {
            // Ping to verify credentials & connectivity, then return virtual root directories
            ping(sub)
            return@withContext listOf(
                NetworkEntry("albums", "Albums", directory = true),
                NetworkEntry("artists", "Artists", directory = true),
                NetworkEntry("playlists", "Playlists", directory = true),
            )
        }
        val parts = normalized.split('/')
        when (parts[0]) {
            "albums" -> {
                if (parts.size == 1) {
                    fetchAlbums(sub, size = 500).map { album ->
                        NetworkEntry("albums/${album.id}", album.name ?: "Album ${album.id}", directory = true)
                    }
                } else {
                    fetchAlbumTracks(sub, parts[1]).map { t ->
                        val ext = t.suffix?.takeIf(String::isNotBlank) ?: "flac"
                        val fileName = "${t.artist} - ${t.title}.$ext".replace('/', '_')
                        NetworkEntry("track/${t.id}.$ext", fileName, directory = false, size = t.sizeBytes)
                    }
                }
            }
            "artists" -> {
                if (parts.size == 1) {
                    fetchArtists(sub).map { a ->
                        NetworkEntry("artists/${a.id}", a.name ?: "Artist ${a.id}", directory = true)
                    }
                } else {
                    fetchArtistAlbums(sub, parts[1]).map { album ->
                        NetworkEntry("albums/${album.id}", album.name ?: "Album ${album.id}", directory = true)
                    }
                }
            }
            "playlists" -> {
                if (parts.size == 1) {
                    fetchPlaylists(sub).map { p ->
                        NetworkEntry("playlists/${p.id}", p.name ?: "Playlist ${p.id}", directory = true)
                    }
                } else {
                    fetchPlaylist(sub, parts[1]).tracks.map { t ->
                        val ext = t.suffix?.takeIf(String::isNotBlank) ?: "flac"
                        val fileName = "${t.artist} - ${t.title}.$ext".replace('/', '_')
                        NetworkEntry("track/${t.id}.$ext", fileName, directory = false, size = t.sizeBytes)
                    }
                }
            }
            else -> emptyList()
        }
    }

    override fun open(server: NetworkServer, path: String): RemoteFile {
        val sub = server as? NetworkServer.Subsonic ?: throw StorageException(StorageError.INVALID_CONFIGURATION)
        val songId = extractTrackId(path)
        val url = buildStreamUrl(sub, songId).toHttpUrl()
        return HttpRemoteFile(client, url, authorization = null)
    }

    override fun close() {}

    suspend fun ping(server: NetworkServer.Subsonic) = withContext(Dispatchers.IO) {
        val envelope = request(server, "ping")
        if (envelope.status != "ok") {
            throw mapSubsonicError(envelope.error?.code)
        }
    }

    suspend fun fetchAllTracks(server: NetworkServer.Subsonic, maxTracks: Int = 10_000): List<SubsonicTrackMeta> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<SubsonicTrackMeta>()
            var offset = 0
            val pageSize = 250
            while (result.size < maxTracks) {
                val albums = fetchAlbums(server, type = "newest", size = pageSize, offset = offset)
                if (albums.isEmpty()) break
                for (album in albums) {
                    if (result.size >= maxTracks) break
                    val tracks = runCatching { fetchAlbumTracks(server, album.id) }.getOrDefault(emptyList())
                    result.addAll(tracks)
                }
                if (albums.size < pageSize) break
                offset += albums.size
            }
            result.take(maxTracks)
        }

    suspend fun fetchAlbums(
        server: NetworkServer.Subsonic,
        type: String = "newest",
        size: Int = 200,
        offset: Int = 0,
    ): List<SubsonicAlbumDto> = withContext(Dispatchers.IO) {
        val env = request(server, "getAlbumList2", mapOf(
            "type" to type,
            "size" to size.coerceIn(1, 500).toString(),
            "offset" to offset.coerceAtLeast(0).toString(),
        ))
        if (env.status != "ok") throw mapSubsonicError(env.error?.code)
        env.albumList2?.album.orEmpty()
    }

    suspend fun fetchAlbumTracks(server: NetworkServer.Subsonic, albumId: String): List<SubsonicTrackMeta> =
        withContext(Dispatchers.IO) {
            val env = request(server, "getAlbum", mapOf("id" to albumId))
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            val album = env.album ?: return@withContext emptyList()
            album.song.orEmpty().map { it.toMeta(server, album.name ?: it.album.orEmpty(), album.id) }
        }

    suspend fun fetchArtists(server: NetworkServer.Subsonic): List<SubsonicArtistDto> =
        withContext(Dispatchers.IO) {
            val env = request(server, "getArtists")
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            env.artists?.index.orEmpty().flatMap { it.artist.orEmpty() }
        }

    suspend fun fetchArtistAlbums(server: NetworkServer.Subsonic, artistId: String): List<SubsonicAlbumDto> =
        withContext(Dispatchers.IO) {
            val env = request(server, "getArtist", mapOf("id" to artistId))
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            env.artist?.album.orEmpty()
        }

    suspend fun fetchPlaylists(server: NetworkServer.Subsonic): List<SubsonicPlaylistDto> =
        withContext(Dispatchers.IO) {
            val env = request(server, "getPlaylists")
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            env.playlists?.playlist.orEmpty()
        }

    suspend fun fetchPlaylist(server: NetworkServer.Subsonic, playlistId: String): SubsonicPlaylistMeta =
        withContext(Dispatchers.IO) {
            val env = request(server, "getPlaylist", mapOf("id" to playlistId))
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            val p = env.playlist ?: throw StorageException(StorageError.NOT_FOUND)
            SubsonicPlaylistMeta(
                id = p.id,
                name = p.name ?: "Playlist",
                songCount = p.songCount ?: p.entry.orEmpty().size,
                durationSec = p.duration ?: 0,
                coverArtUrl = p.coverArt?.let { buildCoverArtUrl(server, it) },
                tracks = p.entry.orEmpty().map { it.toMeta(server, it.album.orEmpty(), it.albumId) },
            )
        }

    suspend fun search(server: NetworkServer.Subsonic, query: String): SubsonicSearchResults =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext SubsonicSearchResults()
            val env = request(server, "search3", mapOf(
                "query" to query.trim(),
                "artistCount" to "20",
                "albumCount" to "30",
                "songCount" to "60",
            ))
            if (env.status != "ok") throw mapSubsonicError(env.error?.code)
            val sr = env.searchResult3 ?: return@withContext SubsonicSearchResults()
            SubsonicSearchResults(
                artists = sr.artist.orEmpty().mapNotNull { it.name },
                albums = sr.album.orEmpty().map { a ->
                    SubsonicTrackMeta(
                        id = a.id,
                        title = a.name.orEmpty(),
                        artist = a.artist.orEmpty(),
                        album = a.name.orEmpty(),
                        albumId = a.id,
                        year = a.year,
                        coverArtId = a.coverArt,
                        streamUrl = "",
                        coverArtUrl = a.coverArt?.let { buildCoverArtUrl(server, it) },
                    )
                },
                songs = sr.song.orEmpty().map { it.toMeta(server, it.album.orEmpty(), it.albumId) },
            )
        }

    suspend fun fetchLyrics(server: NetworkServer.Subsonic, artist: String, title: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val env = request(server, "getLyrics", mapOf("artist" to artist, "title" to title))
                env.lyrics?.value?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

    fun buildStreamUrl(server: NetworkServer.Subsonic, trackIdOrPath: String): String {
        val songId = extractTrackId(trackIdOrPath)
        return buildEndpointUrl(server, "stream", mapOf("id" to songId)).toString()
    }

    fun buildCoverArtUrl(server: NetworkServer.Subsonic, coverArtId: String, size: Int = 600): String =
        buildEndpointUrl(server, "getCoverArt", mapOf("id" to coverArtId, "size" to size.toString())).toString()

    internal fun buildEndpointUrl(
        server: NetworkServer.Subsonic,
        method: String,
        params: Map<String, String> = emptyMap(),
    ): HttpUrl {
        val base = server.address.trimEnd('/').toHttpUrl()
        return base.newBuilder().apply {
            addPathSegment("rest")
            addPathSegment("$method.view")
            addQueryParameter("u", server.credentials.username)
            if (server.useLegacyAuth) {
                addQueryParameter("p", "enc:" + server.credentials.password.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) })
            } else {
                val saltBytes = ByteArray(8).also { rng.nextBytes(it) }
                val salt = saltBytes.joinToString("") { "%02x".format(it) }
                val token = md5Hex(server.credentials.password + salt)
                addQueryParameter("t", token)
                addQueryParameter("s", salt)
            }
            addQueryParameter("v", API_VERSION)
            addQueryParameter("c", CLIENT_NAME)
            addQueryParameter("f", "json")
            params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
    }

    private fun request(
        server: NetworkServer.Subsonic,
        method: String,
        params: Map<String, String> = emptyMap(),
    ): SubsonicResponseBody {
        val url = buildEndpointUrl(server, method, params)
        val req = Request.Builder().url(url).get().build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) throw StorageException(StorageError.AUTHENTICATION)
                if (resp.code == 404) throw StorageException(StorageError.NOT_FOUND)
                if (!resp.isSuccessful) throw StorageException(StorageError.CONNECTION)
                val raw = resp.body?.string() ?: throw StorageException(StorageError.INVALID_RESPONSE)
                val parsed = json.decodeFromString<SubsonicRootEnvelope>(raw)
                parsed.subsonicResponse
            }
        } catch (e: StorageException) {
            throw e
        } catch (e: IOException) {
            throw StorageException(StorageError.CONNECTION, e)
        } catch (e: Exception) {
            throw StorageException(StorageError.INVALID_RESPONSE, e)
        }
    }

    private fun SubsonicSongDto.toMeta(server: NetworkServer.Subsonic, fallbackAlbum: String, fallbackAlbumId: String?) =
        SubsonicTrackMeta(
            id = id,
            title = title ?: "Untitled",
            artist = artist ?: "Unknown Artist",
            album = album ?: fallbackAlbum,
            albumId = albumId ?: fallbackAlbumId,
            artistId = artistId,
            genre = genre,
            year = year,
            trackNumber = track,
            durationSec = duration ?: 0,
            sizeBytes = size ?: -1L,
            suffix = suffix,
            bitRate = bitRate,
            coverArtId = coverArt,
            streamUrl = buildStreamUrl(server, id),
            coverArtUrl = coverArt?.let { buildCoverArtUrl(server, it) },
        )

    private fun mapSubsonicError(code: Int?): StorageException = when (code) {
        40, 41, 50 -> StorageException(StorageError.AUTHENTICATION)
        70 -> StorageException(StorageError.NOT_FOUND)
        else -> StorageException(StorageError.INVALID_RESPONSE)
    }

    companion object {
        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "FyPlayer"

        fun extractTrackId(path: String): String {
            val cleaned = path.removePrefix("track/").trim('/')
            return cleaned.substringBeforeLast('.')
        }

        internal fun md5Hex(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

@Serializable
private data class SubsonicRootEnvelope(
    @SerialName("subsonic-response") val subsonicResponse: SubsonicResponseBody,
)

@Serializable
private data class SubsonicResponseBody(
    val status: String = "failed",
    val error: SubsonicErrorDto? = null,
    val albumList2: SubsonicAlbumListDto? = null,
    val album: SubsonicAlbumDto? = null,
    val artists: SubsonicArtistsDto? = null,
    val artist: SubsonicArtistDto? = null,
    val playlists: SubsonicPlaylistsDto? = null,
    val playlist: SubsonicPlaylistDto? = null,
    val searchResult3: SubsonicSearchResult3Dto? = null,
    val lyrics: SubsonicLyricsDto? = null,
)

@Serializable
private data class SubsonicErrorDto(val code: Int = 0, val message: String = "")

@Serializable
private data class SubsonicAlbumListDto(val album: List<SubsonicAlbumDto>? = null)

@Serializable
data class SubsonicAlbumDto(
    val id: String = "",
    val name: String? = null,
    val artist: String? = null,
    val coverArt: String? = null,
    val songCount: Int? = null,
    val year: Int? = null,
    val song: List<SubsonicSongDto>? = null,
)

@Serializable
private data class SubsonicArtistsDto(val index: List<SubsonicArtistIndexDto>? = null)

@Serializable
private data class SubsonicArtistIndexDto(val artist: List<SubsonicArtistDto>? = null)

@Serializable
data class SubsonicArtistDto(
    val id: String = "",
    val name: String? = null,
    val album: List<SubsonicAlbumDto>? = null,
)

@Serializable
private data class SubsonicPlaylistsDto(val playlist: List<SubsonicPlaylistDto>? = null)

@Serializable
data class SubsonicPlaylistDto(
    val id: String = "",
    val name: String? = null,
    val songCount: Int? = null,
    val duration: Int? = null,
    val coverArt: String? = null,
    val entry: List<SubsonicSongDto>? = null,
)

@Serializable
private data class SubsonicSearchResult3Dto(
    val artist: List<SubsonicArtistDto>? = null,
    val album: List<SubsonicAlbumDto>? = null,
    val song: List<SubsonicSongDto>? = null,
)

@Serializable
private data class SubsonicLyricsDto(val value: String? = null)

@Serializable
data class SubsonicSongDto(
    val id: String = "",
    val title: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val duration: Int? = null,
    val size: Long? = null,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val coverArt: String? = null,
)
