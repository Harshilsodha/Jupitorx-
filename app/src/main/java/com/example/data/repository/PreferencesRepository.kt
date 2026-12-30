package com.example.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GlassMode
import com.example.data.model.ReaderPaperMode
import com.example.data.model.SortDirection
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import com.example.data.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.jupitorxDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jupitorx_preferences"
)

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val skyAnimationEnabled: Boolean = true,
    val glassMode: GlassMode = GlassMode.FROSTED,
    val sortOption: SortOption = SortOption.DATE,
    val sortDirection: SortDirection = SortDirection.DESC,
    val viewMode: ViewMode = ViewMode.LIST,
    val readerPaperMode: ReaderPaperMode = ReaderPaperMode.MATCH_APP,
    val readerFontScale: Float = 1.0f,
    val readerLineSpacing: Float = 1.6f,
    val keepScreenOn: Boolean = false,
    val hasCompletedOnboarding: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SKY_ANIMATION = booleanPreferencesKey("sky_animation_enabled")
        val GLASS_MODE = stringPreferencesKey("glass_mode")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SORT_DIRECTION = stringPreferencesKey("sort_direction")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val READER_PAPER_MODE = stringPreferencesKey("reader_paper_mode")
        val READER_FONT_SCALE = floatPreferencesKey("reader_font_scale")
        val READER_LINE_SPACING = floatPreferencesKey("reader_line_spacing")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("has_completed_onboarding")
    }

    val preferencesFlow: Flow<UserPreferences> = context.jupitorxDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            skyAnimationEnabled = prefs[Keys.SKY_ANIMATION] ?: true,
            glassMode = prefs[Keys.GLASS_MODE]?.let {
                runCatching { GlassMode.valueOf(it) }.getOrNull()
            } ?: GlassMode.FROSTED,
            sortOption = prefs[Keys.SORT_OPTION]?.let {
                runCatching { SortOption.valueOf(it) }.getOrNull()
            } ?: SortOption.DATE,
            sortDirection = prefs[Keys.SORT_DIRECTION]?.let {
                runCatching { SortDirection.valueOf(it) }.getOrNull()
            } ?: SortDirection.DESC,
            viewMode = prefs[Keys.VIEW_MODE]?.let {
                runCatching { ViewMode.valueOf(it) }.getOrNull()
            } ?: ViewMode.LIST,
            readerPaperMode = prefs[Keys.READER_PAPER_MODE]?.let {
                runCatching { ReaderPaperMode.valueOf(it) }.getOrNull()
            } ?: ReaderPaperMode.MATCH_APP,
            readerFontScale = (prefs[Keys.READER_FONT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.45f),
            readerLineSpacing = (prefs[Keys.READER_LINE_SPACING] ?: 1.6f).coerceIn(1.25f, 2.0f),
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.jupitorxDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSkyAnimationEnabled(enabled: Boolean) {
        context.jupitorxDataStore.edit { it[Keys.SKY_ANIMATION] = enabled }
    }

    suspend fun setGlassMode(mode: GlassMode) {
        context.jupitorxDataStore.edit { it[Keys.GLASS_MODE] = mode.name }
    }

    suspend fun setSortOption(option: SortOption) {
        context.jupitorxDataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setSortDirection(direction: SortDirection) {
        context.jupitorxDataStore.edit { it[Keys.SORT_DIRECTION] = direction.name }
    }

    suspend fun setViewMode(mode: ViewMode) {
        context.jupitorxDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    }

    suspend fun setReaderPaperMode(mode: ReaderPaperMode) {
        context.jupitorxDataStore.edit { it[Keys.READER_PAPER_MODE] = mode.name }
    }

    suspend fun setReaderFontScale(scale: Float) {
        context.jupitorxDataStore.edit { it[Keys.READER_FONT_SCALE] = scale.coerceIn(0.8f, 1.45f) }
    }

    suspend fun setReaderLineSpacing(spacing: Float) {
        context.jupitorxDataStore.edit { it[Keys.READER_LINE_SPACING] = spacing.coerceIn(1.25f, 2.0f) }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.jupitorxDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.jupitorxDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
