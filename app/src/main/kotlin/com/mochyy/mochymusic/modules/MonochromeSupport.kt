package com.mochyy.mochymusic.modules

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.MonochromeSongsDayKey
import com.mochyy.mochymusic.constants.MonochromeSongsTodayKey
import com.mochyy.mochymusic.constants.MonochromeSupportShownCountKey
import com.mochyy.mochymusic.constants.MonochromeSupportShownDayKey
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.TimeZone

// monochrome is free to use but not to run, so the day's fourth and fifteenth songs from it bring up its support sheet, resetting each day
object MonochromeSupport {
    private val PromptThresholds = intArrayOf(4, 15)
    private const val DayMs = 86_400_000L

    /** someone tapped "Support Monochrome" somewhere, the app's sheet host shows it and puts this back */
    val asked = MutableStateFlow(false)

    // today as a day number in the phone's own time zone, so the count starts over at the user's midnight
    fun today(now: Long = System.currentTimeMillis()): Long = (now + TimeZone.getDefault().getOffset(now)) / DayMs

    suspend fun countSong(dataStore: DataStore<Preferences>, now: Long = System.currentTimeMillis()) {
        val day = today(now)
        dataStore.edit { prefs ->
            val sofar = if (prefs[MonochromeSongsDayKey] == day) prefs[MonochromeSongsTodayKey] ?: 0 else 0
            prefs[MonochromeSongsDayKey] = day
            prefs[MonochromeSongsTodayKey] = sofar + 1
        }
    }

    fun isDue(prefs: Preferences): Boolean = isDue(prefs, System.currentTimeMillis())

    internal fun isDue(prefs: Preferences, now: Long): Boolean {
        val day = today(now)
        if (prefs[MonochromeSongsDayKey] != day) return false
        val songsToday = prefs[MonochromeSongsTodayKey] ?: 0
        val reached = PromptThresholds.lastOrNull { songsToday >= it } ?: return false
        val shownUpTo = shownUpTo(prefs, day)
        return reached > shownUpTo
    }

    suspend fun markShown(dataStore: DataStore<Preferences>, now: Long = System.currentTimeMillis()) {
        val day = today(now)
        dataStore.edit { prefs ->
            val songsToday = if (prefs[MonochromeSongsDayKey] == day) prefs[MonochromeSongsTodayKey] ?: 0 else 0
            val reached = PromptThresholds.lastOrNull { songsToday >= it } ?: PromptThresholds.last()
            val prevShown = shownUpTo(prefs, day)
            prefs[MonochromeSupportShownDayKey] = day
            prefs[MonochromeSupportShownCountKey] = maxOf(prevShown, reached)
        }
    }

    // a saved day without a threshold count comes from older builds that only showed once at 15, so upgrading mid-day doesn't re-show
    private fun shownUpTo(prefs: Preferences, day: Long): Int =
        if (prefs[MonochromeSupportShownDayKey] == day) prefs[MonochromeSupportShownCountKey] ?: PromptThresholds.last() else 0
}
