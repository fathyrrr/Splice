package com.splice.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.spliceDataStore: DataStore<Preferences> by preferencesDataStore(name = "splice_settings")

enum class OutputFolderPreset(val label: String, val relativePath: String) {
    DOWNLOAD_SPLICE("Download/Splice", "Download/Splice"),
    MUSIC_SPLICE("Music/Splice", "Music/Splice"),
    MOVIES_SPLICE("Movies/Splice", "Movies/Splice");

    companion object {
        fun fromKey(value: String?): OutputFolderPreset =
            entries.firstOrNull { it.name == value } ?: DOWNLOAD_SPLICE
    }
}

enum class SourceRuleMode(val label: String) {
    AUTO_MP3("Default Audio MP3 192 kbps"),
    AUTO_MP4("Default Video MP4 720p"),
    MANUAL("Tanya format di Share Sheet");

    companion object {
        fun fromKey(value: String?, fallback: SourceRuleMode): SourceRuleMode =
            entries.firstOrNull { it.name == value } ?: fallback
    }
}

data class SpliceSettings(
    val outputFolder: OutputFolderPreset = OutputFolderPreset.DOWNLOAD_SPLICE,
    val autoDowngradeOnLowStorage: Boolean = true,
    val autoQueueWhenOffline: Boolean = true,
    val wifiOnlyQueue: Boolean = false,
    val youtubeRule: SourceRuleMode = SourceRuleMode.AUTO_MP3,
    val tiktokAndIgRule: SourceRuleMode = SourceRuleMode.AUTO_MP4,
    val facebookAndGenericRule: SourceRuleMode = SourceRuleMode.MANUAL,
    val customOutputTreeUri: String? = null
)

class SplicePreferences(private val context: Context) {

    private object Keys {
        val OUTPUT_FOLDER = stringPreferencesKey("output_folder")
        val AUTO_DOWNGRADE = booleanPreferencesKey("auto_downgrade_low_storage")
        val AUTO_QUEUE_OFFLINE = booleanPreferencesKey("auto_queue_offline")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_queue")
        val YOUTUBE_RULE = stringPreferencesKey("rule_youtube")
        val TIKTOK_IG_RULE = stringPreferencesKey("rule_tiktok_ig")
        val FB_GENERIC_RULE = stringPreferencesKey("rule_fb_generic")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
    }

    val settings: Flow<SpliceSettings> = context.spliceDataStore.data.map { prefs ->
        SpliceSettings(
            outputFolder = OutputFolderPreset.fromKey(prefs[Keys.OUTPUT_FOLDER]),
            autoDowngradeOnLowStorage = prefs[Keys.AUTO_DOWNGRADE] ?: true,
            autoQueueWhenOffline = prefs[Keys.AUTO_QUEUE_OFFLINE] ?: true,
            wifiOnlyQueue = prefs[Keys.WIFI_ONLY] ?: false,
            youtubeRule = SourceRuleMode.fromKey(prefs[Keys.YOUTUBE_RULE], SourceRuleMode.AUTO_MP3),
            tiktokAndIgRule = SourceRuleMode.fromKey(prefs[Keys.TIKTOK_IG_RULE], SourceRuleMode.AUTO_MP4),
            facebookAndGenericRule = SourceRuleMode.fromKey(prefs[Keys.FB_GENERIC_RULE], SourceRuleMode.MANUAL),
            customOutputTreeUri = prefs[Keys.CUSTOM_TREE_URI]
        )
    }

    suspend fun setOutputFolder(preset: OutputFolderPreset) {
        context.spliceDataStore.edit { it[Keys.OUTPUT_FOLDER] = preset.name }
    }

    suspend fun setCustomTreeUri(uri: String?) {
        context.spliceDataStore.edit {
            if (uri == null) it.remove(Keys.CUSTOM_TREE_URI) else it[Keys.CUSTOM_TREE_URI] = uri
        }
    }

    suspend fun setAutoDowngradeOnLowStorage(enabled: Boolean) {
        context.spliceDataStore.edit { it[Keys.AUTO_DOWNGRADE] = enabled }
    }

    suspend fun setAutoQueueWhenOffline(enabled: Boolean) {
        context.spliceDataStore.edit { it[Keys.AUTO_QUEUE_OFFLINE] = enabled }
    }

    suspend fun setWifiOnlyQueue(enabled: Boolean) {
        context.spliceDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun cycleYouTubeRule(current: SourceRuleMode) {
        context.spliceDataStore.edit { it[Keys.YOUTUBE_RULE] = nextRule(current).name }
    }

    suspend fun cycleTikTokIgRule(current: SourceRuleMode) {
        context.spliceDataStore.edit { it[Keys.TIKTOK_IG_RULE] = nextRule(current).name }
    }

    suspend fun cycleFbGenericRule(current: SourceRuleMode) {
        context.spliceDataStore.edit { it[Keys.FB_GENERIC_RULE] = nextRule(current).name }
    }

    private fun nextRule(current: SourceRuleMode): SourceRuleMode {
        val entries = SourceRuleMode.entries
        return entries[(current.ordinal + 1) % entries.size]
    }
}
