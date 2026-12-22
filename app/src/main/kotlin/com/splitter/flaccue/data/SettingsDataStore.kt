package com.splitter.flaccue.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.FilenameTemplate
import com.splitter.flaccue.cue.PregapMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "flaccue_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val COMPRESSION_LEVEL = intPreferencesKey("compression_level")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val PREGAP_MODE = stringPreferencesKey("pregap_mode")
        val SAVE_HTOA = booleanPreferencesKey("save_htoa")
        val ENCODING = stringPreferencesKey("cue_encoding")
        val DEFAULT_OUTPUT_URI = stringPreferencesKey("default_output_uri")
        val DEFAULT_OUTPUT_LABEL = stringPreferencesKey("default_output_label")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val preferences: Flow<AppPreferences> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences())
            else throw exception
        }
        .map { prefs ->
            AppPreferences(
                compressionLevel = (prefs[Keys.COMPRESSION_LEVEL] ?: 5).coerceIn(0, 8),
                filenameTemplate = prefs[Keys.FILENAME_TEMPLATE]
                    ?.takeIf { it.isNotBlank() } ?: FilenameTemplate.DEFAULT_TEMPLATE,
                pregapMode = prefs[Keys.PREGAP_MODE]
                    ?.let { runCatching { PregapMode.valueOf(it) }.getOrNull() }
                    ?: PregapMode.APPEND_TO_PREVIOUS,
                saveHtoa = prefs[Keys.SAVE_HTOA] ?: true,
                encoding = prefs[Keys.ENCODING]
                    ?.let { runCatching { CueEncoding.valueOf(it) }.getOrNull() }
                    ?: CueEncoding.AUTO,
                defaultOutputUri = prefs[Keys.DEFAULT_OUTPUT_URI]?.takeIf { it.isNotBlank() },
                defaultOutputLabel = prefs[Keys.DEFAULT_OUTPUT_LABEL]?.takeIf { it.isNotBlank() },
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
                language = prefs[Keys.APP_LANGUAGE]
                    ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                    ?: AppLanguage.SYSTEM
            )
        }

    suspend fun setCompressionLevel(level: Int) {
        context.settingsDataStore.edit { it[Keys.COMPRESSION_LEVEL] = level.coerceIn(0, 8) }
    }

    suspend fun setFilenameTemplate(template: String) {
        context.settingsDataStore.edit {
            it[Keys.FILENAME_TEMPLATE] = template.ifBlank { FilenameTemplate.DEFAULT_TEMPLATE }
        }
    }

    suspend fun setPregapMode(mode: PregapMode) {
        context.settingsDataStore.edit { it[Keys.PREGAP_MODE] = mode.name }
    }

    suspend fun setSaveHtoa(saveHtoa: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAVE_HTOA] = saveHtoa }
    }

    suspend fun setEncoding(encoding: CueEncoding) {
        context.settingsDataStore.edit { it[Keys.ENCODING] = encoding.name }
    }

    suspend fun setDefaultOutputFolder(uri: Uri?, label: String?) {
        context.settingsDataStore.edit {
            if (uri == null) {
                it.remove(Keys.DEFAULT_OUTPUT_URI)
                it.remove(Keys.DEFAULT_OUTPUT_LABEL)
            } else {
                it[Keys.DEFAULT_OUTPUT_URI] = uri.toString()
                it[Keys.DEFAULT_OUTPUT_LABEL] = label ?: uri.lastPathSegment.orEmpty()
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }
}
