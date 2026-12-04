package com.mochyy.mochymusic.tv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mochyy.mochymusic.tv.isLowRamDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.tvDataStore by preferencesDataStore(name = "mochy_tv_lite")

class TvStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val defaultLowPower = context.isLowRamDevice()

    val settings: Flow<TvSettings> = context.tvDataStore.data.map { prefs ->
        TvSettings(
            lowPowerMode = prefs[KEY_LOW_POWER] ?: defaultLowPower,
            audioQuality = prefs[KEY_AUDIO_QUALITY]?.let { runCatching { TvAudioQuality.valueOf(it) }.getOrNull() }
                ?: TvAudioQuality.MEDIUM,
            diskCacheMb = prefs[KEY_DISK_CACHE_MB] ?: if (defaultLowPower) 64 else 128,
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
            oledBurnInShift = prefs[KEY_OLED_SHIFT] ?: true,
        )
    }

    val likedTracks: Flow<List<TvTrack>> = context.tvDataStore.data.map { prefs ->
        decodeTrackList(prefs[KEY_LIKED_TRACKS])
    }

    val recentTracks: Flow<List<TvTrack>> = context.tvDataStore.data.map { prefs ->
        decodeTrackList(prefs[KEY_RECENT_TRACKS])
    }

    val recentSearches: Flow<List<String>> = context.tvDataStore.data.map { prefs ->
        prefs[KEY_RECENT_SEARCHES]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
        }.orEmpty()
    }

    suspend fun setLowPowerMode(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_LOW_POWER] = enabled }
    }

    suspend fun setAudioQuality(quality: TvAudioQuality) {
        context.tvDataStore.edit { it[KEY_AUDIO_QUALITY] = quality.name }
    }

    suspend fun setDiskCacheMb(mb: Int) {
        context.tvDataStore.edit { it[KEY_DISK_CACHE_MB] = mb }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setOledShift(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_OLED_SHIFT] = enabled }
    }

    suspend fun toggleLike(track: TvTrack) {
        context.tvDataStore.edit { prefs ->
            val list = decodeTrackList(prefs[KEY_LIKED_TRACKS]).toMutableList()
            val existing = list.indexOfFirst { it.id == track.id }
            if (existing >= 0) list.removeAt(existing) else list.add(0, track)
            prefs[KEY_LIKED_TRACKS] = json.encodeToString(list.take(MAX_SAVED_TRACKS))
        }
    }

    suspend fun recordPlayed(track: TvTrack) {
        context.tvDataStore.edit { prefs ->
            val list = decodeTrackList(prefs[KEY_RECENT_TRACKS]).filterNot { it.id == track.id }.toMutableList()
            list.add(0, track)
            prefs[KEY_RECENT_TRACKS] = json.encodeToString(list.take(MAX_RECENT_TRACKS))
        }
    }

    suspend fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.tvDataStore.edit { prefs ->
            val current = prefs[KEY_RECENT_SEARCHES]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
            }.orEmpty()
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_SEARCHES)
            prefs[KEY_RECENT_SEARCHES] = json.encodeToString(updated)
        }
    }

    private fun decodeTrackList(raw: String?): List<TvTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<TvTrack>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY_LOW_POWER = booleanPreferencesKey("low_power_mode")
        val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val KEY_DISK_CACHE_MB = intPreferencesKey("disk_cache_mb")
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEY_OLED_SHIFT = booleanPreferencesKey("oled_shift")
        val KEY_LIKED_TRACKS = stringPreferencesKey("liked_tracks_json")
        val KEY_RECENT_TRACKS = stringPreferencesKey("recent_tracks_json")
        val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches_json")

        const val MAX_SAVED_TRACKS = 200
        const val MAX_RECENT_TRACKS = 40
        const val MAX_SEARCHES = 12
    }
}
