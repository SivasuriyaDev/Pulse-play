package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class MediaControlAction {
    TOGGLE_PLAY_PAUSE,
    NEXT,
    STOP,
}

object PlaybackControlBus {
    private val _commands = MutableSharedFlow<MediaControlAction>(extraBufferCapacity = 8)
    val commands: SharedFlow<MediaControlAction> = _commands.asSharedFlow()

    fun emit(action: MediaControlAction) {
        _commands.tryEmit(action)
    }
}

class PlaybackForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                PlaybackControlBus.emit(MediaControlAction.TOGGLE_PLAY_PAUSE)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: lastTitle
                val channel = intent.getStringExtra(EXTRA_CHANNEL) ?: lastChannel
                val pausedNow = !lastPaused
                lastPaused = pausedNow
                postForeground(title, channel, pausedNow)
                return START_NOT_STICKY
            }
            ACTION_NEXT -> {
                PlaybackControlBus.emit(MediaControlAction.NEXT)
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                PlaybackControlBus.emit(MediaControlAction.STOP)
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "YouTube Playback" }
                val channel = intent?.getStringExtra(EXTRA_CHANNEL).orEmpty().ifBlank { "Background Play" }
                val isPaused = intent?.getBooleanExtra(EXTRA_PAUSED, false) ?: false
                lastTitle = title
                lastChannel = channel
                lastPaused = isPaused
                postForeground(title, channel, isPaused)
            }
        }
        return START_NOT_STICKY
    }

    private fun postForeground(title: String, channelTitle: String, isPaused: Boolean) {
        ensureNotificationChannel()
        val notification = buildNotification(title, channelTitle, isPaused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, channelTitle: String, isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val playPauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PlaybackForegroundService::class.java).apply {
                action = ACTION_TOGGLE_PLAY_PAUSE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CHANNEL, channelTitle)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val nextIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, PlaybackForegroundService::class.java).apply {
                action = ACTION_NEXT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, PlaybackForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$channelTitle · Background Play")
            .setContentIntent(openAppIntent)
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (isPaused) "Play" else "Pause",
                playPauseIntent,
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "Next",
                nextIntent,
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Close",
                stopIntent,
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Background Playback",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Controls for background video and audio playback"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun stopSelfCleanly() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "pulseplay_media_playback"
        private const val NOTIFICATION_ID = 4102

        private const val ACTION_START = "com.example.media.ACTION_START"
        private const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.media.ACTION_TOGGLE_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.example.media.ACTION_NEXT"
        private const val ACTION_STOP = "com.example.media.ACTION_STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_CHANNEL = "extra_channel"
        private const val EXTRA_PAUSED = "extra_paused"

        @Volatile
        private var lastTitle: String = "YouTube Playback"
        @Volatile
        private var lastChannel: String = "Background Play"
        @Volatile
        private var lastPaused: Boolean = false

        fun startOrUpdate(context: Context, title: String, channelTitle: String, isPaused: Boolean = false) {
            val intent = Intent(context, PlaybackForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CHANNEL, channelTitle)
                putExtra(EXTRA_PAUSED, isPaused)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, PlaybackForegroundService::class.java))
            }
        }
    }
}
