package com.apexdl.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.apexdl.app.R
import com.apexdl.app.data.DownloadItem
import java.io.File

object FileActions {

    fun open(context: Context, item: DownloadItem) {
        val uriString = item.fileUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), item.mime ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, item: DownloadItem) {
        val uriString = item.fileUri ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = item.mime ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(uriString))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, send)
    }

    /** Copies the installed APK into the cache and returns a shareable address (blocking: run off the main thread). */
    fun prepareApk(context: Context): Uri {
        val source = File(context.applicationInfo.sourceDir)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val dest = File(dir, "ApexDL.apk")
        source.inputStream().use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", dest)
    }

    fun shareApk(context: Context, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, send)
    }

    /** Opens a web link in the browser (or the matching app). */
    fun openLink(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun startChooser(context: Context, send: Intent) {
        val chooser = Intent.createChooser(send, context.getString(R.string.share_chooser)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }
}
