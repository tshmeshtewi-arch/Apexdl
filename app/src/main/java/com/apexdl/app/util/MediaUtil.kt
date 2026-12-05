package com.apexdl.app.util

import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.apexdl.app.data.Prefs
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.Locale

object MediaUtil {

    fun mimeFor(ext: String): String {
        val e = ext.lowercase(Locale.US)
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(e)?.let { return it }
        return when (e) {
            "mkv" -> "video/x-matroska"
            "webp" -> "image/webp"
            "avif" -> "image/avif"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            else -> "application/octet-stream"
        }
    }

    fun safeName(title: String): String {
        val cleaned = title
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        val cut = if (cleaned.length > 80) cleaned.substring(0, 80).trim() else cleaned
        return cut.ifBlank { "ApexDL" }
    }

    // ------------------------------------------------------------ saving

    /**
     * Saves [file] into the folder chosen in Settings, or into Downloads/ApexDL by default.
     * If the chosen folder is no longer available, the default folder is used.
     */
    fun saveToStorage(ctx: Context, file: File, displayName: String, mime: String): Uri {
        val tree = Prefs.folderUri(ctx)
        if (tree != null) {
            try {
                return saveToTree(ctx, Uri.parse(tree), file, displayName, mime)
            } catch (t: Throwable) {
                // folder removed or permission lost: fall back to the default folder
            }
        }
        return saveToDownloads(ctx, file, displayName, mime)
    }

    private fun saveToTree(ctx: Context, treeUri: Uri, file: File, displayName: String, mime: String): Uri {
        val root = DocumentFile.fromTreeUri(ctx, treeUri) ?: throw IOException("Folder not available")
        if (!root.canWrite()) throw IOException("Folder is not writable")
        val doc = root.createFile(mime, displayName) ?: throw IOException("Could not create the file")
        try {
            ctx.contentResolver.openOutputStream(doc.uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("Could not open the file for writing")
        } catch (t: Throwable) {
            runCatching { doc.delete() }
            throw t
        }
        return doc.uri
    }

    /** Copies [file] into the public Downloads/ApexDL folder through MediaStore (Android 10+). */
    fun saveToDownloads(ctx: Context, file: File, displayName: String, mime: String): Uri {
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ApexDL")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("Could not create the file")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("Could not open the file for writing")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
        return uri
    }

    fun deleteUri(ctx: Context, uriString: String) {
        val uri = Uri.parse(uriString)
        runCatching {
            if (DocumentsContract.isDocumentUri(ctx, uri)) {
                DocumentsContract.deleteDocument(ctx.contentResolver, uri)
            } else {
                ctx.contentResolver.delete(uri, null, null)
            }
        }
    }

    // ------------------------------------------------------------ storage info

    fun freeBytes(ctx: Context): Long {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return runCatching { StatFs(dir.path).availableBytes }.getOrDefault(0L)
    }

    /** "Download/Videos" from a folder picked with the system folder chooser. */
    fun folderLabel(uriString: String): String? {
        return runCatching {
            val id = DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
            id.substringAfter(':', id).ifBlank { "/" }
        }.getOrNull()
    }

    // ------------------------------------------------------------ small helpers

    fun readClipboard(ctx: Context): String? {
        val manager = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0)?.coerceToText(ctx)?.toString()
    }

    fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: url

    /** 2160 -> "4K", 1080 -> "1080p". */
    fun heightLabel(h: Int): String = when {
        h >= 4320 -> "8K"
        h >= 2160 -> "4K"
        h >= 1440 -> "2K"
        else -> h.toString() + "p"
    }

    fun fmtBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val units = arrayOf("B", "KB", "MB", "GB")
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024.0 && i < units.lastIndex) {
            v /= 1024.0
            i++
        }
        return if (i == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", v, units[i])
    }

    fun fmtDuration(sec: Long): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    /** Short, human-readable text from an exception thrown by yt-dlp or the network layer. */
    fun errorText(t: Throwable): String {
        val msg = t.message.orEmpty()
        val lines = msg.lines().filter { it.isNotBlank() }
        val line = lines.lastOrNull { it.contains("ERROR", ignoreCase = true) }
            ?: lines.lastOrNull()
            ?: t.javaClass.simpleName
        return line.replace("ERROR:", "").trim().take(200)
    }
}
