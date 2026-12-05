package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CURATED_INSTANCES
import com.example.data.model.SponsorCategory
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "newtube_settings")

data class UserSettings(
    val sponsorBlockEnabled: Boolean = true,
    val enabledSponsorCategories: Set<SponsorCategory> = setOf(
        SponsorCategory.SPONSOR,
        SponsorCategory.INTRO,
        SponsorCategory.OUTRO,
        SponsorCategory.SELF_PROMO
    ),
    val deArrowEnabled: Boolean = true,
    val returnDislikeEnabled: Boolean = true,
    val hideShorts: Boolean = true,
    val autoplayNext: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val autoPip: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val instanceBaseUrl: String = CURATED_INSTANCES.first().baseUrl,
    val segmentsSkippedCount: Int = 0,
    val secondsSavedTotal: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val SPONSOR_CATEGORIES = stringSetPreferencesKey("sponsor_categories")
        val DEARROW_ENABLED = booleanPreferencesKey("dearrow_enabled")
        val RETURN_DISLIKE_ENABLED = booleanPreferencesKey("return_dislike_enabled")
        val HIDE_SHORTS = booleanPreferencesKey("hide_shorts")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play")
        val AUTO_PIP = booleanPreferencesKey("auto_pip")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val INSTANCE_URL = stringPreferencesKey("instance_url")
        val SEGMENTS_SKIPPED = intPreferencesKey("segments_skipped")
        val SECONDS_SAVED = longPreferencesKey("seconds_saved")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawCategories = prefs[Keys.SPONSOR_CATEGORIES]
        val categories = if (rawCategories == null) {
            setOf(
                SponsorCategory.SPONSOR,
                SponsorCategory.INTRO,
                SponsorCategory.OUTRO,
                SponsorCategory.SELF_PROMO
            )
        } else {
            rawCategories.mapNotNull { SponsorCategory.fromApiKey(it) }.toSet()
        }

        val themePref = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemePreference.valueOf(raw) }.getOrNull()
        } ?: ThemePreference.DARK

        UserSettings(
            sponsorBlockEnabled = prefs[Keys.SPONSOR_BLOCK_ENABLED] ?: true,
            enabledSponsorCategories = categories,
            deArrowEnabled = prefs[Keys.DEARROW_ENABLED] ?: true,
            returnDislikeEnabled = prefs[Keys.RETURN_DISLIKE_ENABLED] ?: true,
            hideShorts = prefs[Keys.HIDE_SHORTS] ?: true,
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
            backgroundPlayback = prefs[Keys.BACKGROUND_PLAY] ?: true,
            autoPip = prefs[Keys.AUTO_PIP] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            themePreference = themePref,
            instanceBaseUrl = prefs[Keys.INSTANCE_URL] ?: CURATED_INSTANCES.first().baseUrl,
            segmentsSkippedCount = prefs[Keys.SEGMENTS_SKIPPED] ?: 0,
            secondsSavedTotal = prefs[Keys.SECONDS_SAVED] ?: 0L
        )
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPONSOR_BLOCK_ENABLED] = enabled }
    }

    suspend fun toggleSponsorCategory(category: SponsorCategory) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SPONSOR_CATEGORIES]?.toMutableSet()
                ?: setOf(
                    SponsorCategory.SPONSOR.apiKey,
                    SponsorCategory.INTRO.apiKey,
                    SponsorCategory.OUTRO.apiKey,
                    SponsorCategory.SELF_PROMO.apiKey
                ).toMutableSet()
            if (current.contains(category.apiKey)) {
                current.remove(category.apiKey)
            } else {
                current.add(category.apiKey)
            }
            prefs[Keys.SPONSOR_CATEGORIES] = current
        }
    }

    suspend fun setDeArrowEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEARROW_ENABLED] = enabled }
    }

    suspend fun setReturnDislikeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RETURN_DISLIKE_ENABLED] = enabled }
    }

    suspend fun setHideShorts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_SHORTS] = enabled }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_PLAY] = enabled }
    }

    suspend fun setAutoPip(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PIP] = enabled }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME_MODE] = theme.name }
    }

    suspend fun setInstanceUrl(url: String) {
        val normalized = if (url.endsWith("/")) url else "$url/"
        context.dataStore.edit { it[Keys.INSTANCE_URL] = normalized }
    }

    suspend fun recordSkippedSegment(durationSeconds: Double) {
        context.dataStore.edit { prefs ->
            val count = (prefs[Keys.SEGMENTS_SKIPPED] ?: 0) + 1
            val saved = (prefs[Keys.SECONDS_SAVED] ?: 0L) + durationSeconds.toLong().coerceAtLeast(1L)
            prefs[Keys.SEGMENTS_SKIPPED] = count
            prefs[Keys.SECONDS_SAVED] = saved
        }
    }
}
