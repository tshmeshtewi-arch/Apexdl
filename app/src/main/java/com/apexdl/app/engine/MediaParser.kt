package com.apexdl.app.engine

import com.apexdl.app.data.MediaInfo
import com.apexdl.app.data.MediaOption
import com.apexdl.app.data.QualityOption
import org.json.JSONObject
import java.net.URI

/** Turns the JSON printed by `yt-dlp --dump-single-json` into a [MediaInfo]. */
object MediaParser {

    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "avif", "heic", "bmp")
    private val VIDEO_EXT = setOf("mp4", "webm", "mkv", "mov", "m4v", "3gp", "flv")

    private class VideoPick(val size: Long, val score: Double, val muxed: Boolean)

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.headerMap(): Map<String, String> {
        val h = optJSONObject("http_headers") ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = h.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.equals("Accept-Encoding", ignoreCase = true)) continue
            val v = h.optString(k, "")
            if (v.isNotEmpty()) out[k] = v
        }
        return out
    }

    /** File size from yt-dlp, or an estimate from the bitrate; 0 when nothing is known. */
    private fun JSONObject.sizeBytes(duration: Double): Long {
        val exact = optLong("filesize", 0L)
        if (exact > 0L) return exact
        val approx = optLong("filesize_approx", 0L)
        if (approx > 0L) return approx
        val tbr = optDouble("tbr", 0.0)
        if (tbr > 0.0 && duration > 0.0) return (tbr * 1000.0 / 8.0 * duration).toLong()
        return 0L
    }

    fun parse(sourceUrl: String, raw: String): MediaInfo {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        require(start >= 0 && end > start) { "Empty response" }
        val root = JSONObject(raw.substring(start, end + 1))

        val nodes = ArrayList<JSONObject>()
        val entries = root.optJSONArray("entries")
        if (entries != null) {
            for (i in 0 until entries.length()) {
                entries.optJSONObject(i)?.let { nodes.add(it) }
            }
        } else {
            nodes.add(root)
        }
        val sizing = nodes.size == 1

        val heightMap = HashMap<Int, VideoPick>()
        var audioBestSize = 0L
        var audioBestScore = -1.0
        var hasVideo = false
        var hasAudio = false
        val images = ArrayList<MediaOption>()
        val gifs = ArrayList<MediaOption>()

        var index = 0
        for (n in nodes) {
            index++
            val ext = n.str("ext")?.lowercase().orEmpty()
            val direct = n.str("url")
            val formats = n.optJSONArray("formats")
            val duration = n.optDouble("duration", 0.0)

            var nodeHasVideo = false
            var nodeHasAudio = false
            var gifFormatUrl: String? = null
            var tweetGifUrl: String? = null
            var lastFormatUrl: String? = null
            var firstFormatHeaders: Map<String, String> = emptyMap()

            if (formats != null) {
                for (f in 0 until formats.length()) {
                    val fo = formats.optJSONObject(f) ?: continue
                    val vc = fo.str("vcodec")
                    val ac = fo.str("acodec")
                    val fext = fo.str("ext")?.lowercase()
                    val furl = fo.str("url")
                    val h = fo.optInt("height", 0)
                    val isVideo = vc != null && vc != "none"
                    val isAudio = ac != null && ac != "none"

                    if (isVideo) {
                        nodeHasVideo = true
                        if (h > 0) {
                            if (sizing) {
                                val pick = VideoPick(fo.sizeBytes(duration), fo.optDouble("tbr", 0.0), isAudio)
                                val old = heightMap[h]
                                if (old == null || pick.score > old.score || (old.size == 0L && pick.size > 0L)) {
                                    heightMap[h] = pick
                                }
                            } else if (!heightMap.containsKey(h)) {
                                heightMap[h] = VideoPick(0L, 0.0, true)
                            }
                        }
                    }
                    if (isAudio) {
                        nodeHasAudio = true
                        if (!isVideo && sizing) {
                            val tbr = fo.optDouble("tbr", 0.0)
                            if (tbr > audioBestScore) {
                                audioBestScore = tbr
                                audioBestSize = fo.sizeBytes(duration)
                            }
                        }
                    }
                    if (fext == "gif" && gifFormatUrl == null) gifFormatUrl = furl
                    if (furl != null) {
                        lastFormatUrl = furl
                        if (furl.contains("/tweet_video/")) tweetGifUrl = furl
                        if (firstFormatHeaders.isEmpty()) firstFormatHeaders = fo.headerMap()
                    }
                }
            }

            if (!nodeHasVideo) {
                val vc = n.str("vcodec")
                if ((vc != null && vc != "none") || ext in VIDEO_EXT) {
                    nodeHasVideo = true
                    val h = n.optInt("height", 0)
                    if (h > 0) heightMap[h] = VideoPick(if (sizing) n.sizeBytes(duration) else 0L, 0.0, true)
                }
            }
            if (direct != null && direct.contains("/tweet_video/")) tweetGifUrl = direct

            if (nodeHasVideo) hasVideo = true
            if (nodeHasVideo || nodeHasAudio) hasAudio = true

            var headers = n.headerMap()
            if (headers.isEmpty()) headers = firstFormatHeaders
            val bestUrl = direct ?: lastFormatUrl
            val nodeThumb = n.str("thumbnail")

            when {
                ext == "gif" && bestUrl != null -> {
                    gifs.add(MediaOption("gif$index", bestUrl, nodeThumb ?: bestUrl, "gif", headers))
                }
                gifFormatUrl != null -> {
                    gifs.add(MediaOption("gif$index", gifFormatUrl, nodeThumb, "gif", headers))
                }
                tweetGifUrl != null -> {
                    gifs.add(MediaOption("gif$index", tweetGifUrl, nodeThumb, "mp4", headers))
                }
                !nodeHasVideo && ext in IMAGE_EXT && bestUrl != null -> {
                    images.add(MediaOption("img$index", bestUrl, nodeThumb ?: bestUrl, ext, headers))
                }
            }
        }

        val qualities: List<QualityOption> = when {
            heightMap.isNotEmpty() -> heightMap.entries
                .sortedByDescending { it.key }
                .map { e ->
                    val p = e.value
                    val total = if (p.size > 0L) p.size + (if (p.muxed) 0L else audioBestSize) else 0L
                    QualityOption(e.key, total)
                }
            hasVideo -> listOf(QualityOption(0, 0L))
            else -> emptyList()
        }

        // TikTok clips are offered in 1080p and 360p too; if the real file is not that size the closest one is used.
        val finalQualities = if (hasVideo && qualities.isNotEmpty() && TikTokPhoto.isTikTok(sourceUrl)) {
            val have = qualities.map { it.height }.toSet()
            (qualities + listOf(1080, 360).filter { it !in have }.map { QualityOption(it, 0L) })
                .sortedByDescending { it.height }
        } else {
            qualities
        }

        val title = root.str("title")
            ?: nodes.firstOrNull()?.str("title")
            ?: hostOf(sourceUrl)
        val thumbnail = root.str("thumbnail")
            ?: nodes.firstNotNullOfOrNull { it.str("thumbnail") }
            ?: images.firstOrNull()?.thumb
            ?: gifs.firstOrNull()?.thumb
        val uploader = root.str("uploader") ?: root.str("channel") ?: root.str("uploader_id")
        val duration = root.optDouble("duration", 0.0).toLong().takeIf { it > 0 }

        return MediaInfo(
            sourceUrl = sourceUrl,
            title = title,
            uploader = uploader,
            thumbnail = thumbnail,
            durationSec = duration,
            qualities = finalQualities,
            hasVideo = hasVideo,
            hasAudio = hasAudio,
            images = images,
            gifs = gifs
        )
    }

    /** For links that point straight at an image/GIF file, no extractor is needed. */
    fun directFile(sourceUrl: String): MediaInfo? {
        val path = runCatching { URI(sourceUrl).path }.getOrNull()?.lowercase() ?: return null
        val ext = path.substringAfterLast('.', "")
        if (ext !in IMAGE_EXT && ext != "gif") return null
        val name = path.substringAfterLast('/').ifBlank { hostOf(sourceUrl) }
        val option = MediaOption("direct1", sourceUrl, sourceUrl, ext, emptyMap())
        return MediaInfo(
            sourceUrl = sourceUrl,
            title = name,
            uploader = hostOf(sourceUrl),
            thumbnail = sourceUrl,
            durationSec = null,
            qualities = emptyList(),
            hasVideo = false,
            hasAudio = false,
            images = if (ext == "gif") emptyList() else listOf(option),
            gifs = if (ext == "gif") listOf(option) else emptyList()
        )
    }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: url
}
