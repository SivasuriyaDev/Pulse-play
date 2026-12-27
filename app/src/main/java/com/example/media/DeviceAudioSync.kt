package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

data class DeviceAudioState(
    val volumePercent: Int,
    val isMuted: Boolean,
    val currentStep: Int,
    val maxStep: Int,
)

class DeviceAudioSync(private val context: Context) {

    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastNonZeroStep: Int = ((audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15) / 2).coerceAtLeast(1)
    private var receiverRegistered = false
    private var observerRegistered = false
    private var listener: ((DeviceAudioState) -> Unit)? = null

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == ACTION_VOLUME_CHANGED || action == ACTION_STREAM_MUTE_CHANGED) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                if (streamType == AudioManager.STREAM_MUSIC) {
                    emitLatestState()
                }
            }
        }
    }

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            emitLatestState()
        }
    }

    fun readState(): DeviceAudioState {
        val am = audioManager ?: return DeviceAudioState(volumePercent = 70, isMuted = false, currentStep = 10, maxStep = 15)
        val minStep = minStreamVolume(am)
        val maxStep = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(minStep + 1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minStep, maxStep)
        val streamMuted = am.isStreamMute(AudioManager.STREAM_MUSIC)
        if (current > minStep && !streamMuted) {
            lastNonZeroStep = current
        }
        val span = (maxStep - minStep).coerceAtLeast(1)
        val percent = (((current - minStep).toFloat() / span.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        return DeviceAudioState(
            volumePercent = if (streamMuted) 0 else percent,
            isMuted = streamMuted || current <= minStep,
            currentStep = current,
            maxStep = maxStep,
        )
    }

    fun setVolumePercent(percent: Int, showSystemUi: Boolean = false): DeviceAudioState {
        val am = audioManager ?: return readState()
        val clampedPercent = percent.coerceIn(0, 100)
        val minStep = minStreamVolume(am)
        val maxStep = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(minStep + 1)
        val span = (maxStep - minStep).coerceAtLeast(1)
        val targetStep = minStep + ((clampedPercent / 100f) * span).roundToInt()
        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0

        if (targetStep > minStep) {
            lastNonZeroStep = targetStep
            if (am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
        }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep.coerceIn(minStep, maxStep), flags)
        if (targetStep <= minStep && !am.isStreamMute(AudioManager.STREAM_MUSIC)) {
            runCatching {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            }
        }
        return readState()
    }

    fun setMuted(muted: Boolean, showSystemUi: Boolean = false): DeviceAudioState {
        val am = audioManager ?: return readState()
        val minStep = minStreamVolume(am)
        val maxStep = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(minStep + 1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minStep, maxStep)
        val flags = if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0

        if (muted) {
            if (current > minStep) {
                lastNonZeroStep = current
            }
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, flags)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) > minStep) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, minStep, flags)
            }
        } else {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, flags)
            val after = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (after <= minStep) {
                val restore = lastNonZeroStep.coerceIn(minStep + 1, maxStep)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, restore, flags)
            }
        }
        return readState()
    }

    fun toggleMute(showSystemUi: Boolean = false): DeviceAudioState {
        val current = readState()
        return setMuted(!current.isMuted, showSystemUi = showSystemUi)
    }

    fun startObserving(onChanged: (DeviceAudioState) -> Unit) {
        listener = onChanged
        onChanged(readState())

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(ACTION_STREAM_MUTE_CHANGED)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    volumeReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED,
                )
                receiverRegistered = true
            }
        }
        if (!observerRegistered) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    Settings.System.CONTENT_URI,
                    true,
                    settingsObserver,
                )
                observerRegistered = true
            }
        }
    }

    fun stopObserving() {
        listener = null
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(volumeReceiver) }
            receiverRegistered = false
        }
        if (observerRegistered) {
            runCatching { context.contentResolver.unregisterContentObserver(settingsObserver) }
            observerRegistered = false
        }
    }

    private fun emitLatestState() {
        listener?.invoke(readState())
    }

    private fun minStreamVolume(am: AudioManager): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        } else {
            0
        }
    }

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
