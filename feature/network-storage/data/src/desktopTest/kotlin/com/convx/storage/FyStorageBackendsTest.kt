package com.convx.storage

import com.convx.storage.data.SubsonicFileSource
import com.convx.storage.domain.NetworkProtocol
import com.convx.storage.domain.NetworkServer
import com.convx.storage.domain.RemoteFile
import com.convx.storage.domain.SourceCredentials
import com.convx.storage.playback.ReadAheadRemoteFile
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FyStorageBackendsTest {
    @Test
    fun readAheadBuffersSequentialReadsAndHandlesSeeks() {
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        var underlyingReads = 0
        val backing = object : RemoteFile {
            override val length: Long = payload.size.toLong()
            override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                underlyingReads++
                val start = position.toInt()
                if (start >= payload.size) return -1
                val count = minOf(length, payload.size - start)
                payload.copyInto(buffer, offset, start, start + count)
                return count
            }
            override fun close() {}
        }

        ReadAheadRemoteFile(backing, chunkBytes = 64 * 1024).use { buffered ->
            val chunk = ByteArray(4096)
            repeat(10) { i ->
                val count = buffered.read((i * 4096).toLong(), chunk, 0, chunk.size)
                assertEquals(4096, count)
                assertContentEquals(payload.copyOfRange(i * 4096, (i + 1) * 4096), chunk)
            }
            // All 10 sequential reads (40 KB) served from a single 64 KB read-ahead call
            assertEquals(1, underlyingReads)

            // Seek outside window triggers a fresh read
            val far = ByteArray(1024)
            assertEquals(1024, buffered.read(150_000L, far, 0, far.size))
            assertContentEquals(payload.copyOfRange(150_000, 151_024), far)
            assertEquals(2, underlyingReads)
        }
    }

    @Test
    fun subsonicTokenAuthAndAlbumParsing() = runTest {
        val mock = MockWebServer()
        mock.start()
        try {
            mock.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok"}}"""))
            mock.enqueue(
                MockResponse().setBody(
                    """
                    {"subsonic-response":{"status":"ok","albumList2":{"album":[
                      {"id":"a1","name":"Kind of Blue","artist":"Miles Davis","coverArt":"al-1","songCount":5,"year":1959}
                    ]}}}
                    """.trimIndent(),
                ),
            )
            val source = SubsonicFileSource()
            val server = NetworkServer.create(
                protocol = NetworkProtocol.SUBSONIC,
                name = "Test",
                address = mock.url("/").toString(),
                credentials = SourceCredentials("alice", "pass123"),
                id = "sub1",
            ) as NetworkServer.Subsonic

            source.ping(server)
            val pingReq = mock.takeRequest()
            val path = pingReq.path.orEmpty()
            assertTrue(path.contains("t=") && path.contains("s="), "Expected salted token auth in $path")
            assertTrue(path.contains("c=FyPlayer"), "Expected FyPlayer client name in $path")

            val albums = source.fetchAlbums(server)
            assertEquals(1, albums.size)
            assertEquals("Kind of Blue", albums[0].name)
            assertNotNull(source.buildCoverArtUrl(server, "al-1"))
        } finally {
            mock.shutdown()
        }
    }
}
