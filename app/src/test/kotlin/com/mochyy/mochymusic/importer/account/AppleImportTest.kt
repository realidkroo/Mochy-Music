package com.mochyy.mochymusic.importer.account

import com.mochyy.mochymusic.ui.screens.settings.importsync.isPlayerPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleImportTest {
    @Test
    fun signInStartsOnThePublicPlayerAndExcludesAuthorizationWindows() {
        val service = AccountService.APPLE_MUSIC
        assertEquals("https://music.apple.com/", service.loginUrl)
        assertTrue(service.desktopSite)
        assertTrue(isPlayerPage("https://music.apple.com/id/browse", service.playerOrigins))
        assertFalse(isPlayerPage("https://authorize.music.apple.com/", service.playerOrigins))
        assertFalse(isPlayerPage("https://music.apple.com.example.org/", service.playerOrigins))
        assertFalse(isPlayerPage("https://music.apple.com:0/id/browse", service.playerOrigins))
        assertFalse(isPlayerPage("https://music.apple.com/id/browse", setOf("https://music.apple.com:0")))
        assertTrue(isPlayerPage("https://music.apple.com:443/id/browse", service.playerOrigins))
    }
}
