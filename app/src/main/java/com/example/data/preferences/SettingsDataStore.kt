package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cineStreamDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinestream_settings")

data class AppSettings(
    val defaultQuality: String = "1080p",
    val preferredSubtitleCode: String = "en",
    val autoPlayNextEpisode: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val subtitleDelayMs: Long = 0L,
    val subtitleTextScale: Float = 1.0f,
    val wifiOnlyHighQuality: Boolean = false,
    val downloadFolderUri: String = "",
    val downloadFolderLabel: String = "Downloads › CineStream",
    val githubUpdateRepo: String = "",
    val skippedUpdateVersion: String = "",
    val autoCheckUpdates: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val PREFERRED_SUBTITLE_CODE = stringPreferencesKey("preferred_subtitle_code")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val SUBTITLE_DELAY_MS = longPreferencesKey("subtitle_delay_ms")
        val SUBTITLE_TEXT_SCALE = floatPreferencesKey("subtitle_text_scale")
        val WIFI_ONLY_HD = booleanPreferencesKey("wifi_only_hd")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val GITHUB_UPDATE_REPO = stringPreferencesKey("github_update_repo")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    }

    val settingsFlow: Flow<AppSettings> = context.cineStreamDataStore.data.map { prefs ->
        AppSettings(
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: "1080p",
            preferredSubtitleCode = prefs[Keys.PREFERRED_SUBTITLE_CODE] ?: "en",
            autoPlayNextEpisode = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_PLAYBACK_SPEED] ?: 1.0f,
            subtitleDelayMs = prefs[Keys.SUBTITLE_DELAY_MS] ?: 0L,
            subtitleTextScale = prefs[Keys.SUBTITLE_TEXT_SCALE] ?: 1.0f,
            wifiOnlyHighQuality = prefs[Keys.WIFI_ONLY_HD] ?: false,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            downloadFolderLabel = prefs[Keys.DOWNLOAD_FOLDER_LABEL] ?: "Downloads › CineStream",
            githubUpdateRepo = prefs[Keys.GITHUB_UPDATE_REPO] ?: "",
            skippedUpdateVersion = prefs[Keys.SKIPPED_UPDATE_VERSION] ?: "",
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true
        )
    }

    suspend fun setDefaultQuality(quality: String) {
        context.cineStreamDataStore.edit { it[Keys.DEFAULT_QUALITY] = quality }
    }

    suspend fun setPreferredSubtitleCode(code: String) {
        context.cineStreamDataStore.edit { it[Keys.PREFERRED_SUBTITLE_CODE] = code }
    }

    suspend fun setAutoPlayNextEpisode(enabled: Boolean) {
        context.cineStreamDataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.cineStreamDataStore.edit { it[Keys.DEFAULT_PLAYBACK_SPEED] = speed }
    }

    suspend fun setSubtitleDelayMs(delayMs: Long) {
        context.cineStreamDataStore.edit { it[Keys.SUBTITLE_DELAY_MS] = delayMs }
    }

    suspend fun setSubtitleTextScale(scale: Float) {
        context.cineStreamDataStore.edit { it[Keys.SUBTITLE_TEXT_SCALE] = scale }
    }

    suspend fun setWifiOnlyHighQuality(enabled: Boolean) {
        context.cineStreamDataStore.edit { it[Keys.WIFI_ONLY_HD] = enabled }
    }

    suspend fun setDownloadFolder(uri: String, label: String) {
        context.cineStreamDataStore.edit {
            it[Keys.DOWNLOAD_FOLDER_URI] = uri
            it[Keys.DOWNLOAD_FOLDER_LABEL] = label
        }
    }

    suspend fun setGithubUpdateRepo(repo: String) {
        context.cineStreamDataStore.edit { it[Keys.GITHUB_UPDATE_REPO] = repo.trim() }
    }

    suspend fun setSkippedUpdateVersion(version: String) {
        context.cineStreamDataStore.edit { it[Keys.SKIPPED_UPDATE_VERSION] = version.trim() }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.cineStreamDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }
}
