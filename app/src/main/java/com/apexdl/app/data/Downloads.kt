package com.apexdl.app.data

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.apexdl.app.engine.Engine
import com.apexdl.app.service.DownloadService
import com.apexdl.app.util.MediaUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Download queue + persisted history. The UI only observes [items]. */
object Downloads {
    private const val TAG = "ApexDownloads"
    private val TEMP_EXT = setOf("part", "ytdl", "temp", "tmp", "json", "aria2")

    private lateinit var app: Application

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val canceled: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val limiter = Semaphore(3) // at most 3 downloads at the same time

    private data class Saved(val uri: Uri, val mime: String, val size: Long)

    fun init(application: Application) {
        app = application
        val file = storeFile()
        if (file.exists()) {
            val loaded = runCatching { DownloadItem.listFromJson(file.readText()) }.getOrDefault(emptyList())
            _items.value = loaded.map {
                if (it.isActive) it.copy(status = Status.FAILED, error = "Interrupted") else it
            }
        }
        runCatching { File(app.cacheDir, "dl").deleteRecursively() }
    }

    fun hasActive(): Boolean = _items.value.any { it.isActive }

    // ---------------------------------------------------------------- public actions

    fun enqueue(newItems: List<DownloadItem>) {
        if (newItems.isEmpty()) return
        _items.update { newItems + it }
        persist()
        newItems.forEach { start(it.id) }
        startService()
    }

    fun cancel(id: String) {
        val item = find(id) ?: return
        if (!item.isActive) return
        canceled.add(id)
        Engine.destroy(id)
        jobs[id]?.cancel()
        setState(id) { it.copy(status = Status.CANCELED) }
    }

    fun retry(id: String) {
        val item = find(id) ?: return
        if (item.isActive) return
        canceled.remove(id)
        setState(id) { it.copy(status = Status.QUEUED, progress = 0f, etaSec = 0L, error = null) }
        start(id)
        startService()
    }

    fun remove(id: String, deleteFile: Boolean) {
        cancel(id)
        val item = find(id)
        if (deleteFile && item != null) {
            val vault = item.vaultPath
            if (vault != null) runCatching { File(vault).delete() }
            else item.fileUri?.let { MediaUtil.deleteUri(app, it) }
        }
        _items.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    /** Moves a finished download into the private vault (app storage, hidden from other apps). */
    suspend fun moveToVault(id: String): Boolean = withContext(Dispatchers.IO) {
        val item = find(id) ?: return@withContext false
        val source = item.fileUri
        if (item.status != Status.DONE || source == null || item.vaultPath != null) return@withContext false
        try {
            val ext = item.mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "bin"
            val dir = File(app.filesDir, "vault").apply { mkdirs() }
            val dest = File(dir, "$id.$ext")
            val input = app.contentResolver.openInputStream(Uri.parse(source))
                ?: throw IOException("Could not read the file")
            input.use { src -> dest.outputStream().use { out -> src.copyTo(out) } }
            val shareUri = FileProvider.getUriForFile(app, app.packageName + ".fileprovider", dest)
            MediaUtil.deleteUri(app, source)
            setState(id) { it.copy(vaultPath = dest.absolutePath, fileUri = shareUri.toString()) }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Move to vault failed", t)
            false
        }
    }

    /** Brings a file back from the vault into the download folder. */
    suspend fun restoreFromVault(id: String): Boolean = withContext(Dispatchers.IO) {
        val item = find(id) ?: return@withContext false
        val path = item.vaultPath ?: return@withContext false
        try {
            val f = File(path)
            val name = MediaUtil.safeName(item.title) + "." + f.extension
            val uri = MediaUtil.saveToStorage(app, f, name, item.mime ?: MediaUtil.mimeFor(f.extension))
            runCatching { f.delete() }
            setState(id) { it.copy(vaultPath = null, fileUri = uri.toString()) }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Restore from vault failed", t)
            false
        }
    }

    // ---------------------------------------------------------------- internals

    private fun find(id: String): DownloadItem? = _items.value.firstOrNull { it.id == id }

    private fun start(id: String) {
        val job = Engine.scope.launch(Dispatchers.IO) {
            limiter.withPermit {
                val item = find(id) ?: return@withPermit
                if (item.status == Status.CANCELED) return@withPermit
                val tmp = File(app.cacheDir, "dl/$id")
                try {
                    setState(id) { it.copy(status = Status.RUNNING, progress = 0f, etaSec = 0L, error = null) }
                    Engine.download(item, tmp) { progress, eta ->
                        setProgress(id, progress, eta)
                    }
                    val saved = saveOutputs(item, tmp)
                    finish(id, item, saved)
                } catch (e: CancellationException) {
                    setState(id) { it.copy(status = Status.CANCELED) }
                    throw e
                } catch (t: Throwable) {
                    if (canceled.remove(id)) {
                        setState(id) { it.copy(status = Status.CANCELED) }
                    } else {
                        Log.e(TAG, "Download failed", t)
                        val text = MediaUtil.errorText(t)
                        setState(id) { it.copy(status = Status.FAILED, error = text) }
                    }
                } finally {
                    runCatching { tmp.deleteRecursively() }
                }
            }
        }
        jobs[id] = job
        job.invokeOnCompletion { jobs.remove(id) }
    }

    private fun saveOutputs(item: DownloadItem, tmp: File): List<Saved> {
        val files = tmp.listFiles()
            ?.filter { f -> f.isFile && !f.name.startsWith(".") && f.extension.lowercase() !in TEMP_EXT }
            ?.sortedBy { it.name }
            .orEmpty()
        if (files.isEmpty()) throw IOException("No output file was produced")

        val base = MediaUtil.safeName(item.title)
        return files.mapIndexed { index, f ->
            val ext = f.extension.ifBlank { "bin" }
            val name = if (files.size == 1) "$base.$ext" else "$base (${index + 1}).$ext"
            val mime = MediaUtil.mimeFor(ext)
            val uri = MediaUtil.saveToStorage(app, f, name, mime)
            Saved(uri, mime, f.length())
        }
    }

    private fun finish(id: String, item: DownloadItem, saved: List<Saved>) {
        val first = saved.first()
        val extras = saved.drop(1).map { s ->
            item.copy(
                id = UUID.randomUUID().toString(),
                status = Status.DONE,
                progress = 1f,
                etaSec = 0L,
                fileUri = s.uri.toString(),
                mime = s.mime,
                sizeBytes = s.size,
                error = null
            )
        }
        _items.update { list ->
            list.flatMap { current ->
                if (current.id == id) {
                    listOf(
                        current.copy(
                            status = Status.DONE,
                            progress = 1f,
                            etaSec = 0L,
                            fileUri = first.uri.toString(),
                            mime = first.mime,
                            sizeBytes = first.size,
                            error = null
                        )
                    ) + extras
                } else {
                    listOf(current)
                }
            }
        }
        persist()
    }

    private fun setProgress(id: String, progress: Float, eta: Long) {
        _items.update { list ->
            list.map { if (it.id == id) it.copy(progress = progress, etaSec = eta) else it }
        }
    }

    private fun setState(id: String, change: (DownloadItem) -> DownloadItem) {
        _items.update { list -> list.map { if (it.id == id) change(it) else it } }
        persist()
    }

    private fun storeFile(): File = File(app.filesDir, "downloads.json")

    @Synchronized
    private fun persist() {
        runCatching {
            val array = JSONArray()
            _items.value.forEach { array.put(it.toJson()) }
            val target = storeFile()
            val tmp = File(target.parentFile, "downloads.json.tmp")
            tmp.writeText(array.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(array.toString())
                tmp.delete()
            }
        }.onFailure { Log.w(TAG, "Could not save downloads list", it) }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
        } catch (t: Throwable) {
            Log.w(TAG, "Could not start the download service", t)
        }
    }
}
