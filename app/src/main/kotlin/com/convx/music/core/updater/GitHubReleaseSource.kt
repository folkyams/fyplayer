package com.convx.music.core.updater

import android.os.Build
import com.convx.music.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI

/**
 * Fetches FyPlayer updates exclusively from `folkyams/fyplayer` GitHub Releases.
 *
 * Supports two release formats:
 * 1. Direct APK release whose changelog/body starts with `version(build)` (e.g. `1.1(02)`).
 *    Current installed build is `BuildConfig.VERSION_NAME` (`0.1`) and `BuildConfig.BUILD_NUMBER` (`1`).
 *    The updater strictly requires `remoteBuild > localBuild` so it never falsely prompts.
 * 2. Optional `updater.json` manifest asset (if published by CI) using the same strict comparison.
 */
class GitHubReleaseSource {
    private var cachedBody: String? = null
    private var etag: String? = null
    private var blockedUntil = 0L

    suspend fun latest(includePrerelease: Boolean): UpdateRelease? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < blockedUntil) throw UpdateException(UpdateFailure.RATE_LIMIT)
        val releases = JSONArray(read(RELEASES_URL, conditional = true))
        val eligible = mutableListOf<UpdateRelease>()
        val installedBuild = BuildConfig.BUILD_NUMBER
        val installedVersion = BuildConfig.VERSION_NAME
        val variant = if (BuildConfig.CAST_AVAILABLE) "gms" else "foss"

        for (index in 0 until releases.length()) {
            val release = releases.getJSONObject(index)
            val tagName = release.optString("tag_name").orEmpty()
            val releaseTitle = release.optString("name").orEmpty()
            val isPrerelease = release.optBoolean("prerelease") || isTestTagOrTitle(tagName, releaseTitle)
            if (release.optBoolean("draft") || (!includePrerelease && isPrerelease)) continue
            val assets = release.optJSONArray("assets") ?: continue
            val body = release.optString("body").orEmpty()
            val htmlUrl = release.optString("html_url").takeIf { isTrustedUrl(it) }.orEmpty()
            val publishedAt = release.optString("published_at").orEmpty()

            // First check for structured updater.json manifest if present
            val manifest = (0 until assets.length()).map(assets::getJSONObject)
                .firstOrNull { it.optString("name") == "updater.json" }
            if (manifest != null) {
                try {
                    val metadata = JSONObject(read(manifest.getString("browser_download_url")))
                    require(metadata.getInt("schemaVersion") == 1)
                    val pkg = metadata.getString("packageName")
                    require(pkg == BuildConfig.APPLICATION_ID || pkg == "com.folkyams.fyplayer")
                    val remoteVersion = metadata.getString("version")
                    val parsedHeader = UpdatePolicy.parseChangelogHeader(
                        metadata.optString("description").ifBlank { body },
                        tagName,
                    )
                    val remoteBuild = metadata.optInt("buildNumber", -1).takeIf { it > 0 }
                        ?: parsedHeader?.buildNumber
                    if (!UpdatePolicy.isNewerRelease(remoteVersion, remoteBuild, installedVersion, installedBuild)) continue

                    val assetArray = metadata.getJSONArray("assets")
                    val candidates = (0 until assetArray.length()).map { i ->
                        val item = assetArray.getJSONObject(i)
                        val name = item.getString("name")
                        val published = (0 until assets.length()).map(assets::getJSONObject)
                            .firstOrNull { it.optString("name") == name }
                            ?: throw IllegalArgumentException("Missing asset")
                        val checksum = item.getString("sha256")
                        require(UpdatePolicy.validDigest(checksum))
                        val assetUrl = published.getString("browser_download_url")
                        require(isTrustedUrl(assetUrl))
                        val apiDigest = published.optString("digest").removePrefix("sha256:")
                        require(apiDigest.isBlank() || apiDigest.equals(checksum, ignoreCase = true))
                        val size = item.getLong("size")
                        require(size > 0 && size == published.getLong("size"))
                        UpdateAsset(
                            name, assetUrl, size, checksum,
                            item.getLong("versionCode"), item.getString("variant"),
                            item.getJSONArray("abis").let { a -> (0 until a.length()).map(a::getString) },
                            item.getInt("minSdk"),
                        )
                    }
                    val selected = UpdatePolicy.selectAsset(
                        candidates, variant, Build.SUPPORTED_ABIS.toList(),
                        Build.VERSION.SDK_INT, BuildConfig.VERSION_CODE.toLong(),
                    ) ?: continue
                    val changes = metadata.optJSONArray("changelog")
                    val sections = if (changes == null) emptyList() else (0 until minOf(changes.length(), 8)).map { i ->
                        val section = changes.getJSONObject(i)
                        val items = section.getJSONArray("items")
                        ChangelogSection(
                            section.getString("title").take(100),
                            (0 until minOf(items.length(), 32)).map { items.getString(it).take(500) },
                        )
                    }
                    val effectiveBuild = remoteBuild ?: selected.versionCode.toInt()
                    val image = metadata.optString("image").takeIf { it.isNotBlank() && isTrustedUrl(it) }
                    eligible += UpdateRelease(
                        id = "fyplayer:$remoteVersion:$effectiveBuild",
                        version = remoteVersion,
                        publishedAt = publishedAt,
                        description = metadata.optString("description").ifBlank { body }.take(4_000),
                        imageUrl = image,
                        changelog = sections,
                        asset = selected,
                        releaseUrl = htmlUrl,
                        buildNumber = effectiveBuild,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: UpdateException) {
                    throw failure
                } catch (_: Exception) {
                    // Ignore malformed manifest on unrelated release tags
                }
                continue
            }

            // Direct APK release using first line `version(build)` format (e.g. `1.1(02)`)
            val parsed = UpdatePolicy.parseChangelogHeader(body, tagName) ?: continue
            if (!UpdatePolicy.isNewerRelease(parsed.versionName, parsed.buildNumber, installedVersion, installedBuild)) {
                continue
            }
            val apkAsset = pickBestApkAsset(assets, Build.SUPPORTED_ABIS.toList()) ?: continue
            val assetUrl = apkAsset.getString("browser_download_url")
            if (!isTrustedUrl(assetUrl)) continue
            val size = apkAsset.optLong("size", 0L)
            if (size <= 0L) continue
            val apiDigest = apkAsset.optString("digest").removePrefix("sha256:").takeIf { UpdatePolicy.validDigest(it) }.orEmpty()
            val cleanDescription = body.lineSequence().dropWhile { it.isBlank() }.drop(1).joinToString("\n").trim().take(4_000)

            eligible += UpdateRelease(
                id = "fyplayer:${parsed.versionName}:${parsed.buildNumber}",
                version = parsed.versionName,
                publishedAt = publishedAt,
                description = cleanDescription.ifBlank { "Update ${parsed.formatLabel()} is available." },
                imageUrl = null,
                changelog = parseSimpleChangelog(cleanDescription),
                asset = UpdateAsset(
                    name = apkAsset.getString("name"),
                    url = assetUrl,
                    size = size,
                    sha256 = apiDigest,
                    versionCode = parsed.buildNumber.toLong(),
                    variant = variant,
                    abis = Build.SUPPORTED_ABIS.toList(),
                    minSdk = 26,
                ),
                releaseUrl = htmlUrl,
                buildNumber = parsed.buildNumber,
            )
        }
        eligible.maxWithOrNull(compareBy<UpdateRelease> { it.buildNumber }.thenComparator { a, b ->
            UpdatePolicy.compareSemver(a.version, b.version)
        })
    }

    private fun pickBestApkAsset(assets: JSONArray, abis: List<String>): JSONObject? {
        val apks = (0 until assets.length()).map(assets::getJSONObject)
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        // Prefer ABI-specific APK matching device primary ABI, then universal APK, then first APK
        for (abi in abis) {
            apks.firstOrNull { it.optString("name").contains(abi, ignoreCase = true) }?.let { return it }
        }
        apks.firstOrNull { it.optString("name").contains("universal", ignoreCase = true) }?.let { return it }
        return apks.firstOrNull()
    }

    private fun parseSimpleChangelog(body: String): List<ChangelogSection> {
        val lines = body.lineSequence()
            .map { it.trim().removePrefix("- ").removePrefix("* ").trim() }
            .filter(String::isNotEmpty)
            .take(32)
            .toList()
        return if (lines.isEmpty()) emptyList() else listOf(ChangelogSection("What's New", lines))
    }

    private fun read(url: String, conditional: Boolean = false): String {
        require(isTrustedUrl(url))
        var current = url
        repeat(6) {
            val connection = URI(current).toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "FyPlayer/${BuildConfig.VERSION_NAME} (build ${BuildConfig.BUILD_NUMBER})")
            if (conditional) etag?.let { connection.setRequestProperty("If-None-Match", it) }
            try {
                when (connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        current = URI(current).resolve(connection.getHeaderField("Location")).toString()
                        require(isTrustedUrl(current))
                    }
                    304 -> return cachedBody ?: throw UpdateException(UpdateFailure.METADATA)
                    404 -> return "[]"
                    403, 429 -> {
                        val retry = connection.getHeaderField("Retry-After")?.toLongOrNull()?.times(1000)?.plus(System.currentTimeMillis())
                        val reset = connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)
                        blockedUntil = maxOf(retry ?: 0L, reset ?: 0L, System.currentTimeMillis() + 60_000)
                        throw UpdateException(UpdateFailure.RATE_LIMIT)
                    }
                    200 -> {
                        val body = connection.inputStream.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                total += read
                                if (total > 2 * 1024 * 1024) throw UpdateException(UpdateFailure.METADATA)
                                output.write(buffer, 0, read)
                            }
                            String(output.toByteArray(), Charsets.UTF_8)
                        }
                        if (conditional) {
                            cachedBody = body
                            etag = connection.getHeaderField("ETag")
                        }
                        return body
                    }
                    else -> throw UpdateException(UpdateFailure.NETWORK)
                }
            } finally {
                connection.disconnect()
            }
        }
        throw UpdateException(UpdateFailure.NETWORK)
    }

    companion object {
        const val REPO_SLUG = "folkyams/fyplayer"
        private const val RELEASES_URL = "https://api.github.com/repos/$REPO_SLUG/releases?per_page=30"

        /**
         * Treats releases flagged as test/beta/alpha/nightly in their tag or title as prereleases
         * so the updater only picks up stable release builds unless beta updates are enabled.
         */
        internal fun isTestTagOrTitle(tagName: String, title: String): Boolean {
            val combined = "$tagName $title".lowercase()
            return Regex("""\b(test|testing|beta|alpha|nightly|pre|rc\d*)\b""").containsMatchIn(combined)
        }

        fun isTrustedUrl(value: String): Boolean = runCatching {
            val uri = URI(value)
            uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
                uri.host in setOf(
                    "api.github.com",
                    "github.com",
                    "raw.githubusercontent.com",
                    "release-assets.githubusercontent.com",
                    "objects.githubusercontent.com",
                )
        }.getOrDefault(false)
    }
}
