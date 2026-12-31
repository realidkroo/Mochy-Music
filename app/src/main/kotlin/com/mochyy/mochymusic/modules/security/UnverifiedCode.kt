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
    private const val UntilKey = "isolated_until"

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

    fun active(): Boolean = until.value > System.currentTimeMillis()

    @Synchronized fun expire(context: Context, expected: Long) {
        if (until.value == expected && expected > 0 && expected <= System.currentTimeMillis()) turnOff(context)
    }

    /** turns it on, for a week or until it's turned off by hand */
    @Synchronized fun allow(context: Context, forAWeek: Boolean) {
        val end = if (forAWeek) System.currentTimeMillis() + Week else Forever
        prefs(context).edit { putLong(UntilKey, end) }
        allowedUntil(context)
        until.value = end
    }

    @Synchronized fun turnOff(context: Context) {
        prefs(context).edit { remove(UntilKey) }
        allowedUntil(context)
        until.value = 0L
    }

    // a restored module list cannot grant itself approval on a new device
    private fun approval(hash: String, owner: String, manifest: String): String {
        val data = "$hash:$owner:$manifest".toByteArray()
        return java.security.MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    }

    fun approve(context: Context, id: String, hash: String, owner: String, manifest: String) {
        prefs(context).edit { putString("zip:$id", approval(hash, owner, manifest)) }
    }

    fun approved(context: Context, id: String, hash: String, owner: String, manifest: String): Boolean =
        isAllowed(context) && prefs(context).getString("zip:$id", null) == approval(hash, owner, manifest)

    fun forget(context: Context, id: String) {
        prefs(context).edit { remove("zip:$id") }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
}
