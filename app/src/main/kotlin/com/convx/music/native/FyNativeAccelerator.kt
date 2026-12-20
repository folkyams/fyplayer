package com.convx.music.native

/**
 * Low-overhead native Rust accelerator bridge for FyPlayer TV.
 *
 * Uses `libfyplayer_native.so` (built from `fyplayer-native/`) when bundled in the APK
 * for smooth 60fps fuzzy search, dominant album-art color extraction, filename parsing,
 * and incremental sync fingerprinting on low-power Android TV hardware.
 * Automatically falls back to pure Kotlin if the native library is not present.
 */
object FyNativeAccelerator {
    val isNativeLoaded: Boolean = try {
        System.loadLibrary("fyplayer_native")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    @JvmStatic
    private external fun nativeFingerprint(serverId: String, path: String, size: Long): Long

    @JvmStatic
    private external fun nativeDominantColor(pixels: IntArray, step: Int): Int

    @JvmStatic
    private external fun nativeScoreBatch(query: String, candidates: Array<String>): IntArray

    @JvmStatic
    private external fun nativeParseTrackStem(stem: String): String

    fun fingerprint(serverId: String, path: String, size: Long): Long {
        if (isNativeLoaded) return nativeFingerprint(serverId, path, size)
        var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        val prime = 0x100000001b3L
        for (b in serverId.encodeToByteArray()) { hash = (hash xor (b.toLong() and 0xFF)) * prime }
        hash = (hash xor ':'.code.toLong()) * prime
        for (b in path.encodeToByteArray()) { hash = (hash xor (b.toLong() and 0xFF)) * prime }
        hash = (hash xor ':'.code.toLong()) * prime
        for (shift in 0..56 step 8) { hash = (hash xor ((size ushr shift) and 0xFF)) * prime }
        return hash
    }

    fun dominantColorArgb(pixels: IntArray, step: Int = 4): Int {
        if (pixels.isEmpty()) return 0xFF1A1A1A.toInt()
        if (isNativeLoaded) return nativeDominantColor(pixels, step.coerceAtLeast(1))
        val counts = IntArray(64)
        val rSum = LongArray(64)
        val gSum = LongArray(64)
        val bSum = LongArray(64)
        val stride = step.coerceAtLeast(1)
        var idx = 0
        while (idx < pixels.size) {
            val argb = pixels[idx]
            val a = (argb ushr 24) and 0xFF
            if (a >= 180) {
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                if (maxC > 24 && minC < 238) {
                    val weight = 1 + ((maxC - minC) ushr 4)
                    val bucket = ((r ushr 6) shl 4) or ((g ushr 6) shl 2) or (b ushr 6)
                    counts[bucket] += weight
                    rSum[bucket] += (r * weight).toLong()
                    gSum[bucket] += (g * weight).toLong()
                    bSum[bucket] += (b * weight).toLong()
                }
            }
            idx += stride
        }
        var best = 0
        var bestWeight = 0
        for (i in 0 until 64) {
            if (counts[i] > bestWeight) {
                bestWeight = counts[i]
                best = i
            }
        }
        if (bestWeight == 0) return 0xFF1F1F23.toInt()
        val r = (rSum[best] / bestWeight).coerceIn(0, 255).toInt()
        val g = (gSum[best] / bestWeight).coerceIn(0, 255).toInt()
        val b = (bSum[best] / bestWeight).coerceIn(0, 255).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun scoreBatch(query: String, candidates: Array<String>): IntArray {
        if (candidates.isEmpty()) return IntArray(0)
        if (isNativeLoaded) return nativeScoreBatch(query, candidates)
        val q = query.trim().lowercase()
        if (q.isEmpty()) return IntArray(candidates.size) { 1 }
        return IntArray(candidates.size) { i -> fallbackFuzzyScore(q, candidates[i]) }
    }

    fun parseTrackStem(stem: String): Pair<String, String> {
        if (isNativeLoaded) {
            val raw = nativeParseTrackStem(stem)
            val idx = raw.indexOf('\t')
            if (idx >= 0) return raw.substring(0, idx) to raw.substring(idx + 1)
        }
        val trimmed = stem.trim()
        val parts = trimmed.split(" - ", limit = 2)
        if (parts.size == 2) {
            val left = parts[0].trim()
            val right = parts[1].trim()
            if (left.isNotEmpty() && left.all(Char::isDigit)) return parseTrackStem(right)
            if (left.isNotEmpty() && right.isNotEmpty()) return left to right
        }
        return "" to trimmed
    }

    private fun fallbackFuzzyScore(q: String, candidate: String): Int {
        val c = candidate.lowercase()
        if (c == q) return 10_000
        if (c.startsWith(q)) return 8_000 - (c.length - q.length).coerceAtMost(1_000)
        val pos = c.indexOf(q)
        if (pos >= 0) {
            val bonus = when {
                pos == 0 -> 1_000
                c[pos - 1] in charArrayOf(' ', '-', '_', '/') -> 800
                else -> 0
            }
            return 5_000 + bonus - pos.coerceAtMost(2_000)
        }
        var score = 0
        var ci = 0
        var prevMatched = false
        var matched = 0
        for (qc in q) {
            if (qc.isWhitespace()) { prevMatched = false; continue }
            var found = false
            while (ci < c.length) {
                if (c[ci] == qc) {
                    score += if (prevMatched) 15 else 8
                    prevMatched = true
                    matched++
                    ci++
                    found = true
                    break
                }
                prevMatched = false
                ci++
            }
            if (!found) return 0
        }
        return if (matched == 0) 0 else score.coerceAtLeast(1)
    }
}
