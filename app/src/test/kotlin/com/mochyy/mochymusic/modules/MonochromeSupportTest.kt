package com.mochyy.mochymusic.modules

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.mochyy.mochymusic.constants.MonochromeSongsDayKey
import com.mochyy.mochymusic.constants.MonochromeSongsTodayKey
import com.mochyy.mochymusic.constants.MonochromeSupportShownDayKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonochromeSupportTest {

    private class MemoryDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    // 2026-12-16 12:00:00 UTC (midday avoids boundary issues across timezones)
    private val day1 = 1_797_422_400_000L
    private val day2 = day1 + 86_400_000L

    @Test
    fun `prompts at 4 plays and again at 15 plays within one day, then resets next day`() = runBlocking {
        val store = MemoryDataStore()

        // plays 1..3: not due yet
        repeat(3) {
            MonochromeSupport.countSong(store, day1)
            assertFalse(MonochromeSupport.isDue(store.data.first(), day1))
        }

        // play 4: first prompt due
        MonochromeSupport.countSong(store, day1)
        assertTrue(MonochromeSupport.isDue(store.data.first(), day1))
        MonochromeSupport.markShown(store, day1)
        assertFalse(MonochromeSupport.isDue(store.data.first(), day1))

        // plays 5..14: not due again yet
        repeat(10) {
            MonochromeSupport.countSong(store, day1)
            assertFalse(MonochromeSupport.isDue(store.data.first(), day1))
        }

        // play 15: second prompt due
        MonochromeSupport.countSong(store, day1)
        assertTrue(MonochromeSupport.isDue(store.data.first(), day1))
        MonochromeSupport.markShown(store, day1)
        assertFalse(MonochromeSupport.isDue(store.data.first(), day1))

        // plays 16..20: done for the day
        repeat(5) {
            MonochromeSupport.countSong(store, day1)
            assertFalse(MonochromeSupport.isDue(store.data.first(), day1))
        }

        // next day: resets cleanly to 4 then 15
        repeat(3) {
            MonochromeSupport.countSong(store, day2)
            assertFalse(MonochromeSupport.isDue(store.data.first(), day2))
        }
        MonochromeSupport.countSong(store, day2)
        assertTrue(MonochromeSupport.isDue(store.data.first(), day2))
        MonochromeSupport.markShown(store, day2)
        assertFalse(MonochromeSupport.isDue(store.data.first(), day2))

        repeat(11) { MonochromeSupport.countSong(store, day2) }
        assertTrue(MonochromeSupport.isDue(store.data.first(), day2))
        MonochromeSupport.markShown(store, day2)
        assertFalse(MonochromeSupport.isDue(store.data.first(), day2))
    }

    @Test
    fun `passing both thresholds before showing only shows once`() = runBlocking {
        val store = MemoryDataStore()
        repeat(16) { MonochromeSupport.countSong(store, day1) }
        assertTrue(MonochromeSupport.isDue(store.data.first(), day1))
        MonochromeSupport.markShown(store, day1)
        assertFalse(MonochromeSupport.isDue(store.data.first(), day1))
    }

    @Test
    fun `legacy shown day without count does not re-prompt the same day`() = runBlocking {
        val todayNum = MonochromeSupport.today(day1)
        val store = MemoryDataStore(
            mutablePreferencesOf(
                MonochromeSongsDayKey to todayNum,
                MonochromeSongsTodayKey to 15,
                MonochromeSupportShownDayKey to todayNum,
            )
        )
        assertFalse(MonochromeSupport.isDue(store.data.first(), day1))
        // still resets on the next day at 4 plays
        repeat(4) { MonochromeSupport.countSong(store, day2) }
        assertTrue(MonochromeSupport.isDue(store.data.first(), day2))
    }
}
