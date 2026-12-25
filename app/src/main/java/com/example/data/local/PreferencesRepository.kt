package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.BubbleColorPreset
import com.example.model.ThemeMode
import com.example.model.TranslationDirection
import com.example.model.TranslationStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "screenlingo_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_DIRECTION = stringPreferencesKey("default_direction")
        val TRANSLATION_STYLE = stringPreferencesKey("translation_style")
        val BUBBLE_SIZE_DP = intPreferencesKey("bubble_size_dp")
        val BUBBLE_OPACITY = floatPreferencesKey("bubble_opacity")
        val BUBBLE_COLOR = stringPreferencesKey("bubble_color")
        val AUTO_SNAP = booleanPreferencesKey("auto_snap")
        val REELS_AUTO_CAPTURE = booleanPreferencesKey("reels_auto_capture")
        val REELS_INTERVAL_SEC = intPreferencesKey("reels_interval_sec")
        val FULLSCREEN_DEFAULT = booleanPreferencesKey("fullscreen_default")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            defaultDirection = prefs[Keys.DEFAULT_DIRECTION]?.let {
                runCatching { TranslationDirection.valueOf(it) }.getOrNull()
            } ?: TranslationDirection.AUTO,
            translationStyle = prefs[Keys.TRANSLATION_STYLE]?.let {
                runCatching { TranslationStyle.valueOf(it) }.getOrNull()
            } ?: TranslationStyle.CONVERSATIONAL,
            bubbleSizeDp = (prefs[Keys.BUBBLE_SIZE_DP] ?: 56).coerceIn(48, 72),
            bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 0.94f).coerceIn(0.45f, 1.0f),
            bubbleColorPreset = prefs[Keys.BUBBLE_COLOR]?.let {
                runCatching { BubbleColorPreset.valueOf(it) }.getOrNull()
            } ?: BubbleColorPreset.CYAN_INDIGO,
            autoSnapToEdge = prefs[Keys.AUTO_SNAP] ?: true,
            reelsAutoCaptureEnabled = prefs[Keys.REELS_AUTO_CAPTURE] ?: false,
            reelsCaptureIntervalSec = (prefs[Keys.REELS_INTERVAL_SEC] ?: 3).coerceIn(2, 10),
            fullScreenOverlayDefault = prefs[Keys.FULLSCREEN_DEFAULT] ?: false,
            saveHistoryEnabled = prefs[Keys.SAVE_HISTORY] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultDirection(direction: TranslationDirection) {
        context.dataStore.edit { it[Keys.DEFAULT_DIRECTION] = direction.name }
    }

    suspend fun setTranslationStyle(style: TranslationStyle) {
        context.dataStore.edit { it[Keys.TRANSLATION_STYLE] = style.name }
    }

    suspend fun setBubbleSizeDp(sizeDp: Int) {
        context.dataStore.edit { it[Keys.BUBBLE_SIZE_DP] = sizeDp.coerceIn(48, 72) }
    }

    suspend fun setBubbleOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.BUBBLE_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setBubbleColorPreset(preset: BubbleColorPreset) {
        context.dataStore.edit { it[Keys.BUBBLE_COLOR] = preset.name }
    }

    suspend fun setAutoSnapToEdge(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SNAP] = enabled }
    }

    suspend fun setReelsAutoCapture(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REELS_AUTO_CAPTURE] = enabled }
    }

    suspend fun setReelsIntervalSec(seconds: Int) {
        context.dataStore.edit { it[Keys.REELS_INTERVAL_SEC] = seconds.coerceIn(2, 10) }
    }

    suspend fun setFullScreenDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FULLSCREEN_DEFAULT] = enabled }
    }

    suspend fun setSaveHistoryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAVE_HISTORY] = enabled }
    }
}
