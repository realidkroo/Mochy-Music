// origin-scoped sign-in consent for untrusted modules; trusted built-in Apple/Spotify flows skip this
package com.mochyy.mochymusic.modules.security

import android.content.Context
import androidx.core.content.edit

object SignInConsent {
    private const val PrefsName = "module_sign_in_consent"

    private fun prefs(context: Context) = context.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)

    private fun key(moduleId: String) = "approved_$moduleId"

    fun isApproved(context: Context, moduleId: String, origins: List<String>): Boolean {
        val stored = prefs(context).getStringSet(key(moduleId), null)?.toSet() ?: return false
        return signInConsentMatches(stored, origins)
    }

    fun approve(context: Context, moduleId: String, origins: List<String>) {
        val wanted = signInConsentKey(origins)
        if (wanted.isEmpty()) return
        prefs(context).edit { putStringSet(key(moduleId), wanted) }
    }

    fun revoke(context: Context, moduleId: String) {
        prefs(context).edit { remove(key(moduleId)) }
    }
}
