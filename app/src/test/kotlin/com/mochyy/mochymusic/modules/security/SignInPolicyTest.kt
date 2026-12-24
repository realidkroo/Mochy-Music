package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.ui.screens.settings.importsync.moduleWebSessionClearTargets
import com.mochyy.mochymusic.ui.screens.settings.importsync.passCookiesByOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInPolicyTest {

    private fun spec(
        startUrl: String = "https://soundcloud.com/signin",
        origins: List<String> = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
        sessionOrigins: Set<String> = setOf("https://soundcloud.com"),
        cookieOrigins: List<String> = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
    ) = SignInSpec(
        startUrl = startUrl,
        origins = origins,
        sessionOrigins = sessionOrigins,
        desktopSite = true,
        title = "Sign in",
        subtitle = "Sub",
        cookieOrigins = cookieOrigins,
    )

    private val soundcloudDomains = setOf("soundcloud.com", "secure.soundcloud.com")

    @Test
    fun acceptsDeclaredHttpsOriginsAndCookies() {
        assertNotNull(validateSignInSpec(spec(), trusted = false, allowedDomains = soundcloudDomains))
    }

    @Test
    fun rejectsCookieOriginsThatWereNotDeclared() {
        assertNull(validateSignInSpec(spec(cookieOrigins = listOf("https://other.example")), trusted = false, allowedDomains = soundcloudDomains))
        assertNull(validateSignInSpec(spec(cookieOrigins = listOf("https://soundcloud.com.evil.example")), trusted = false, allowedDomains = soundcloudDomains))
    }

    @Test
    fun rejectsSessionOriginsOutsideDeclaredOrigins() {
        assertNull(validateSignInSpec(spec(sessionOrigins = setOf("https://other.example")), trusted = false, allowedDomains = soundcloudDomains))
    }

    @Test
    fun rejectsStartUrlOutsideDeclaredOrigins() {
        assertNull(validateSignInSpec(spec(startUrl = "https://other.example/signin"), trusted = false, allowedDomains = soundcloudDomains))
    }

    @Test
    fun grantedHostDoesNotImplyItsSubdomains() {
        val subSpec = spec(
            startUrl = "https://api.soundcloud.com/signin",
            origins = listOf("https://api.soundcloud.com"),
            sessionOrigins = setOf("https://api.soundcloud.com"),
            cookieOrigins = listOf("https://api.soundcloud.com"),
        )
        assertNull(validateSignInSpec(subSpec, trusted = false, allowedDomains = setOf("soundcloud.com")))
        assertNotNull(validateSignInSpec(subSpec, trusted = false, allowedDomains = setOf("api.soundcloud.com")))
        assertTrue(
            passCookiesByOrigin(
                subSpec,
                trusted = false,
                allowedDomains = setOf("soundcloud.com"),
                consented = true,
                readCookie = { "cookie" },
            ).isEmpty(),
        )
    }

    @Test
    fun rejectsHttpAndEmptySessionOrigins() {
        assertNull(validateSignInSpec(spec(startUrl = "http://soundcloud.com/signin"), trusted = false, allowedDomains = soundcloudDomains))
        assertNull(validateSignInSpec(spec(sessionOrigins = emptySet()), trusted = false, allowedDomains = soundcloudDomains))
    }

    @Test
    fun untrustedModulesWithoutApprovedDomainsAreRejected() {
        assertNull(validateSignInSpec(spec(), trusted = false))
        assertNull(validateSignInSpec(spec(), trusted = false, allowedDomains = setOf("other.example")))
    }

    @Test
    fun untrustedModulesCannotTouchProtectedBuiltInOrigins() {
        val protectedSpec = spec(
            startUrl = "https://accounts.spotify.com/login",
            origins = listOf("https://accounts.spotify.com", "https://open.spotify.com"),
            sessionOrigins = setOf("https://open.spotify.com"),
            cookieOrigins = listOf("https://accounts.spotify.com"),
        )
        assertNull(validateSignInSpec(protectedSpec, trusted = false, allowedDomains = setOf("spotify.com")))

        val tidalSpec = spec(
            startUrl = "https://listen.tidal.com/login",
            origins = listOf("https://listen.tidal.com", "https://tidal.com"),
            sessionOrigins = setOf("https://listen.tidal.com"),
            cookieOrigins = listOf("https://listen.tidal.com"),
        )
        assertNull(validateSignInSpec(tidalSpec, trusted = false, allowedDomains = setOf("tidal.com")))
    }

    @Test
    fun untrustedModulesCannotClaimAnotherPacksOrigins() {
        assertNull(
            validateSignInSpec(
                spec(),
                trusted = false,
                allowedDomains = soundcloudDomains,
                reservedHosts = setOf("soundcloud.com"),
            ),
        )
        val ownSpec = spec(
            startUrl = "https://music.example/signin",
            origins = listOf("https://music.example"),
            sessionOrigins = setOf("https://music.example"),
            cookieOrigins = listOf("https://music.example"),
        )
        assertNotNull(
            validateSignInSpec(
                ownSpec,
                trusted = false,
                allowedDomains = setOf("music.example"),
                reservedHosts = setOf("soundcloud.com"),
            ),
        )
    }

    @Test
    fun legacyStandalonePolicyKeepsProtectedBlockButNeedsNoPackDomains() {
        val legacySpec = spec(
            startUrl = "https://legacy.example/signin",
            origins = listOf("https://legacy.example"),
            sessionOrigins = setOf("https://legacy.example"),
            cookieOrigins = emptyList(),
        )
        assertNotNull(validateSignInSpec(legacySpec, trusted = false, requireDeclaredHosts = false))
        val protectedSpec = legacySpec.copy(
            startUrl = "https://accounts.spotify.com/login",
            origins = listOf("https://accounts.spotify.com"),
            sessionOrigins = setOf("https://accounts.spotify.com"),
        )
        assertNull(validateSignInSpec(protectedSpec, trusted = false, requireDeclaredHosts = false))
    }

    @Test
    fun trustedBuiltInsKeepTheirExistingProtectedOrigins() {
        val spotify = spec(
            startUrl = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F",
            origins = listOf(
                "https://accounts.spotify.com",
                "https://open.spotify.com",
                "https://www.spotify.com",
                "https://spotify.com",
                "https://challenge.spotify.com",
                "https://api.spotify.com",
                "https://api-partner.spotify.com",
            ),
            sessionOrigins = setOf("https://open.spotify.com"),
            cookieOrigins = emptyList(),
        )
        assertNotNull(validateSignInSpec(spotify, trusted = true))
        assertNotNull(
            validateSignInSpec(
                spec(
                    startUrl = "https://music.apple.com/library/all-playlists",
                    origins = listOf("https://music.apple.com", "https://idmsa.apple.com", "https://authorize.music.apple.com", "https://www.apple.com"),
                    sessionOrigins = setOf("https://music.apple.com"),
                    cookieOrigins = emptyList(),
                ),
                trusted = true,
            ),
        )
    }

    @Test
    fun communityOriginsRejectAlternateHttpsPortsAndNormalizeDefault443() {
        val authority = SignInAuthority.CommunityPack(
            packId = "com.mochyy.pack.soundcloud",
            signerSha256 = "signer-a",
            hosts = soundcloudDomains,
        )
        val grant = SignInGrant("com.mochyy.pack.soundcloud", "signer-a", soundcloudDomains)
        val altPort = spec(
            startUrl = "https://soundcloud.com:8443/signin",
            origins = listOf("https://soundcloud.com:8443", "https://secure.soundcloud.com"),
            sessionOrigins = setOf("https://soundcloud.com:8443"),
            cookieOrigins = listOf("https://soundcloud.com:8443"),
        )
        assertNull(validateSignInSpec(altPort, trusted = false, allowedDomains = soundcloudDomains))
        assertNull(authorizeSignIn(altPort, trusted = false, authority = authority, approval = grant))
        assertNull(signInOriginKey("https://soundcloud.com:8443"))
        assertNull(signInOriginKey("https://soundcloud.com:0"))
        assertEquals("https://soundcloud.com", signInOriginKey("https://soundcloud.com:443"))
        assertTrue(
            passCookiesByOrigin(
                altPort,
                trusted = false,
                allowedDomains = soundcloudDomains,
                consented = true,
                readCookie = { "cookie" },
            ).isEmpty(),
        )
        assertNull(
            validateSignInSpec(
                spec(cookieOrigins = listOf("https://secure.soundcloud.com:8443")),
                trusted = false,
                allowedDomains = soundcloudDomains,
            ),
        )
        assertNotNull(
            validateSignInSpec(
                spec(startUrl = "https://soundcloud.com:443/signin"),
                trusted = false,
                allowedDomains = soundcloudDomains,
            ),
        )
        assertNull(validateSignInSpec(altPort, trusted = false, requireDeclaredHosts = false))
        val zeroPort = spec(
            startUrl = "https://soundcloud.com:0/signin",
            origins = listOf("https://soundcloud.com:0", "https://secure.soundcloud.com"),
            sessionOrigins = setOf("https://soundcloud.com:0"),
            cookieOrigins = listOf("https://soundcloud.com:0"),
        )
        assertNull(validateSignInSpec(zeroPort, trusted = false, allowedDomains = soundcloudDomains))
        assertNull(validateSignInSpec(zeroPort, trusted = true))
        assertNull(authorizeSignIn(zeroPort, trusted = false, authority = authority, approval = grant))
    }

    @Test
    fun consentGrantIsBoundToExactPackSignerAndHostSet() {
        val authority = SignInAuthority.CommunityPack(
            packId = "com.mochyy.pack.soundcloud",
            signerSha256 = "signer-a",
            hosts = soundcloudDomains,
        )
        val grant = SignInGrant("com.mochyy.pack.soundcloud", "signer-a", soundcloudDomains)
        assertTrue(signInGrantMatches(grant, authority, spec()))
        assertFalse(signInGrantMatches(null, authority, spec()))
        assertFalse(signInGrantMatches(grant.copy(signer = "signer-b"), authority, spec()))
        assertFalse(signInGrantMatches(grant.copy(packId = "other.pack"), authority, spec()))
        assertFalse(signInGrantMatches(grant.copy(hosts = setOf("soundcloud.com")), authority, spec()))
        assertFalse(
            signInGrantMatches(
                grant,
                authority.copy(hosts = soundcloudDomains + "extra.example"),
                spec(),
            ),
        )
        assertFalse(
            signInGrantMatches(
                grant,
                authority.copy(signerSha256 = null),
                spec(),
            ),
        )
    }

    @Test
    fun communityAuthorizationDefaultsToDeniedUntilExactConsentGrantExists() {
        val authority = SignInAuthority.CommunityPack(
            packId = "com.mochyy.pack.soundcloud",
            signerSha256 = "signer-a",
            hosts = soundcloudDomains,
        )
        val approval = SignInGrant("com.mochyy.pack.soundcloud", "signer-a", soundcloudDomains)
        assertNull(authorizeSignIn(spec(), trusted = false, authority = authority, approval = null))
        assertNull(authorizeSignIn(spec(), trusted = false, authority = authority, approval = approval.copy(signer = "signer-b")))
        val authorized = authorizeSignIn(
            spec(),
            trusted = false,
            authority = authority,
            approval = approval,
            reservedHosts = setOf("reserved.example"),
        )
        assertNotNull(authorized)
        assertEquals(setOf("reserved.example"), authorized!!.reservedHosts)
        // trusted built-ins never need a community consent record
        assertNotNull(authorizeSignIn(spec(), trusted = true, authority = SignInAuthority.Legacy, approval = null))
        // legacy Mochy-signed standalone apps keep their old no-consent policy
        val legacySpec = spec(
            startUrl = "https://legacy.example/signin",
            origins = listOf("https://legacy.example"),
            sessionOrigins = setOf("https://legacy.example"),
            cookieOrigins = emptyList(),
        )
        assertNotNull(authorizeSignIn(legacySpec, trusted = false, authority = SignInAuthority.Legacy, approval = null))
    }

    @Test
    fun cookieHandoffRequiresExplicitConsentAndIsolatesEveryExactOrigin() {
        val reads = mutableListOf<String>()
        assertTrue(
            passCookiesByOrigin(
                spec(),
                trusted = false,
                allowedDomains = soundcloudDomains,
                consented = false,
                readCookie = { origin ->
                    reads += origin
                    "cookie-for-$origin"
                },
            ).isEmpty(),
        )
        assertTrue("no cookie may be read before consent", reads.isEmpty())

        val originsRead = mutableListOf<String>()
        val handoffs = passCookiesByOrigin(
            spec(),
            trusted = false,
            allowedDomains = soundcloudDomains,
            consented = true,
            readCookie = { origin ->
                originsRead += origin
                "cookie-for-$origin"
            },
        )
        assertEquals(listOf("https://soundcloud.com", "https://secure.soundcloud.com"), originsRead)
        assertEquals(
            listOf(
                "https://soundcloud.com" to "cookie-for-https://soundcloud.com",
                "https://secure.soundcloud.com" to "cookie-for-https://secure.soundcloud.com",
            ),
            handoffs.map { it.origin to it.cookies },
        )
        assertTrue(handoffs.none { "cookie-for-https://soundcloud.com" in it.cookies && it.origin != "https://soundcloud.com" })
        assertTrue(handoffs.none { it.cookies.contains("cookie-for-https://soundcloud.com;") })
    }

    @Test
    fun logoutClearTargetsStayExactAndDoNotAddSiblingHosts() {
        assertEquals(
            listOf("https://api.foo.example"),
            moduleWebSessionClearTargets(listOf("https://api.foo.example")),
        )
        assertEquals(
            listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
            moduleWebSessionClearTargets(listOf("https://soundcloud.com/", "https://secure.soundcloud.com")),
        )
        assertFalse("https://foo.example" in moduleWebSessionClearTargets(listOf("https://api.foo.example")))
    }
}
