package com.splitter.flaccue.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.splitter.flaccue.FlacCueApp
import com.splitter.flaccue.MainActivity
import com.splitter.flaccue.R
import com.splitter.flaccue.data.AlbumSplitResult
import com.splitter.flaccue.data.AlbumStatus
import com.splitter.flaccue.data.SafRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SplitForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: SafRepository

    override fun onCreate() {
        super.onCreate()
        repository = SafRepository(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                SplitCoordinator.requestCancel()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val notification = buildNotification(
                    title = getString(R.string.notif_title),
                    text = getString(R.string.progress_title),
                    progress = 0,
                    indeterminate = true
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                runQueue()
            }
        }
        return START_NOT_STICKY
    }

    private fun runQueue() {
        scope.launch {
            val albums = SplitCoordinator.pendingAlbums
            val outputUri = SplitCoordinator.pendingOutputUri
            val settings = SplitCoordinator.pendingSettings
            val results = mutableListOf<AlbumSplitResult>()
            val nm = getSystemService(NotificationManager::class.java)

            for ((index, album) in albums.withIndex()) {
                if (SplitCoordinator.cancelFlag.get()) {
                    results += AlbumSplitResult(
                        albumTitle = album.displayTitle,
                        folderName = album.folderName,
                        status = AlbumStatus.CANCELLED
                    )
                    continue
                }

                SplitCoordinator.update {
                    it.copy(
                        isRunning = true,
                        currentAlbumIndex = index + 1,
                        totalAlbums = albums.size,
                        currentAlbumTitle = album.displayTitle,
                        trackProgress = 0f,
                        overallProgress = index.toFloat() / albums.size.coerceAtLeast(1)
                    )
                }

                val result = repository.splitAlbum(
                    album = album,
                    outputRootTreeUri = outputUri,
                    settings = settings,
                    cancelled = SplitCoordinator.cancelFlag
                ) { trackLabel, trackProgress, albumProgress ->
                    val overall = (index.toFloat() + albumProgress) / albums.size.coerceAtLeast(1)
                    SplitCoordinator.update {
                        it.copy(
                            currentTrackLabel = trackLabel,
                            trackProgress = trackProgress,
                            overallProgress = overall.coerceIn(0f, 1f)
                        )
                    }
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = "${album.displayTitle} (${index + 1}/${albums.size})",
                            text = trackLabel,
                            progress = (overall * 100).toInt().coerceIn(0, 100),
                            indeterminate = false
                        )
                    )
                }
                results += result
            }

            val wasCancelled = SplitCoordinator.cancelFlag.get()
            SplitCoordinator.update {
                it.copy(
                    isRunning = false,
                    isCancelling = false,
                    isFinished = true,
                    wasCancelled = wasCancelled,
                    overallProgress = if (wasCancelled) it.overallProgress else 1f,
                    results = results
                )
            }

            nm.notify(
                NOTIFICATION_ID,
                buildFinishedNotification(
                    if (wasCancelled) getString(R.string.result_cancelled)
                    else getString(R.string.notif_finished)
                )
            )
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancelIntent = PendingIntent.getService(
            this, 1,
            Intent(this, SplitForegroundService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, FlacCueApp.SPLIT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.btn_cancel), cancelIntent)
            .build()
    }

    private fun buildFinishedNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, FlacCueApp.SPLIT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.splitter.flaccue.action.START"
        const val ACTION_CANCEL = "com.splitter.flaccue.action.CANCEL"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, SplitForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
