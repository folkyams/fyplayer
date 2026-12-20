package com.convx.music.core.updater

import kotlinx.serialization.Serializable

@Serializable
data class ChangelogSection(val title: String, val items: List<String>)

@Serializable
data class UpdateAsset(
    val name: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val versionCode: Long,
    val variant: String,
    val abis: List<String>,
    val minSdk: Int,
)

@Serializable
data class ParsedReleaseVersion(
    val versionName: String,
    val buildNumber: Int,
) {
    fun formatLabel(): String = "$versionName(${buildNumber.toString().padStart(2, '0')})"
}

@Serializable
data class UpdateRelease(
    val id: String,
    val version: String,
    val publishedAt: String,
    val description: String,
    val imageUrl: String? = null,
    val changelog: List<ChangelogSection> = emptyList(),
    val asset: UpdateAsset,
    val releaseUrl: String = "",
    val buildNumber: Int = asset.versionCode.toInt(),
)

enum class UpdatePhase { IDLE, CHECKING, AVAILABLE, QUEUED, DOWNLOADING, VERIFYING, READY, INSTALLING, AWAITING_APPROVAL, INSTALLED, FAILED }

data class UpdateUiState(
    val release: UpdateRelease? = null,
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val progress: Float? = null,
    val error: UpdateFailure? = null,
    val floatingVisible: Boolean = false,
    val enabled: Boolean = true,
)

enum class UpdateFailure { NETWORK, RATE_LIMIT, METADATA, STORAGE, VERIFICATION, INCOMPATIBLE, INSTALL_BLOCKED, INSTALL_CANCELLED, INSTALL_FAILED, UNAVAILABLE }

class UpdateException(val failure: UpdateFailure, cause: Throwable? = null) : Exception(failure.name, cause)

object UpdatePolicy {
    const val SNOOZE_MILLIS = 24 * 60 * 60 * 1000L
    const val CHECK_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L

    fun shouldPrompt(releaseId: String, dismissedId: String?, snoozedId: String?, snoozedUntil: Long, now: Long): Boolean =
        releaseId != dismissedId && (releaseId != snoozedId || now >= snoozedUntil)

    fun selectAsset(assets: List<UpdateAsset>, variant: String, abis: List<String>, sdk: Int, installedCode: Long): UpdateAsset? =
        assets.filter { it.variant == variant && it.minSdk <= sdk && it.versionCode > installedCode && it.abis.any(abis::contains) }
            .sortedWith(compareBy<UpdateAsset> { asset -> abis.indexOfFirst { it in asset.abis } }.thenBy { it.abis.size })
            .firstOrNull()

    fun validDigest(value: String): Boolean = value.matches(Regex("[a-fA-F0-9]{64}"))

    /**
     * Parses the first non-empty line of a release changelog formatted as e.g. `1.1(02)`, `1.1 (2)`,
     * `v1.2.0(05)`, or `0.1(01)` into a structured version + build number.
     */
    fun parseChangelogHeader(body: String, fallbackTag: String = ""): ParsedReleaseVersion? {
        val firstLine = body.lineSequence().map(String::trim).firstOrNull(String::isNotEmpty).orEmpty()
        val headerRegex = Regex("""^v?(\d+(?:\.\d+){1,2})\s*\(\s*(\d+)\s*\)$""")
        headerRegex.matchEntire(firstLine)?.let { match ->
            val ver = match.groupValues[1]
            val build = match.groupValues[2].toIntOrNull() ?: return null
            if (build <= 0) return null
            return ParsedReleaseVersion(ver, build)
        }
        // Fallback: parse `v1.1(02)` from tag name if changelog omitted the header
        headerRegex.matchEntire(fallbackTag.trim())?.let { match ->
            val ver = match.groupValues[1]
            val build = match.groupValues[2].toIntOrNull() ?: return null
            if (build <= 0) return null
            return ParsedReleaseVersion(ver, build)
        }
        return null
    }

    /**
     * Compares two dotted version strings numerically (e.g. `1.1` vs `1.1.0` == 0, `1.2` > `1.1.9`).
     */
    fun compareSemver(a: String, b: String): Int {
        val pa = a.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val diff = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    /**
     * Smart update check that prevents false prompts or confusion across builds:
     * - If a release carries an explicit build number, `remoteBuild` must be strictly greater than `installedBuild`.
     * - A matching build number (e.g. 0.1(01) vs installed 0.1 build 1) is never treated as newer.
     * - If no build number is available, falls back to strict numeric semver comparison.
     */
    fun isNewerRelease(
        remoteVersion: String,
        remoteBuild: Int?,
        installedVersion: String,
        installedBuild: Int,
    ): Boolean {
        if (remoteBuild != null) {
            return remoteBuild > installedBuild
        }
        return compareSemver(remoteVersion, installedVersion) > 0
    }

    fun releaseVersionCode(version: String, nightlyRun: Int = 0): Long? {
        val clean = version.removePrefix("v").removePrefix("b")
        if (!clean.matches(Regex("\\d+\\.\\d+(?:\\.\\d+)?")) || nightlyRun !in 0..9_998) return null
        val parts = clean.split('.').map { it.toLongOrNull() ?: return null }
        val major = parts[0]
        val minor = parts[1]
        val patch = parts.getOrElse(2) { 0L }
        return (major * 10_000 + minor * 100 + patch) * 10_000 + if (nightlyRun == 0) 9_999 else nightlyRun
    }

    fun isTransfer(phase: UpdatePhase): Boolean = phase in setOf(UpdatePhase.QUEUED, UpdatePhase.DOWNLOADING, UpdatePhase.VERIFYING, UpdatePhase.INSTALLING, UpdatePhase.AWAITING_APPROVAL)
}
