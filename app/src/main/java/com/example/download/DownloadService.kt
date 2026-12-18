package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.FluxPlayApp
import com.example.MainActivity
import com.example.R
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val channelId = "flux_downloads"
    private val doneChannelId = "flux_downloads_done"
    private val notificationId = 4102

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat(buildNotification("Preparing downloads...", 0, true))

        val repo = (application as FluxPlayApp).downloadRepository
        scope.launch {
            repo.completionEvents.collectLatest { event ->
                val nm = getSystemService(NotificationManager::class.java)
                val openIntent = PendingIntent.getActivity(
                    this@DownloadService,
                    event.taskId.toInt(),
                    Intent(this@DownloadService, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val title = if (event.success) {
                    "Download Complete (${event.qualityLabel})"
                } else {
                    "Download Failed"
                }
                val note = NotificationCompat.Builder(this@DownloadService, doneChannelId)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(event.title)
                    .setAutoCancel(true)
                    .setContentIntent(openIntent)
                    .build()
                nm?.notify((5000 + (event.taskId % 500)).toInt(), note)
            }
        }

        scope.launch {
            repo.allDownloads.collectLatest { tasks ->
                val active = tasks.filter {
                    it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.MERGING ||
                        it.status == DownloadStatus.QUEUED
                }
                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val primary = active.first()
                    val pct = (primary.progress * 100).toInt().coerceIn(0, 100)
                    val label = when {
                        primary.status == DownloadStatus.MERGING -> "Merging streams: ${primary.title}"
                        active.size > 1 -> "${primary.title} (+${active.size - 1} queued)"
                        else -> primary.title
                    }
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(
                        notificationId,
                        buildNotification(label, pct, primary.totalBytes <= 0 && primary.status != DownloadStatus.MERGING)
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "Media Downloads",
                NotificationManager.IMPORTANCE_LOW
            )
            val doneChannel = NotificationChannel(
                doneChannelId,
                "Completed Downloads",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm?.createNotificationChannel(channel)
            nm?.createNotificationChannel(doneChannel)
        }
    }

    private fun buildNotification(content: String, progressPct: Int, indeterminate: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("S Mediator Downloader")
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, progressPct, indeterminate)
            .build()
    }
}
