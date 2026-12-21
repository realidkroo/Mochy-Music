package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.SignInSpec
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun acceptsDeclaredHttpsOriginsAndCookies() {
        assertNotNull(validateSignInSpec(spec(), trusted = false))
    }

    @Test
    fun rejectsCookieOriginsThatWereNotDeclared() {
        assertNull(validateSignInSpec(spec(cookieOrigins = listOf("https://other.example")), trusted = false))
        assertNull(validateSignInSpec(spec(cookieOrigins = listOf("https://soundcloud.com.evil.example")), trusted = false))
    }

    @Test
    fun rejectsSessionOriginsOutsideDeclaredOrigins() {
        assertNull(validateSignInSpec(spec(sessionOrigins = setOf("https://other.example")), trusted = false))
    }

    @Test
    fun rejectsStartUrlOutsideDeclaredOrigins() {
        assertNull(validateSignInSpec(spec(startUrl = "https://other.example/signin"), trusted = false))
    }

    @Test
    fun untrustedModulesCannotTouchProtectedBuiltInOrigins() {
        val protectedSpec = spec(
            startUrl = "https://accounts.spotify.com/login",
            origins = listOf("https://accounts.spotify.com", "https://open.spotify.com"),
            sessionOrigins = setOf("https://open.spotify.com"),
            cookieOrigins = listOf("https://accounts.spotify.com"),
        )
        assertNull(validateSignInSpec(protectedSpec, trusted = false))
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
    fun rejectsHttpAndEmptySessionOrigins() {
        assertNull(validateSignInSpec(spec(startUrl = "http://soundcloud.com/signin"), trusted = false))
        assertNull(validateSignInSpec(spec(sessionOrigins = emptySet()), trusted = false))
    }
}
