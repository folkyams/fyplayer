package com.convx.storage.data

import androidx.media3.datasource.DataSource
import com.convx.storage.domain.*
import com.convx.storage.playback.NetworkDataSourceFactory
import com.convx.storage.playback.ReadAheadRemoteFile
import kotlinx.coroutines.Dispatchers

class NetworkMusicRepository(
    private val store: NetworkServerStore,
    val webDav: WebDavFileSource = WebDavFileSource(),
    @Volatile var readAheadBytes: Int = ReadAheadRemoteFile.DEFAULT_CHUNK_BYTES,
    val subsonic: SubsonicFileSource = SubsonicFileSource(),
    val ftp: FtpFileSource = FtpFileSource(),
    val smb: SmbFileSource = SmbFileSource(),
) : NetworkLibraryRepository by RemoteNetworkLibraryRepository(
    store = store,
    webDav = webDav,
    smb = smb,
    io = Dispatchers.IO,
    subsonic = subsonic,
    ftp = ftp,
) {
    /** Reconfigures the optional FTP/FTPS backend enabled flag at runtime. */
    fun setFtpEnabled(enabled: Boolean) {
        ftp.enabled = enabled
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun dataSourceFactory(downstream: DataSource.Factory): DataSource.Factory =
        NetworkDataSourceFactory(
            downstream = downstream,
            store = store,
            webDav = webDav,
            smb = smb,
            subsonic = subsonic,
            ftp = ftp,
            readAheadBytesProvider = { readAheadBytes },
        )
}
