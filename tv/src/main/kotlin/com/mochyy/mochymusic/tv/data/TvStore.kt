package com.mochyy.mochymusic.tv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mochyy.mochymusic.tv.isLowRamDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.tvDataStore by preferencesDataStore(name = "mochy_tv_lite")
private val Context.playbackDataStore by preferencesDataStore(name = "mochy_tv_playback")

class TvStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val defaultLowPower = context.isLowRamDevice()

    val settings: Flow<TvSettings> = context.tvDataStore.data.map { prefs ->
        TvSettings(
            lowPowerMode = prefs[KEY_LOW_POWER] ?: defaultLowPower,
            audioQuality = prefs[KEY_AUDIO_QUALITY]?.let { runCatching { TvAudioQuality.valueOf(it) }.getOrNull() }
                ?: if (defaultLowPower) TvAudioQuality.MEDIUM else TvAudioQuality.HIGH,
            diskCacheMb = prefs[KEY_DISK_CACHE_MB] ?: if (defaultLowPower) 64 else 128,
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
            oledBurnInShift = prefs[KEY_OLED_SHIFT] ?: true,
            eqPreset = prefs[KEY_EQ_PRESET]?.let { runCatching { TvEqPreset.valueOf(it) }.getOrNull() }
                ?: TvEqPreset.FLAT,
            spatialAudio = prefs[KEY_SPATIAL_AUDIO] ?: false,
            loudnessBoost = prefs[KEY_LOUDNESS_BOOST] ?: false,
            onboardingComplete = prefs[KEY_ONBOARDING] ?: false,
            motionEnabled = prefs[KEY_MOTION] ?: true,
            crossfadeSec = prefs[KEY_CROSSFADE_SEC] ?: if (defaultLowPower) 0 else 5,
            preferMonochrome = prefs[KEY_PREFER_MONOCHROME] ?: true,
        )
    }

    val likedTracks: Flow<List<TvTrack>> = context.tvDataStore.data.map { prefs ->
        decodeList<TvTrack>(prefs[KEY_LIKED_TRACKS])
    }

    val recentTracks: Flow<List<TvTrack>> = context.tvDataStore.data.map { prefs ->
        decodeList<TvTrack>(prefs[KEY_RECENT_TRACKS])
    }

    val recentSearches: Flow<List<String>> = context.tvDataStore.data.map { prefs ->
        decodeList<String>(prefs[KEY_RECENT_SEARCHES])
    }

    val followedArtists: Flow<List<TvSavedArtist>> = context.tvDataStore.data.map { prefs ->
        decodeList<TvSavedArtist>(prefs[KEY_FOLLOWED_ARTISTS])
    }

    val savedCollections: Flow<List<TvSavedCollection>> = context.tvDataStore.data.map { prefs ->
        decodeList<TvSavedCollection>(prefs[KEY_SAVED_COLLECTIONS])
    }

    internal suspend fun readPlaybackSnapshot(): TvPlaybackSnapshot? {
        val raw = context.playbackDataStore.data.first()[KEY_PLAYBACK_SNAPSHOT] ?: return null
        return runCatching { json.decodeFromString<TvPlaybackSnapshot>(raw) }
            .getOrNull()?.takeIf { it.currentTrack != null }
    }

    internal suspend fun savePlaybackSnapshot(snapshot: TvPlaybackSnapshot) {
        val raw = json.encodeToString(snapshot)
        context.playbackDataStore.edit { it[KEY_PLAYBACK_SNAPSHOT] = raw }
    }

    suspend fun setLowPowerMode(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_LOW_POWER] = enabled }
    }

    suspend fun completeOnboarding(lite: Boolean) {
        context.tvDataStore.edit { prefs ->
            if (prefs[KEY_ONBOARDING] == true) return@edit
            prefs[KEY_LOW_POWER] = lite
            if (prefs[KEY_AUDIO_QUALITY] == null) {
                prefs[KEY_AUDIO_QUALITY] = (if (lite) TvAudioQuality.MEDIUM else TvAudioQuality.HIGH).name
            }
            if (prefs[KEY_DISK_CACHE_MB] == null) prefs[KEY_DISK_CACHE_MB] = if (lite) 64 else 128
            prefs[KEY_ONBOARDING] = true
        }
    }

    suspend fun setMotionEnabled(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_MOTION] = enabled }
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

    suspend fun setPreferMonochrome(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_PREFER_MONOCHROME] = enabled }
    }

    suspend fun setEqPreset(preset: TvEqPreset) {
        context.tvDataStore.edit { it[KEY_EQ_PRESET] = preset.name }
    }

    suspend fun setSpatialAudio(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_SPATIAL_AUDIO] = enabled }
    }

    suspend fun setLoudnessBoost(enabled: Boolean) {
        context.tvDataStore.edit { it[KEY_LOUDNESS_BOOST] = enabled }
    }

    suspend fun setCrossfadeSec(seconds: Int) {
        context.tvDataStore.edit { it[KEY_CROSSFADE_SEC] = seconds.coerceIn(0, 12) }
    }

    suspend fun toggleLike(track: TvTrack) {
        context.tvDataStore.edit { prefs ->
            val list = decodeList<TvTrack>(prefs[KEY_LIKED_TRACKS]).toMutableList()
            val existing = list.indexOfFirst { it.id == track.id }
            if (existing >= 0) list.removeAt(existing) else list.add(0, track)
            prefs[KEY_LIKED_TRACKS] = json.encodeToString(list.take(MAX_SAVED_TRACKS))
        }
    }

    suspend fun toggleFollowArtist(artist: TvSavedArtist) {
        context.tvDataStore.edit { prefs ->
            val list = decodeList<TvSavedArtist>(prefs[KEY_FOLLOWED_ARTISTS]).toMutableList()
            val existing = list.indexOfFirst { it.id == artist.id }
            if (existing >= 0) list.removeAt(existing) else list.add(0, artist)
            prefs[KEY_FOLLOWED_ARTISTS] = json.encodeToString(list.take(MAX_SAVED_ITEMS))
        }
    }

    suspend fun toggleSaveCollection(collection: TvSavedCollection) {
        context.tvDataStore.edit { prefs ->
            val list = decodeList<TvSavedCollection>(prefs[KEY_SAVED_COLLECTIONS]).toMutableList()
            val existing = list.indexOfFirst {
                it.isAlbum == collection.isAlbum &&
                    if (collection.isAlbum) it.id == collection.id else it.id.removePrefix("VL") == collection.id.removePrefix("VL")
            }
            if (existing >= 0) list.removeAt(existing) else list.add(0, collection)
            prefs[KEY_SAVED_COLLECTIONS] = json.encodeToString(list.take(MAX_SAVED_ITEMS))
        }
    }

    internal suspend fun saveImportedPlaylist(collection: TvSavedCollection): Boolean {
        var saved = false
        context.tvDataStore.edit { prefs ->
            val list = decodeList<TvSavedCollection>(prefs[KEY_SAVED_COLLECTIONS])
            val existing = list.any { !it.isAlbum && it.id.removePrefix("VL") == collection.id }
            if (existing || list.size < MAX_SAVED_ITEMS) {
                val updated = list.filterNot { !it.isAlbum && it.id.removePrefix("VL") == collection.id }
                prefs[KEY_SAVED_COLLECTIONS] = json.encodeToString(listOf(collection) + updated)
                saved = true
            }
        }
        return saved
    }

    suspend fun recordPlayed(track: TvTrack) {
        context.tvDataStore.edit { prefs ->
            val list = decodeList<TvTrack>(prefs[KEY_RECENT_TRACKS]).filterNot { it.id == track.id }.toMutableList()
            list.add(0, track)
            prefs[KEY_RECENT_TRACKS] = json.encodeToString(list.take(MAX_RECENT_TRACKS))
        }
    }

    suspend fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.tvDataStore.edit { prefs ->
            val current = decodeList<String>(prefs[KEY_RECENT_SEARCHES])
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_SEARCHES)
            prefs[KEY_RECENT_SEARCHES] = json.encodeToString(updated)
        }
    }

    private inline fun <reified T> decodeList(raw: String?): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY_LOW_POWER = booleanPreferencesKey("low_power_mode")
        val KEY_ONBOARDING = booleanPreferencesKey("onboarding_complete")
        val KEY_MOTION = booleanPreferencesKey("motion_enabled")
        val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val KEY_DISK_CACHE_MB = intPreferencesKey("disk_cache_mb")
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEY_OLED_SHIFT = booleanPreferencesKey("oled_shift")
        val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        val KEY_SPATIAL_AUDIO = booleanPreferencesKey("spatial_audio")
        val KEY_LOUDNESS_BOOST = booleanPreferencesKey("loudness_boost")
        val KEY_CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val KEY_PREFER_MONOCHROME = booleanPreferencesKey("prefer_monochrome")
        val KEY_LIKED_TRACKS = stringPreferencesKey("liked_tracks_json")
        val KEY_RECENT_TRACKS = stringPreferencesKey("recent_tracks_json")
        val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches_json")
        val KEY_FOLLOWED_ARTISTS = stringPreferencesKey("followed_artists_json")
        val KEY_SAVED_COLLECTIONS = stringPreferencesKey("saved_collections_json")
        val KEY_PLAYBACK_SNAPSHOT = stringPreferencesKey("playback_snapshot_json")

        const val MAX_SAVED_TRACKS = 200
        const val MAX_RECENT_TRACKS = 40
        const val MAX_SAVED_ITEMS = 80
        const val MAX_SEARCHES = 12
    }
}
