package com.mochyy.mochymusic.modules

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.MonochromeSongsDayKey
import com.mochyy.mochymusic.constants.MonochromeSongsTodayKey
import com.mochyy.mochymusic.constants.MonochromeSupportShownDayKey
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.TimeZone

// monochrome is free to use but not to run, so the day's fifteenth song from it brings up its support sheet, once that day
object MonochromeSupport {
    private const val SongsPerDay = 15
    private const val DayMs = 86_400_000L

    /** someone tapped "Support Monochrome" somewhere, the app's sheet host shows it and puts this back */
    val asked = MutableStateFlow(false)

    // today as a day number in the phone's own time zone, so the count starts over at the user's midnight
    fun today(now: Long = System.currentTimeMillis()): Long = (now + TimeZone.getDefault().getOffset(now)) / DayMs

    suspend fun countSong(dataStore: DataStore<Preferences>) {
        val day = today()
        dataStore.edit { prefs ->
            val sofar = if (prefs[MonochromeSongsDayKey] == day) prefs[MonochromeSongsTodayKey] ?: 0 else 0
            prefs[MonochromeSongsDayKey] = day
            prefs[MonochromeSongsTodayKey] = sofar + 1
        }
    }

    fun isDue(prefs: Preferences): Boolean {
        val day = today()
        return prefs[MonochromeSongsDayKey] == day &&
            (prefs[MonochromeSongsTodayKey] ?: 0) >= SongsPerDay &&
            prefs[MonochromeSupportShownDayKey] != day
    }

    suspend fun markShown(dataStore: DataStore<Preferences>) {
        dataStore.edit { it[MonochromeSupportShownDayKey] = today() }
    }
}
