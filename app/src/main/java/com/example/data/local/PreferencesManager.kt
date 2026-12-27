package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pulseDataStore: DataStore<Preferences> by preferencesDataStore(name = "pulseplay_prefs")

class PreferencesManager(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTOPLAY_ENABLED = booleanPreferencesKey("autoplay_enabled")
        val PRIVACY_ENHANCED_EMBED = booleanPreferencesKey("privacy_enhanced_embed")
        val AD_BLOCKER_ENABLED = booleanPreferencesKey("ad_blocker_enabled")
        val FEED_ADS_BLOCKED = intPreferencesKey("feed_ads_blocked")
        val BACKGROUND_PLAY_ENABLED = booleanPreferencesKey("background_play_enabled")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")
        val SMART_AUTO_QUEUE_ENABLED = booleanPreferencesKey("smart_auto_queue_enabled")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    }

    val darkTheme: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.DARK_THEME] ?: true }
    val autoplayEnabled: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.AUTOPLAY_ENABLED] ?: true }
    val privacyEnhancedEmbed: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.PRIVACY_ENHANCED_EMBED] ?: true }
    val adBlockerEnabled: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.AD_BLOCKER_ENABLED] ?: true }
    val feedAdsBlocked: Flow<Int> = context.pulseDataStore.data.map { it[Keys.FEED_ADS_BLOCKED] ?: 0 }
    val backgroundPlayEnabled: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.BACKGROUND_PLAY_ENABLED] ?: true }
    val autoPipEnabled: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.AUTO_PIP_ENABLED] ?: true }
    val smartAutoQueueEnabled: Flow<Boolean> = context.pulseDataStore.data.map { it[Keys.SMART_AUTO_QUEUE_ENABLED] ?: true }
    val playbackSpeed: Flow<Float> = context.pulseDataStore.data.map { it[Keys.PLAYBACK_SPEED] ?: 1.0f }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.AUTOPLAY_ENABLED] = enabled }
    }

    suspend fun setAdBlockerEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.AD_BLOCKER_ENABLED] = enabled }
    }

    suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.BACKGROUND_PLAY_ENABLED] = enabled }
    }

    suspend fun setAutoPipEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.AUTO_PIP_ENABLED] = enabled }
    }

    suspend fun setSmartAutoQueueEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.SMART_AUTO_QUEUE_ENABLED] = enabled }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.pulseDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 4.0f) }
    }

    suspend fun incrementFeedAdsSkipped(count: Int) {
        if (count <= 0) return
        context.pulseDataStore.edit { prefs ->
            val current = prefs[Keys.FEED_ADS_BLOCKED] ?: 0
            prefs[Keys.FEED_ADS_BLOCKED] = current + count
        }
    }
}
