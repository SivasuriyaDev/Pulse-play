package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.MainActivity
import com.example.R
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

enum class MediaControlAction {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    NEXT,
    STOP,
}

object PlaybackControlBus {
    private val _commands = MutableSharedFlow<MediaControlAction>(extraBufferCapacity = 16)
    val commands: SharedFlow<MediaControlAction> = _commands.asSharedFlow()

    fun emit(action: MediaControlAction) {
        _commands.tryEmit(action)
    }
}

class PlaybackForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var artworkJob: Job? = null
    private var loadedArtworkUrl: String = ""
    private var loadedArtworkBitmap: Bitmap? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                PlaybackControlBus.emit(MediaControlAction.PAUSE)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                PlaybackControlBus.emit(MediaControlAction.PAUSE)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulsePlay::BackgroundPlaybackLock")
            ?.apply { setReferenceCounted(false) }

        mediaSession = MediaSession(this, "PulsePlayMediaSession").apply {
            @Suppress("DEPRECATION")
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() {
                        PlaybackControlBus.emit(MediaControlAction.PLAY)
                        lastPaused = false
                        updateMediaSessionAndNotification()
                    }

                    override fun onPause() {
                        PlaybackControlBus.emit(MediaControlAction.PAUSE)
                        lastPaused = true
                        updateMediaSessionAndNotification()
                    }

                    override fun onSkipToNext() {
                        PlaybackControlBus.emit(MediaControlAction.NEXT)
                    }

                    override fun onStop() {
                        PlaybackControlBus.emit(MediaControlAction.STOP)
                        stopSelfCleanly()
                    }
                },
            )
            isActive = true
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                val nextPaused = !lastPaused
                lastPaused = nextPaused
                PlaybackControlBus.emit(
                    if (nextPaused) MediaControlAction.PAUSE else MediaControlAction.PLAY,
                )
                updateMediaSessionAndNotification()
                return START_NOT_STICKY
            }
            ACTION_PLAY -> {
                lastPaused = false
                PlaybackControlBus.emit(MediaControlAction.PLAY)
                updateMediaSessionAndNotification()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                lastPaused = true
                PlaybackControlBus.emit(MediaControlAction.PAUSE)
                updateMediaSessionAndNotification()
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
                val artworkUrl = intent?.getStringExtra(EXTRA_ARTWORK_URL).orEmpty()
                val isPaused = intent?.getBooleanExtra(EXTRA_PAUSED, false) ?: false
                lastTitle = title
                lastChannel = channel
                lastPaused = isPaused
                if (artworkUrl.isNotBlank() && artworkUrl != loadedArtworkUrl) {
                    loadedArtworkUrl = artworkUrl
                    loadedArtworkBitmap = null
                    fetchArtworkAsync(artworkUrl)
                }
                updateMediaSessionAndNotification()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        artworkJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        abandonAudioFocus()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun fetchArtworkAsync(url: String) {
        artworkJob?.cancel()
        artworkJob = serviceScope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                val loader = ImageLoader(applicationContext)
                val request = ImageRequest.Builder(applicationContext)
                    .data(url)
                    .allowHardware(false)
                    .size(512, 512)
                    .build()
                val result = loader.execute(request)
                (result as? SuccessResult)?.drawable?.let { drawable ->
                    (drawable as? BitmapDrawable)?.bitmap
                }
            }.getOrNull()
            if (bitmap != null && loadedArtworkUrl == url) {
                loadedArtworkBitmap = bitmap
                serviceScope.launch(Dispatchers.Main.immediate) {
                    updateMediaSessionAndNotification()
                }
            }
        }
    }

    private fun updateMediaSessionAndNotification() {
        if (!lastPaused) {
            requestMediaAudioFocus()
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }

        val session = mediaSession
        if (session != null) {
            val metadataBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, lastTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, lastChannel)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, lastTitle)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, lastChannel)
            loadedArtworkBitmap?.let { bmp ->
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, bmp)
            }
            session.setMetadata(metadataBuilder.build())

            val stateCode = if (lastPaused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_STOP
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(stateCode, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (lastPaused) 0f else 1f)
                    .build(),
            )
            session.isActive = true
        }

        postForeground(lastTitle, lastChannel, lastPaused, loadedArtworkBitmap)
    }

    private fun postForeground(
        title: String,
        channelTitle: String,
        isPaused: Boolean,
        artwork: Bitmap?,
    ) {
        ensureNotificationChannel()
        val notification = buildNotification(title, channelTitle, isPaused, artwork)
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

    private fun buildNotification(
        title: String,
        channelTitle: String,
        isPaused: Boolean,
        artwork: Bitmap?,
    ): Notification {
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
                action = if (isPaused) ACTION_PLAY else ACTION_PAUSE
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

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(channelTitle)
            .setSubText("Background Play")
            .setContentIntent(openAppIntent)
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        this,
                        if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                    ),
                    if (isPaused) "Play" else "Pause",
                    playPauseIntent,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_next),
                    "Next",
                    nextIntent,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Close",
                    stopIntent,
                ).build(),
            )

        artwork?.let { builder.setLargeIcon(it) }

        val style = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            style.setMediaSession(token)
        }
        builder.style = style

        return builder.build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Background & Lockscreen Playback",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Controls for background and lockscreen media playback"
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun requestMediaAudioFocus() {
        if (hasAudioFocus) return
        val am = audioManager ?: return
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
                .also { audioFocusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusListener)
        }
        hasAudioFocus = false
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun stopSelfCleanly() {
        releaseWakeLock()
        abandonAudioFocus()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "pulseplay_media_playback_v2"
        private const val NOTIFICATION_ID = 4102

        private const val ACTION_START = "com.example.media.ACTION_START"
        private const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.media.ACTION_TOGGLE_PLAY_PAUSE"
        private const val ACTION_PLAY = "com.example.media.ACTION_PLAY"
        private const val ACTION_PAUSE = "com.example.media.ACTION_PAUSE"
        private const val ACTION_NEXT = "com.example.media.ACTION_NEXT"
        private const val ACTION_STOP = "com.example.media.ACTION_STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_CHANNEL = "extra_channel"
        private const val EXTRA_ARTWORK_URL = "extra_artwork_url"
        private const val EXTRA_PAUSED = "extra_paused"

        @Volatile
        private var lastTitle: String = "YouTube Playback"
        @Volatile
        private var lastChannel: String = "Background Play"
        @Volatile
        private var lastPaused: Boolean = false

        fun startOrUpdate(
            context: Context,
            title: String,
            channelTitle: String,
            artworkUrl: String = "",
            isPaused: Boolean = false,
        ) {
            val intent = Intent(context, PlaybackForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CHANNEL, channelTitle)
                putExtra(EXTRA_ARTWORK_URL, artworkUrl)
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
