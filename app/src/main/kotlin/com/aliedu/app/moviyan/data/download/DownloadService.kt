package com.aliedu.app.moviyan.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aliedu.app.moviyan.MoviyanApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Keeps the process alive while files download and mirrors progress into the
 * system notification shade.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loopStarted = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundSafely()) {
            // Android 15+ can reject the dataSync foreground promotion after
            // its 6 h/24 h quota. Staying alive without entering foreground
            // makes the system throw RemoteServiceException, so stop cleanly
            // and leave rows paused instead.
            runCatching {
                (application as MoviyanApplication).container.downloads.pauseAll()
            }
            stopSelf()
            return START_NOT_STICKY
        }
        if (!loopStarted) {
            loopStarted = true
            scope.launch { watchDownloads() }
        }
        return START_STICKY
    }

    private fun startForegroundSafely(): Boolean {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Moviyan")
            .setContentText("Preparing download…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        }.isSuccess
    }

    private suspend fun watchDownloads() {
        val engine = (application as MoviyanApplication).container.downloads
        var idleTicks = 0
        while (scope.isActive) {
            val active = engine.items.value.filter { it.isActive }
            if (active.isEmpty()) {
                idleTicks++
                if (idleTicks >= 2) {
                    stopSelf()
                    break
                }
            } else {
                idleTicks = 0
                notify(active)
            }
            delay(1200)
        }
    }

    private fun notify(active: List<DownloadItem>) {
        val total = active.sumOf { it.liveTotal }
        val done = active.sumOf { it.liveBytes }
        val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
        val speed = active.sumOf { it.speed }
        val title = if (active.size == 1) active.first().entity.title else "${active.size} downloads"
        val text = buildString {
            append("$percent%")
            if (speed > 0) append(" · ").append(humanSpeed(speed))
            append(" · tap to open")
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, com.aliedu.app.moviyan.MainActivity::class.java),
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            .build()

        runCatching {
            if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun humanSpeed(bytesPerSecond: Long): String {
        val mb = bytesPerSecond / 1_048_576.0
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB/s", mb)
        else String.format(Locale.US, "%.0f KB/s", bytesPerSecond / 1024.0)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progress for offline downloads"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        // The watch loop lives on this scope; without cancelling it the
        // service leaks a coroutine every time it is recreated.
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "moviyan_downloads"
        private const val NOTIFICATION_ID = 4211

        fun ensureRunning(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
