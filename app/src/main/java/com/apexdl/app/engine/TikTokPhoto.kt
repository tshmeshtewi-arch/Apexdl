package com.apexdl.app.engine

import com.apexdl.app.data.MediaInfo
import com.apexdl.app.data.MediaOption
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/**
 * yt-dlp cannot read TikTok photo posts ("/photo/" links, slideshows).
 * This fallback reads the images from the TikTok page itself, and if that fails
 * asks the public tikwm.com API (which receives the link).
 */
object TikTokPhoto {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    fun isTikTok(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return false
        return host == "tiktok.com" || host.endsWith(".tiktok.com")
    }

    fun fetch(url: String): MediaInfo? {
        val fromPage = runCatching { loadPage(url)?.let { parsePage(url, it) } }.getOrNull()
        if (fromPage != null) return fromPage
        return runCatching { viaTikwm(url) }.getOrNull()
    }

    // ------------------------------------------------------------ TikTok page

    private fun loadPage(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            if (conn.responseCode !in 200..299) return null
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parsePage(sourceUrl: String, html: String): MediaInfo? {
        val match = Regex(
            "id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>",
            RegexOption.DOT_MATCHES_ALL
        ).find(html) ?: return null
        val root = JSONObject(match.groupValues[1])
        val item = findHolder(root) ?: return null
        val imageArray = item.getJSONObject("imagePost").optJSONArray("images") ?: return null

        val headers = mapOf("User-Agent" to UA, "Referer" to "https://www.tiktok.com/")
        val images = ArrayList<MediaOption>()
        for (i in 0 until imageArray.length()) {
            val urlList = imageArray.optJSONObject(i)
                ?.optJSONObject("imageURL")
                ?.optJSONArray("urlList") ?: continue
            val chosen = pickUrl(urlList) ?: continue
            images.add(MediaOption("img${i + 1}", chosen, chosen, extOf(chosen), headers))
        }
        if (images.isEmpty()) return null

        val desc = item.optString("desc").trim()
        val author = item.optJSONObject("author")
        val uploader = author?.optString("nickname")?.takeIf { it.isNotBlank() }
            ?: author?.optString("uniqueId")?.takeIf { it.isNotBlank() }
        return MediaInfo(
            sourceUrl = sourceUrl,
            title = desc.ifBlank { "TikTok photos" },
            uploader = uploader,
            thumbnail = images.first().thumb,
            durationSec = null,
            qualities = emptyList(),
            hasVideo = false,
            hasAudio = false,
            images = images,
            gifs = emptyList()
        )
    }

    /** Finds the object that owns the "imagePost" key, wherever it sits in the page JSON. */
    private fun findHolder(node: Any?): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.optJSONObject("imagePost") != null) return node
                val keys = node.keys()
                while (keys.hasNext()) {
                    findHolder(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findHolder(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    /** TikTok lists several variants of one image; JPEG is the most compatible. */
    private fun pickUrl(list: JSONArray): String? {
        var first: String? = null
        for (i in 0 until list.length()) {
            val u = list.optString(i, "")
            if (u.isBlank()) continue
            if (first == null) first = u
            val lower = u.lowercase()
            if (lower.contains(".jpeg") || lower.contains(".jpg")) return u
        }
        return first
    }

    private fun extOf(url: String): String {
        val lower = url.substringBefore('?').lowercase()
        return when {
            lower.endsWith(".webp") -> "webp"
            lower.endsWith(".heic") -> "heic"
            lower.endsWith(".png") -> "png"
            else -> "jpg"
        }
    }

    // ------------------------------------------------------------ tikwm fallback

    private fun viaTikwm(sourceUrl: String): MediaInfo? {
        val api = "https://www.tikwm.com/api/?url=" + URLEncoder.encode(sourceUrl, "UTF-8")
        val conn = URL(api).openConnection() as HttpURLConnection
        val body: String
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", UA)
            if (conn.responseCode !in 200..299) return null
            body = conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
        val root = JSONObject(body)
        if (root.optInt("code", -1) != 0) return null
        val data = root.optJSONObject("data") ?: return null
        val arr = data.optJSONArray("images") ?: return null

        val images = ArrayList<MediaOption>()
        for (i in 0 until arr.length()) {
            val u = arr.optString(i, "")
            if (u.isBlank()) continue
            images.add(MediaOption("img${i + 1}", u, u, extOf(u), emptyMap()))
        }
        if (images.isEmpty()) return null

        return MediaInfo(
            sourceUrl = sourceUrl,
            title = data.optString("title").trim().ifBlank { "TikTok photos" },
            uploader = data.optJSONObject("author")?.optString("nickname")?.takeIf { it.isNotBlank() },
            thumbnail = images.first().thumb,
            durationSec = null,
            qualities = emptyList(),
            hasVideo = false,
            hasAudio = false,
            images = images,
            gifs = emptyList()
        )
    }
}
