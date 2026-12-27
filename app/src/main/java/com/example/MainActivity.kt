package com.example

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.MediaControlAction
import com.example.media.PlaybackControlBus
import com.example.model.AppTab
import com.example.ui.PulsePlayApp
import com.example.ui.PulsePlayViewModel
import com.example.ui.theme.PulsePlayTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PulsePlayViewModel by viewModels()
    private val isInPipModeState = mutableStateOf(false)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> PlaybackControlBus.emit(MediaControlAction.TOGGLE_PLAY_PAUSE)
                ACTION_PIP_NEXT -> PlaybackControlBus.emit(MediaControlAction.NEXT)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val filter = IntentFilter().apply {
                addAction(ACTION_PIP_PLAY_PAUSE)
                addAction(ACTION_PIP_NEXT)
            }
            ContextCompat.registerReceiver(
                this,
                pipActionReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val forceDarkSystemBars = uiState.isDarkTheme ||
                uiState.selectedTab == AppTab.SHORTS ||
                (uiState.activeVideoId != null && uiState.isPlayerExpanded)
            LaunchedEffect(forceDarkSystemBars) {
                if (forceDarkSystemBars) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                    window.isStatusBarContrastEnforced = false
                }
            }

            val shouldAutoPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                uiState.activeVideoId != null &&
                uiState.autoPipEnabled &&
                !uiState.audioOnlyMode &&
                !uiState.isPlaybackPaused &&
                (uiState.isPlayerExpanded || uiState.selectedTab != AppTab.SHORTS)

            LaunchedEffect(shouldAutoPip, uiState.isPlaybackPaused) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching {
                        setPictureInPictureParams(
                            buildPipParams(
                                autoEnter = shouldAutoPip,
                                isPaused = uiState.isPlaybackPaused,
                            ),
                        )
                    }
                }
            }

            PulsePlayTheme(darkTheme = uiState.isDarkTheme) {
                PulsePlayApp(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState.value,
                )
            }
        }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { unregisterReceiver(pipActionReceiver) }
        }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            val state = viewModel.uiState.value
            val shouldAutoPip = state.activeVideoId != null &&
                state.autoPipEnabled &&
                !state.audioOnlyMode &&
                !state.isPlaybackPaused &&
                (state.isPlayerExpanded || state.selectedTab != AppTab.SHORTS)
            if (shouldAutoPip) {
                runCatching {
                    enterPictureInPictureMode(
                        buildPipParams(
                            autoEnter = true,
                            isPaused = state.isPlaybackPaused,
                        ),
                    )
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
        if (!isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.CREATED) {
            val pm = getSystemService(android.os.PowerManager::class.java)
            val isScreenOn = pm?.isInteractive ?: true
            val backgroundAllowed = viewModel.uiState.value.backgroundPlayEnabled
            if (isScreenOn || !backgroundAllowed) {
                viewModel.pausePlayback()
            }
        }
    }

    fun enterSystemPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val isPaused = viewModel.uiState.value.isPlaybackPaused
            runCatching {
                val entered = enterPictureInPictureMode(
                    buildPipParams(
                        autoEnter = viewModel.uiState.value.autoPipEnabled,
                        isPaused = isPaused,
                    ),
                )
                if (entered) {
                    isInPipModeState.value = true
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(autoEnter: Boolean, isPaused: Boolean): PictureInPictureParams {
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
            ),
            if (isPaused) "Play" else "Pause",
            if (isPaused) "Play video" else "Pause video",
            playPauseIntent,
        )
        val nextIntent = PendingIntent.getBroadcast(
            this,
            102,
            Intent(ACTION_PIP_NEXT).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Next",
            "Play next video",
            nextIntent,
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(playPauseAction, nextAction))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(false)
        }
        return builder.build()
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.example.ACTION_PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.example.ACTION_PIP_NEXT"
    }
}
