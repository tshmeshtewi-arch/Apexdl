package com.apexdl.app.data

import org.json.JSONArray
import org.json.JSONObject

enum class MediaKind { VIDEO, AUDIO, IMAGE, GIF }

enum class Status { QUEUED, RUNNING, DONE, FAILED, CANCELED }

/** A directly downloadable file (an image or a GIF) found inside a post. */
data class MediaOption(
    val id: String,
    val url: String,
    val thumb: String?,
    val ext: String,
    val headers: Map<String, String>
)

/** One selectable video quality. [height] 0 means "best available"; [sizeBytes] 0 means unknown. */
data class QualityOption(val height: Int, val sizeBytes: Long)

/** Result of analysing a link. */
data class MediaInfo(
    val sourceUrl: String,
    val title: String,
    val uploader: String?,
    val thumbnail: String?,
    val durationSec: Long?,
    /** Available video qualities, highest first. */
    val qualities: List<QualityOption>,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val images: List<MediaOption>,
    val gifs: List<MediaOption>
) {
    val hasAnything: Boolean
        get() = hasVideo || hasAudio || images.isNotEmpty() || gifs.isNotEmpty()

    /** MP3 is encoded at 192 kbit/s = 24000 bytes per second. */
    val mp3SizeBytes: Long
        get() = (durationSec ?: 0L) * 24_000L
}

data class DownloadItem(
    val id: String,
    val title: String,
    val kind: MediaKind,
    val label: String,
    val thumb: String?,
    val sourceUrl: String,
    val height: Int,
    val directUrl: String?,
    val ext: String?,
    val headers: Map<String, String>,
    val status: Status,
    val progress: Float,
    val etaSec: Long,
    val fileUri: String?,
    val mime: String?,
    val sizeBytes: Long,
    val error: String?,
    val createdAt: Long,
    /** Set when the file was moved into the private vault (absolute path inside app storage). */
    val vaultPath: String? = null
) {
    val isActive: Boolean get() = status == Status.RUNNING || status == Status.QUEUED

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("kind", kind.name)
        put("label", label)
        put("thumb", thumb ?: JSONObject.NULL)
        put("sourceUrl", sourceUrl)
        put("height", height)
        put("directUrl", directUrl ?: JSONObject.NULL)
        put("ext", ext ?: JSONObject.NULL)
        put("headers", JSONObject(headers as Map<*, *>))
        put("status", status.name)
        put("progress", progress.toDouble())
        put("etaSec", etaSec)
        put("fileUri", fileUri ?: JSONObject.NULL)
        put("mime", mime ?: JSONObject.NULL)
        put("sizeBytes", sizeBytes)
        put("error", error ?: JSONObject.NULL)
        put("createdAt", createdAt)
        put("vaultPath", vaultPath ?: JSONObject.NULL)
    }

    companion object {
        private fun JSONObject.strOrNull(key: String): String? =
            if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

        fun fromJson(o: JSONObject): DownloadItem {
            val headers = LinkedHashMap<String, String>()
            val h = o.optJSONObject("headers")
            if (h != null) {
                val keys = h.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = h.optString(k, "")
                    if (v.isNotEmpty()) headers[k] = v
                }
            }
            return DownloadItem(
                id = o.getString("id"),
                title = o.optString("title", ""),
                kind = runCatching { MediaKind.valueOf(o.optString("kind")) }.getOrDefault(MediaKind.VIDEO),
                label = o.optString("label", ""),
                thumb = o.strOrNull("thumb"),
                sourceUrl = o.optString("sourceUrl", ""),
                height = o.optInt("height", 0),
                directUrl = o.strOrNull("directUrl"),
                ext = o.strOrNull("ext"),
                headers = headers,
                status = runCatching { Status.valueOf(o.optString("status")) }.getOrDefault(Status.FAILED),
                progress = o.optDouble("progress", 0.0).toFloat(),
                etaSec = o.optLong("etaSec", 0L),
                fileUri = o.strOrNull("fileUri"),
                mime = o.strOrNull("mime"),
                sizeBytes = o.optLong("sizeBytes", 0L),
                error = o.strOrNull("error"),
                createdAt = o.optLong("createdAt", 0L),
                vaultPath = o.strOrNull("vaultPath")
            )
        }

        fun listFromJson(text: String): List<DownloadItem> {
            val arr = JSONArray(text)
            val out = ArrayList<DownloadItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                runCatching { fromJson(o) }.getOrNull()?.let { out.add(it) }
            }
            return out
        }
    }
}
