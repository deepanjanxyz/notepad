package com.deepanjanxyz.notepad.elitememoapi

import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONException

/** Which channel a published release belongs to. */
enum class ReleaseChannel { STABLE, BETA, ALPHA }

/** One published release of Elite Memo Pro, as the companion fetched it. */
data class ReleaseEntry(
    val tag: String,
    val name: String,
    val prerelease: Boolean,
    val publishedAt: String,
    val apkUrl: String?,
    val apkSizeBytes: Long?,
    val apkName: String?,
    val apkAbi: String?,
    val htmlUrl: String
) {
    val channel: ReleaseChannel
        get() {
            val label = "$tag $name".lowercase()
            return when {
                label.contains("alpha") -> ReleaseChannel.ALPHA
                prerelease || label.contains("beta") || label.contains("rc") ->
                    ReleaseChannel.BETA
                else -> ReleaseChannel.STABLE
            }
        }
}

/** Reads the GitHub releases payload the companion fetched. */
object ReleaseCatalog {
    const val RELEASES_URL =
        "https://api.github.com/repos/deepanjanxyz/notepad/releases?per_page=30"

    val requestHeaders = mapOf(
        "Accept" to "application/vnd.github+json",
        "User-Agent" to "EliteMemoPro"
    )

    fun parse(body: String): List<ReleaseEntry> {
        val array = try {
            JSONArray(body)
        } catch (exception: JSONException) {
            Log.w("ReleaseCatalog", "Ignoring a malformed releases payload.", exception)
            return emptyList()
        }
        val abis = supportedAbis()
        // A malformed entry is skipped instead of breaking the whole list, and a map
        // keeps that decision out of a loop with two jump statements.
        val releases = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val tag = item.optString("tag_name")
            if (tag.isBlank()) return@mapNotNull null
            val apk = bestApk(item.optJSONArray("assets"), abis)
            ReleaseEntry(
                tag = tag,
                name = item.optString("name"),
                prerelease = item.optBoolean("prerelease"),
                publishedAt = item.optString("published_at"),
                apkUrl = apk?.url,
                apkSizeBytes = apk?.size,
                apkName = apk?.name,
                apkAbi = apk?.abi,
                htmlUrl = item.optString("html_url")
            )
        }
        return releases
    }

    /** The newest release per channel, keeping the order the API returned. */
    fun latestPerChannel(releases: List<ReleaseEntry>): Map<ReleaseChannel, ReleaseEntry> {
        val latest = linkedMapOf<ReleaseChannel, ReleaseEntry>()
        releases.forEach { release ->
            if (latest[release.channel] == null) latest[release.channel] = release
        }
        return latest
    }

    /**
     * Picks the APK that matches this device instead of taking the first asset.
     *
     * Releases ship one APK per ABI plus a universal fallback; the API orders them
     * alphabetically, so "first APK" used to hand an arm64 build to every device (or the
     * universal build when it happened to sort first). This ranks the assets by the device's
     * own `SUPPORTED_ABIS` order, then falls back to the universal build.
     */
    private fun bestApk(assets: JSONArray?, abis: List<String>): ApkAsset? {
        if (assets == null) return null
        val candidates = (0 until assets.length()).mapNotNull { index ->
            val asset = assets.optJSONObject(index) ?: return@mapNotNull null
            val name = asset.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
            val url = asset.optString("browser_download_url")
            if (url.isBlank()) return@mapNotNull null
            ApkAsset(
                url = url,
                size = asset.optLong("size", -1L).takeIf { it > 0L },
                name = name,
                abi = abiInName(name, abis)
            )
        }
        // 1) Exact ABI match, following the device's own preference order.
        val exact = abis.firstNotNullOfOrNull { abi -> candidates.firstOrNull { it.abi == abi } }
        // 2) Universal build.
        val universal = candidates.firstOrNull { it.name.contains(UNIVERSAL, ignoreCase = true) }
        // 3) Last resort: whatever is present, preferring one that names no foreign ABI.
        return if (candidates.isEmpty()) {
            null
        } else {
            exact ?: universal ?: candidates.firstOrNull { it.abi == null } ?: candidates.first()
        }
    }

    // "x86" is a prefix of "x86_64", so a plain contains() hands a 64-bit APK to a
    // 32-bit device. Only accept a match that ends on its own boundary.
    private fun abiInName(name: String, abis: List<String>): String? {
        val lower = name.lowercase()
        return abis.firstOrNull { abi ->
            val needle = abi.lowercase()
            var index = lower.indexOf(needle)
            var found = false
            while (index >= 0 && !found) {
                val before = lower.getOrNull(index - 1)
                val after = lower.getOrNull(index + needle.length)
                val opensToken = before == null || !isTokenChar(before)
                val closesToken = after == null || !isTokenChar(after)
                found = opensToken && closesToken
                index = lower.indexOf(needle, index + 1)
            }
            found
        }
    }

    private fun isTokenChar(character: Char): Boolean =
        character.isLetterOrDigit() || character == '_'

    private fun supportedAbis(): List<String> =
        Build.SUPPORTED_ABIS?.toList().orEmpty().filter { it.isNotBlank() }

    private data class ApkAsset(
        val url: String,
        val size: Long?,
        val name: String,
        val abi: String?
    )

    private const val UNIVERSAL = "universal"
}
