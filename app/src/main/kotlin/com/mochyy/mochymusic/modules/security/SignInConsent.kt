// consent and capture gates for untrusted modules; trusted built-in Apple/Spotify/Tidal flows bypass this
package com.mochyy.mochymusic.modules.security

import android.content.Context
import androidx.core.content.edit
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec

object SignInConsent {
    private const val PrefsName = "module_sign_in_consent"
    private const val KeyPrefix = "approval_v2_"

    private fun prefs(context: Context) = context.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)

    private fun key(moduleId: String) = KeyPrefix + moduleId

    /** records the exact hosts the person approved on the existing pack-install confirmation sheet for each provider in the pack */
    fun approvePack(
        context: Context,
        moduleIds: List<String>,
        packId: String,
        signerSha256: String?,
        grantedHosts: Set<String>,
    ) {
        val signer = signerSha256?.trim().orEmpty()
        val hosts = grantedHosts.map(::normalizeSignInHost).filter { it.isNotEmpty() }.toSet()
        if (moduleIds.isEmpty() || packId.isBlank() || signer.isEmpty() || hosts.isEmpty()) return
        val raw = encodeGrant(SignInGrant(packId = packId, signer = signer, hosts = hosts))
        prefs(context).edit {
            moduleIds.forEach { id -> putString(key(id), raw) }
        }
    }

    fun isApproved(
        context: Context,
        moduleId: String,
        authority: SignInAuthority.CommunityPack,
        spec: SignInSpec,
    ): Boolean = signInGrantMatches(readGrant(context, moduleId), authority, spec)

    internal fun authorize(
        context: Context,
        moduleId: String,
        spec: SignInSpec?,
        trusted: Boolean,
        authority: SignInAuthority,
        reservedHosts: Set<String> = emptySet(),
    ): AuthorizedSignIn? = authorizeSignIn(spec, trusted, authority, readGrant(context, moduleId), reservedHosts)

    fun revoke(context: Context, moduleId: String) {
        prefs(context).edit { remove(key(moduleId)) }
    }

    private fun readGrant(context: Context, moduleId: String): SignInGrant? =
        decodeGrant(prefs(context).getString(key(moduleId), null))

    internal fun encodeGrant(grant: SignInGrant): String = buildString {
        append("v2\n")
        append(grant.packId)
        append('\n')
        append(grant.signer)
        grant.hosts.sorted().forEach {
            append('\n')
            append(it)
        }
    }

    internal fun decodeGrant(raw: String?): SignInGrant? {
        val lines = raw?.split('\n') ?: return null
        if (lines.size < 3 || lines[0] != "v2") return null
        val packId = lines[1].trim()
        val signer = lines[2].trim()
        val hosts = lines.drop(3).map(::normalizeSignInHost).filter { it.isNotEmpty() }.toSet()
        if (packId.isEmpty() || signer.isEmpty() || hosts.isEmpty()) return null
        return SignInGrant(packId = packId, signer = signer, hosts = hosts)
    }
}

/** dynamic service sign-in never opens a WebView or reads cookies unless this returns an authorized, consented contract */
internal fun AccountService.captureAuthorization(context: Context, expected: ServiceIntegrationModule? = null): AuthorizedSignIn? {
    if (builtIn != null) return null
    val id = moduleId ?: return null
    if (expected != null) {
        return expected.takeIf { it.serviceId == id }?.let { ServiceIntegrationBackend.authorizeSignIn(context, it) }
    }
    val live = ServiceIntegrationBackend.module(id) ?: return null
    return ServiceIntegrationBackend.authorizeSignIn(context, live)
}

internal fun AccountService.isCaptureAuthorized(context: Context): Boolean =
    builtIn != null || captureAuthorization(context) != null
