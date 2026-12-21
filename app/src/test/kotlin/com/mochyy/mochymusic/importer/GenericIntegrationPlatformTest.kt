package com.mochyy.mochymusic.importer

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.constants.AppleMusicSyncHistoryKey
import com.mochyy.mochymusic.constants.AppleMusicSyncLikesKey
import com.mochyy.mochymusic.constants.AppleMusicSyncPlaylistsKey
import com.mochyy.mochymusic.constants.LastAppleMusicSyncKey
import com.mochyy.mochymusic.constants.LastNavidromeSyncKey
import com.mochyy.mochymusic.constants.NavidromeSyncHistoryKey
import com.mochyy.mochymusic.constants.NavidromeSyncLikesKey
import com.mochyy.mochymusic.constants.NavidromeSyncPlaylistsKey
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ResolvedLinkResult
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenericIntegrationPlatformTest {

    private class FakeIntegrationModule(
        override val info: ModuleInfo,
        override val integrationCapabilities: Set<IntegrationCapability>,
        override val signIn: SignInSpec? = null,
        override val linkHosts: Set<String> = emptySet(),
        private val resolved: ResolvedLinkResult? = null,
    ) : ServiceIntegrationModule {
        override val adds = setOf(ModuleFeature.Integration)
        override fun attach(host: ModuleHost) = Unit

        override suspend fun resolveLink(url: String): ResolvedLinkResult? =
            resolved?.takeIf { url.contains("soundcloud.com", ignoreCase = true) }
    }

    private val spec = SignInSpec(
        startUrl = "https://soundcloud.com/signin",
        origins = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
        sessionOrigins = setOf("https://soundcloud.com"),
        desktopSite = true,
        title = "Sign in",
        subtitle = "Sub",
        cookieOrigins = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
    )

    private val soundcloud = FakeIntegrationModule(
        info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "External catalog"),
        integrationCapabilities = setOf(
            IntegrationCapability.Playlists,
            IntegrationCapability.LikedSongs,
            IntegrationCapability.History,
            IntegrationCapability.LinkResolve,
            IntegrationCapability.WriteLibrary,
            IntegrationCapability.WritePlaylists,
        ),
        signIn = spec,
        linkHosts = setOf("soundcloud.com"),
        resolved = ResolvedLinkResult(
            kind = "playlist",
            id = "42",
            name = "Night Drive",
            shareUrl = "https://soundcloud.com/artist/sets/night-drive",
            tracks = listOf(
                IntegrationTrack(
                    id = "7",
                    title = "Midnight",
                    artist = "Artist",
                    album = "Album",
                    durationMs = 180_000,
                    shareUrl = "https://soundcloud.com/artist/midnight",
                ),
            ),
        ),
    )

    @Test
    fun installedIntegrationModulesBecomeImportProviders() {
        try {
            ServiceIntegrationBackend.setModules(listOf(soundcloud))
            val services = AccountService.integrationServices(listOf(soundcloud))
            assertEquals(1, services.size)
            val service = services.single()
            assertEquals("soundcloud", service.route)
            assertEquals("SoundCloud", service.label)
            assertEquals("External catalog", service.description)
            assertEquals("https://soundcloud.com/signin", service.loginUrl)
            assertEquals(setOf("https://soundcloud.com"), service.playerOrigins)
            assertEquals(listOf("https://soundcloud.com", "https://secure.soundcloud.com"), service.webOrigins)
            assertTrue(service.desktopSite)
            assertEquals("soundcloud", service.moduleId)
            assertNull(service.builtIn)
            assertEquals("soundcloud", AccountService.fromRoute("soundcloud")?.route)

            val all = AccountService.all(listOf(soundcloud))
            assertTrue(all.any { it == AccountService.SPOTIFY })
            assertTrue(all.any { it == AccountService.APPLE_MUSIC })
            assertTrue(all.any { it == AccountService.TIDAL })
            assertTrue(all.any { it == AccountService.YOUTUBE_MUSIC })
            assertTrue(all.any { it.moduleId == "soundcloud" })
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun builtInServiceIdsAndModulesWithoutImportSignInStayOutOfDynamicProviders() {
        val spotifyModule = FakeIntegrationModule(
            info = ModuleInfo("spotify", "Spotify", "3.0", "Built-in service"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
            signIn = spec,
        )
        val noSignIn = FakeIntegrationModule(
            info = ModuleInfo("navidrome", "Navidrome", "1.0", "Fields only"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
        )
        val noImport = FakeIntegrationModule(
            info = ModuleInfo("other", "Other", "1.0", "Search only"),
            integrationCapabilities = setOf(IntegrationCapability.Search),
            signIn = spec,
        )
        assertTrue(AccountService.integrationServices(listOf(spotifyModule, noSignIn, noImport)).isEmpty())
    }

    @Test
    fun genericLinkResolutionUsesInstalledModuleHostsAndTracks() = runBlocking {
        try {
            ServiceIntegrationBackend.setModules(listOf(soundcloud), mapOf("soundcloud" to "/module_files/pack_x/icon.png"))
            assertEquals("/module_files/pack_x/icon.png", ServiceIntegrationBackend.iconOf("soundcloud"))
            val linked = ServiceIntegrationBackend.resolveLinkByUrl("https://soundcloud.com/artist/sets/night-drive")
            assertNotNull(linked)
            val (serviceId, resolved) = linked!!
            assertEquals("soundcloud", serviceId)
            assertEquals("Night Drive", resolved.name)
            assertEquals(1, resolved.tracks.size)
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://example.com/playlist/1"))

            val parsed = LinkImporter.fetch("https://soundcloud.com/artist/sets/night-drive")
            assertEquals(ImportSource.SOUNDCLOUD, parsed.provider)
            assertEquals("Night Drive", parsed.playlists.keys.single())
            assertEquals("Midnight", parsed.playlists.values.single().single().title)
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
        assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://soundcloud.com/artist/sets/night-drive"))
    }

    @Test
    fun syncKeysAreKeyedPerServiceAndLegacyServicesKeepTheirKeys() {
        assertEquals(AppleMusicSyncHistoryKey, serviceSyncKeys("applemusic").syncHistory)
        assertEquals(AppleMusicSyncLikesKey, serviceSyncKeys("applemusic").syncLikes)
        assertEquals(AppleMusicSyncPlaylistsKey, serviceSyncKeys("applemusic").syncPlaylists)
        assertEquals(LastAppleMusicSyncKey, serviceSyncKeys("applemusic").lastSync)

        assertEquals(NavidromeSyncHistoryKey, serviceSyncKeys("navidrome").syncHistory)
        assertEquals(NavidromeSyncLikesKey, serviceSyncKeys("navidrome").syncLikes)
        assertEquals(NavidromeSyncPlaylistsKey, serviceSyncKeys("navidrome").syncPlaylists)
        assertEquals(LastNavidromeSyncKey, serviceSyncKeys("navidrome").lastSync)

        val soundCloudKeys = serviceSyncKeys("soundcloud")
        assertEquals(booleanPreferencesKey("service_sync_soundcloud_history"), soundCloudKeys.syncHistory)
        assertEquals(booleanPreferencesKey("service_sync_soundcloud_likes"), soundCloudKeys.syncLikes)
        assertEquals(booleanPreferencesKey("service_sync_soundcloud_playlists"), soundCloudKeys.syncPlaylists)
        assertEquals(longPreferencesKey("last_soundcloud_sync"), soundCloudKeys.lastSync)

        val otherKeys = serviceSyncKeys("another-service")
        assertNotNull(otherKeys)
        assertFalse(soundCloudKeys.syncHistory == otherKeys.syncHistory)
    }
}
