package com.convx.storage.data

import com.convx.storage.domain.*
import com.convx.storage.playback.ReadAheadRemoteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.coroutineContext

/**
 * Optional FTP / explicit FTPS backend powered by Apache Commons Net.
 * Can be enabled or disabled from FyPlayer Settings → Servers & Storage.
 */
class FtpFileSource(
    private val readAheadBytesProvider: () -> Int = { 0 },
) : NetworkFileSource {

    @Volatile
    var enabled: Boolean = true

    override suspend fun list(server: NetworkServer, folder: String): List<NetworkEntry> = withContext(Dispatchers.IO) {
        if (!enabled) throw StorageException(StorageError.INVALID_CONFIGURATION)
        coroutineContext.ensureActive()
        val ftp = server as? NetworkServer.Ftp ?: throw StorageException(StorageError.INVALID_CONFIGURATION)
        val relative = RemotePath.normalize(folder)
        val targetPath = fullPath(ftp, relative)
        val client = connect(ftp)
        try {
            val files = client.listFiles(if (targetPath.isEmpty()) "/" else targetPath)
                ?: throw StorageException(StorageError.CONNECTION)
            files.mapNotNull { file ->
                coroutineContext.ensureActive()
                val name = file.name ?: return@mapNotNull null
                if (name == "." || name == "..") return@mapNotNull null
                NetworkEntry(
                    path = RemotePath.child(relative, name),
                    name = name,
                    directory = file.isDirectory,
                    size = if (file.isDirectory) -1L else file.size.coerceAtLeast(-1L),
                )
            }.sortedWith(compareBy<NetworkEntry> { !it.directory }.thenBy { it.name.lowercase() })
        } catch (e: StorageException) {
            throw e
        } catch (e: IOException) {
            throw StorageException(StorageError.CONNECTION, e)
        } finally {
            disconnectQuietly(client)
        }
    }

    override fun open(server: NetworkServer, path: String): RemoteFile {
        if (!enabled) throw StorageException(StorageError.INVALID_CONFIGURATION)
        val ftp = server as? NetworkServer.Ftp ?: throw StorageException(StorageError.INVALID_CONFIGURATION)
        val full = fullPath(ftp, RemotePath.normalize(path))
        val raw = FtpRemoteFile(ftp, full)
        val bufferSize = readAheadBytesProvider()
        return if (bufferSize > 0) ReadAheadRemoteFile(raw, bufferSize) else raw
    }

    override fun close() {}

    private fun connect(server: NetworkServer.Ftp): FTPClient {
        val client = if (server.useFtps) FTPSClient("TLS", false) else FTPClient()
        try {
            client.connectTimeout = 15_000
            client.defaultTimeout = 30_000
            client.controlEncoding = "UTF-8"
            client.connect(server.host, server.port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw StorageException(StorageError.CONNECTION)
            }
            val user = server.credentials.username.ifBlank { "anonymous" }
            val pass = if (server.credentials.username.isBlank()) "fyplayer@local" else server.credentials.password
            if (!client.login(user, pass)) {
                throw StorageException(StorageError.AUTHENTICATION)
            }
            if (client is FTPSClient) {
                client.execPBSZ(0)
                client.execPROT("P")
            }
            client.setFileType(FTP.BINARY_FILE_TYPE)
            if (server.passiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
            return client
        } catch (e: StorageException) {
            disconnectQuietly(client)
            throw e
        } catch (e: IOException) {
            disconnectQuietly(client)
            throw StorageException(StorageError.CONNECTION, e)
        }
    }

    private fun fullPath(server: NetworkServer.Ftp, relative: String): String {
        val joined = listOf(server.folder, relative).filter(String::isNotEmpty).joinToString("/")
        return if (joined.isEmpty()) "" else "/$joined"
    }

    private fun disconnectQuietly(client: FTPClient) {
        runCatching { if (client.isConnected) client.logout() }
        runCatching { if (client.isConnected) client.disconnect() }
    }

    private inner class FtpRemoteFile(
        private val server: NetworkServer.Ftp,
        private val fullPath: String,
    ) : RemoteFile {
        private var client: FTPClient? = null
        private var stream: InputStream? = null
        private var streamPosition: Long = -1L
        override val length: Long

        init {
            val c = connect(server)
            client = c
            length = runCatching {
                val files = c.listFiles(fullPath)
                files?.firstOrNull()?.size?.takeIf { it >= 0L } ?: -1L
            }.getOrDefault(-1L)
        }

        @Synchronized
        override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
            if (length <= 0) return 0
            try {
                if (stream == null || streamPosition != position) {
                    reopenAt(position)
                }
                val read = stream?.read(buffer, offset, length) ?: -1
                if (read > 0) streamPosition += read
                return read
            } catch (e: IOException) {
                throw StorageException(StorageError.CONNECTION, e)
            }
        }

        private fun reopenAt(position: Long) {
            closeStream()
            val c = client ?: connect(server).also { client = it }
            c.setRestartOffset(position.coerceAtLeast(0L))
            val next = c.retrieveFileStream(fullPath) ?: throw StorageException(StorageError.NOT_FOUND)
            stream = next
            streamPosition = position.coerceAtLeast(0L)
        }

        private fun closeStream() {
            runCatching { stream?.close() }
            stream = null
            runCatching { client?.completePendingCommand() }
            streamPosition = -1L
        }

        @Synchronized
        override fun close() {
            closeStream()
            client?.let(::disconnectQuietly)
            client = null
        }
    }
}
