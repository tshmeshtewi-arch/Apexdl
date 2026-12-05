package com.apexdl.app.engine

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.apexdl.app.data.DownloadItem
import com.apexdl.app.data.Downloads
import com.apexdl.app.data.MediaInfo
import com.apexdl.app.data.MediaKind
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class EngineNotReadyException(message: String) : Exception(message)

/**
 * Wraps youtubedl-android (python + yt-dlp + ffmpeg).
 * - init runs once in the background when the app starts
 * - yt-dlp updates itself in the background (on start if >12h old, and daily through UpdateWorker)
 */
object Engine {
    private const val TAG = "ApexEngine"
    private const val PREFS = "apex_engine"
    private const val KEY_LAST_UPDATE = "last_update_ms"
    private const val UPDATE_INTERVAL_MS = 12L * 60L * 60L * 1000L
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"

    /** App-wide scope for downloads and background work. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _ready = MutableStateFlow<Boolean?>(null) // null = starting, true = ready, false = failed
    val ready: StateFlow<Boolean?> = _ready.asStateFlow()

    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version.asStateFlow()

    private class Cached(val at: Long, val info: MediaInfo)

    private const val CACHE_MS = 10L * 60L * 1000L
    private val cache = ConcurrentHashMap<String, Cached>()

    private val initializing = AtomicBoolean(false)
    private lateinit var app: Application

    fun init(application: Application) {
        app = application
        startInit()
    }

    fun retryInit() {
        if (_ready.value == false) {
            _ready.value = null
            startInit()
        }
    }

    private fun startInit() {
        if (!initializing.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().init(app)
                FFmpeg.getInstance().init(app)
                refreshVersion()
                _ready.value = true
                scope.launch(Dispatchers.IO) { autoUpdateIfDue() }
            } catch (t: Throwable) {
                Log.e(TAG, "Engine init failed", t)
                _ready.value = false
            } finally {
                initializing.set(false)
            }
        }
    }

    suspend fun awaitReady(timeoutMs: Long = 90_000L): Boolean {
        if (_ready.value == false) retryInit()
        return withTimeoutOrNull(timeoutMs) { _ready.filterNotNull().first() } ?: false
    }

    private fun refreshVersion() {
        _version.value = runCatching { YoutubeDL.getInstance().versionName(app) }.getOrNull()
            ?.removePrefix("yt-dlp")?.trim()?.takeIf { it.isNotEmpty() }
    }

    // ---------------------------------------------------------------- analyse a link

    /** Results are cached for a few minutes, so a link analysed on app start opens instantly later. */
    suspend fun fetchInfo(url: String): MediaInfo {
        val now = SystemClock.elapsedRealtime()
        cache[url]?.let { if (now - it.at < CACHE_MS) return it.info }
        val info = fetchUncached(url)
        if (cache.size > 20) cache.clear()
        cache[url] = Cached(SystemClock.elapsedRealtime(), info)
        return info
    }

    private suspend fun fetchUncached(url: String): MediaInfo = withContext(Dispatchers.IO) {
        MediaParser.directFile(url)?.let { return@withContext it }
        if (!awaitReady()) throw EngineNotReadyException("Engine is not ready")

        try {
            val request = YoutubeDLRequest(url)
            request.addOption("--dump-single-json")
            request.addOption("--no-playlist")
            request.addOption("--no-warnings")
            request.addOption("--ignore-no-formats-error")
            request.addOption("--extractor-retries", "1")
            request.addOption("--socket-timeout", "10")
            val response = YoutubeDL.getInstance().execute(request)
            MediaParser.parse(url, response.out)
        } catch (e: Exception) {
            // TikTok photo posts are not supported by yt-dlp: read the images ourselves.
            if (e is kotlinx.coroutines.CancellationException) throw e
            val unsupported = e.message.orEmpty().contains("Unsupported URL", ignoreCase = true)
            if (unsupported && TikTokPhoto.isTikTok(url)) {
                TikTokPhoto.fetch(url)?.let { return@withContext it }
            }
            throw e
        }
    }

    // ---------------------------------------------------------------- download

    /** Downloads [item] into [tmp]. Saving to the public Downloads folder is done by [Downloads]. */
    suspend fun download(item: DownloadItem, tmp: File, onProgress: (Float, Long) -> Unit) {
        tmp.mkdirs()
        when (item.kind) {
            MediaKind.IMAGE, MediaKind.GIF -> {
                val url = item.directUrl ?: throw IOException("Missing file URL")
                val ext = item.ext?.takeIf { it.isNotBlank() } ?: "bin"
                // GIFs that are really short videos (mp4/webm) are converted into a real .gif file.
                val converted = item.kind == MediaKind.GIF &&
                    ext.lowercase() in setOf("mp4", "webm") &&
                    tryRecodeToGif(url, tmp, item.id)
                if (!converted) {
                    val file = File(tmp, "media.$ext")
                    httpDownload(url, item.headers, file, onProgress)
                    fixExtension(file)
                }
            }
            MediaKind.VIDEO, MediaKind.AUDIO -> runYtDlp(item, tmp, onProgress)
        }
    }

    private suspend fun tryRecodeToGif(url: String, tmp: File, id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!awaitReady()) return@withContext false
            val request = YoutubeDLRequest(url)
            request.addOption("--no-playlist")
            request.addOption("--recode-video", "gif")
            request.addOption("-o", File(tmp, "media.%(ext)s").absolutePath)
            YoutubeDL.getInstance().execute(request, id) { _, _, _ -> }
            val files = tmp.listFiles().orEmpty()
            val ok = files.any { it.extension.equals("gif", ignoreCase = true) }
            if (ok) files.filter { !it.extension.equals("gif", ignoreCase = true) }.forEach { it.delete() }
            ok
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            tmp.listFiles()?.forEach { it.delete() }
            false
        }
    }

    /** Renames the file by what it really contains (a ".jpg" that is a GIF, a WebP saved as ".png", ...). */
    private fun fixExtension(file: File) {
        val real = sniffExt(file) ?: return
        if (file.extension.equals(real, ignoreCase = true)) return
        val target = File(file.parentFile, "media.$real")
        if (!file.renameTo(target)) Log.w(TAG, "Could not rename ${file.name} to ${target.name}")
    }

    private fun sniffExt(file: File): String? {
        val b = ByteArray(16)
        val n = runCatching { file.inputStream().use { it.read(b) } }.getOrDefault(-1)
        if (n < 12) return null
        fun at(i: Int, text: String) = text.indices.all { b[i + it] == text[it].code.toByte() }
        return when {
            at(0, "GIF8") -> "gif"
            b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "jpg"
            b[0] == 0x89.toByte() && at(1, "PNG") -> "png"
            at(0, "RIFF") && at(8, "WEBP") -> "webp"
            at(4, "ftyp") -> "mp4"
            else -> null
        }
    }

    private suspend fun runYtDlp(item: DownloadItem, tmp: File, onProgress: (Float, Long) -> Unit) {
        withContext(Dispatchers.IO) {
            if (!awaitReady()) throw EngineNotReadyException("Engine is not ready")

            val request = YoutubeDLRequest(item.sourceUrl)
            request.addOption("--no-playlist")
            request.addOption("--no-mtime")
            request.addOption("--retries", "5")
            request.addOption("--fragment-retries", "5")
            request.addOption("--concurrent-fragments", "6")
            request.addOption("--socket-timeout", "20")
            request.addOption("-o", File(tmp, "%(id)s.%(ext)s").absolutePath)

            if (item.kind == MediaKind.AUDIO) {
                request.addOption("-f", "ba/b")
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "192K")
            } else {
                val h = item.height
                val format = if (h > 0) {
                    // when nothing is that small (e.g. TikTok has no 360p) take the smallest, not the biggest
                    val small = if (h <= 480) "wv*+wa/w/" else ""
                    "bv*[height<=$h][ext=mp4]+ba[ext=m4a]/bv*[height<=$h]+ba/b[height<=$h]/${small}bv*+ba/b"
                } else {
                    "bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/b"
                }
                request.addOption("-f", format)
                request.addOption("--merge-output-format", "mp4")
            }

            var lastEmit = 0L
            YoutubeDL.getInstance().execute(request, item.id) { progress, eta, _ ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastEmit >= 250L || progress >= 100f) {
                    lastEmit = now
                    onProgress((progress / 100f).coerceIn(0f, 1f), eta)
                }
            }
            Unit
        }
    }

    private suspend fun httpDownload(
        url: String,
        headers: Map<String, String>,
        dest: File,
        onProgress: (Float, Long) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 20_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                var hasUserAgent = false
                for ((k, v) in headers) {
                    conn.setRequestProperty(k, v)
                    if (k.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                }
                if (!hasUserAgent) conn.setRequestProperty("User-Agent", DEFAULT_UA)
                conn.connect()

                val code = conn.responseCode
                if (code !in 200..299) throw IOException("HTTP $code")
                val contentType: String = conn.contentType ?: ""
                if (contentType.startsWith("text/")) throw IOException("Unexpected content type: $contentType")

                val total = conn.contentLengthLong
                var done = 0L
                var lastEmit = 0L
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            val now = SystemClock.elapsedRealtime()
                            if (total > 0 && now - lastEmit >= 250L) {
                                lastEmit = now
                                onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f), 0L)
                            }
                        }
                    }
                }
                onProgress(1f, 0L)
            } finally {
                conn.disconnect()
            }
        }
    }

    /** Stops a running yt-dlp process (the process id is the download id). */
    fun destroy(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    // ---------------------------------------------------------------- yt-dlp self-update

    suspend fun updateYtDlp(): String? = withContext(Dispatchers.IO) {
        if (!awaitReady()) return@withContext null
        val status = YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel._STABLE)
        refreshVersion()
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
        status?.toString()
    }

    suspend fun autoUpdateIfDue() {
        try {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = prefs.getLong(KEY_LAST_UPDATE, 0L)
            if (System.currentTimeMillis() - last < UPDATE_INTERVAL_MS) return
            if (Downloads.hasActive()) return // never swap yt-dlp while downloading
            val result = updateYtDlp()
            Log.i(TAG, "yt-dlp update: $result")
        } catch (t: Throwable) {
            Log.w(TAG, "yt-dlp update failed", t)
        }
    }
}
