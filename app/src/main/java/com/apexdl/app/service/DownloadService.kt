package com.apexdl.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.apexdl.app.MainActivity
import com.apexdl.app.R
import com.apexdl.app.data.DownloadItem
import com.apexdl.app.data.Downloads
import com.apexdl.app.data.Status
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the app alive while downloads run and shows one ongoing notification.
 * The downloads themselves are executed by [Downloads]; this service only mirrors their state.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val active = Downloads.items.value.filter { it.isActive }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(active),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

        job?.cancel()
        job = scope.launch {
            Downloads.items.collect { list ->
                val now = list.filter { it.isActive }
                if (now.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    notificationManager().notify(NOTIFICATION_ID, buildNotification(now))
                }
            }
        }
        return START_NOT_STICKY
    }

    // Android 15 limits "dataSync" foreground services; stop cleanly instead of crashing.
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(NotificationManager::class.java)

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager().createNotificationChannel(channel)
    }

    private fun buildNotification(active: List<DownloadItem>): Notification {
        val single: DownloadItem? =
            if (active.size == 1 && active[0].status == Status.RUNNING) active[0] else null

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_apex)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(single?.title ?: getString(R.string.notif_text, active.size))
            .setColor(0xFF2563EB.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (single != null) {
            builder.setProgress(100, (single.progress * 100f).toInt().coerceIn(0, 100), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "apexdl_downloads"
        private const val NOTIFICATION_ID = 1001
    }
}
