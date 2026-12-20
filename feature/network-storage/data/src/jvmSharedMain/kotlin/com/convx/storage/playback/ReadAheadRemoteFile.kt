package com.convx.storage.playback

import com.convx.storage.domain.RemoteFile

/**
 * Thread-safe sliding read-ahead buffer wrapping a [RemoteFile].
 *
 * Reduces SMB/FTP round-trip latency during sequential lossless FLAC playback on low-power
 * Android TV devices by fetching chunks up to [chunkBytes] ahead of Media3's read cursor.
 */
class ReadAheadRemoteFile(
    private val delegate: RemoteFile,
    private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
) : RemoteFile {
    override val length: Long get() = delegate.length

    private val buffer = ByteArray(chunkBytes.coerceIn(MIN_CHUNK_BYTES, MAX_CHUNK_BYTES))
    private var bufStart: Long = -1L
    private var bufFilled: Int = 0
    private var closed: Boolean = false

    @Synchronized
    override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) throw IllegalStateException("ReadAheadRemoteFile is closed")
        if (length <= 0) return 0
        if (position >= delegate.length && delegate.length >= 0L) return -1

        // Fast path: requested position lies inside our currently cached window
        if (bufStart >= 0L && position >= bufStart && position < bufStart + bufFilled) {
            val innerOffset = (position - bufStart).toInt()
            val available = bufFilled - innerOffset
            val toCopy = minOf(length, available)
            this.buffer.copyInto(buffer, destinationOffset = offset, startIndex = innerOffset, endIndex = innerOffset + toCopy)
            return toCopy
        }

        // Large direct read larger than buffer bypasses extra copy
        if (length >= this.buffer.size) {
            return delegate.read(position, buffer, offset, length)
        }

        // Refill read-ahead window starting at position
        val remainingFile = if (delegate.length >= 0L) {
            (delegate.length - position).coerceAtMost(this.buffer.size.toLong()).toInt()
        } else {
            this.buffer.size
        }
        if (remainingFile <= 0) return -1

        val readCount = delegate.read(position, this.buffer, 0, remainingFile)
        if (readCount <= 0) {
            bufStart = -1L
            bufFilled = 0
            return readCount
        }
        bufStart = position
        bufFilled = readCount
        val toCopy = minOf(length, readCount)
        this.buffer.copyInto(buffer, destinationOffset = offset, startIndex = 0, endIndex = toCopy)
        return toCopy
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            bufStart = -1L
            bufFilled = 0
            delegate.close()
        }
    }

    companion object {
        const val MIN_CHUNK_BYTES = 64 * 1024
        const val DEFAULT_CHUNK_BYTES = 512 * 1024
        const val MAX_CHUNK_BYTES = 4 * 1024 * 1024
    }
}
