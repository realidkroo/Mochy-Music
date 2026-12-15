// settings > security & privacy: whether code modules signed with someone else's key may run, and until when

package com.mochyy.mochymusic.modules.security

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

object UnverifiedCode {
    /** the switch's end when it was left on with no end */
    const val Forever = Long.MAX_VALUE

    private val Week = TimeUnit.DAYS.toMillis(7)

    // its own file, outside the ones a backup carries, so restoring on another phone never turns this on behind anyone's back
    private const val PrefsName = "unverified_code"
    private const val UntilKey = "allowed_until"

    private val until = MutableStateFlow(0L)

    @Volatile
    private var read = false

    /** when the switch turns itself off: 0 when it's off, [Forever] when it stays on */
    fun allowedUntil(context: Context): StateFlow<Long> {
        if (!read) synchronized(this) {
            if (!read) {
                until.value = prefs(context).getLong(UntilKey, 0L)
                read = true
            }
        }
        return until.asStateFlow()
    }

    fun isAllowed(context: Context): Boolean = allowedUntil(context).value > System.currentTimeMillis()

    /** turns it on, for a week or until it's turned off by hand */
    fun allow(context: Context, forAWeek: Boolean) {
        val end = if (forAWeek) System.currentTimeMillis() + Week else Forever
        prefs(context).edit { putLong(UntilKey, end) }
        allowedUntil(context)
        until.value = end
    }

    fun turnOff(context: Context) {
        prefs(context).edit { remove(UntilKey) }
        allowedUntil(context)
        until.value = 0L
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
}
