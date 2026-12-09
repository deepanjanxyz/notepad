package com.deepanjanxyz.notepad.elitememoapi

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
            return emptyList()
        }
        val releases = mutableListOf<ReleaseEntry>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val tag = item.optString("tag_name")
            if (tag.isBlank()) continue
            releases += ReleaseEntry(
                tag = tag,
                name = item.optString("name"),
                prerelease = item.optBoolean("prerelease"),
                publishedAt = item.optString("published_at"),
                apkUrl = firstApkUrl(item.optJSONArray("assets")),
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

    private fun firstApkUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val url = asset.optString("browser_download_url")
            if (url.isNotBlank()) return url
        }
        return null
    }
}
