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
import com.mochyy.mochymusic.modules.security.SignInAuthority
import com.mochyy.mochymusic.modules.security.SignInGrant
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
        val resolved: ResolvedLinkResult? = null,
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
            val domains = setOf("soundcloud.com", "secure.soundcloud.com")
            ServiceIntegrationBackend.setModules(
                listOf(soundcloud),
                moduleDomains = mapOf("soundcloud" to domains),
                moduleAuthorities = mapOf(
                    "soundcloud" to SignInAuthority.CommunityPack("com.mochyy.pack.soundcloud", "signer", domains),
                ),
            )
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
            assertEquals(
                listOf(AccountService.SPOTIFY, AccountService.APPLE_MUSIC, AccountService.YOUTUBE_MUSIC, AccountService.TIDAL),
                all.take(4),
            )
            assertEquals("soundcloud", all.last().moduleId)
            assertEquals(
                listOf(AccountService.SPOTIFY, AccountService.APPLE_MUSIC, AccountService.YOUTUBE_MUSIC, AccountService.TIDAL),
                AccountService.all(emptyList()),
            )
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
    fun providerPickerKeepsBuiltInsInOrderAndAppendsValidExternalProvidersDeterministically() {
        fun externalSpec(host: String) = SignInSpec(
            startUrl = "https://$host/signin",
            origins = listOf("https://$host"),
            sessionOrigins = setOf("https://$host"),
            desktopSite = true,
            title = "Sign in",
            subtitle = "Sub",
            cookieOrigins = listOf("https://$host"),
        )
        val alpha = FakeIntegrationModule(
            info = ModuleInfo("alpha", "Alpha", "1.0", "First"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
            signIn = externalSpec("alpha.example"),
        )
        val zeta = FakeIntegrationModule(
            info = ModuleInfo("zeta", "Zeta", "1.0", "Last"),
            integrationCapabilities = setOf(IntegrationCapability.LikedSongs),
            signIn = externalSpec("zeta.example"),
        )
        val invalidCookie = FakeIntegrationModule(
            info = ModuleInfo("invalid_cookie", "Invalid Cookie", "1.0", "Undeclared cookie"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
            signIn = spec.copy(cookieOrigins = listOf("https://not-declared.example")),
        )
        val protectedHost = FakeIntegrationModule(
            info = ModuleInfo("protected", "Protected", "1.0", "Built-in host"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
            signIn = spec.copy(
                startUrl = "https://accounts.spotify.com/login",
                origins = listOf("https://accounts.spotify.com"),
                sessionOrigins = setOf("https://accounts.spotify.com"),
                cookieOrigins = listOf("https://accounts.spotify.com"),
            ),
        )
        val builtIns = listOf(AccountService.SPOTIFY, AccountService.APPLE_MUSIC, AccountService.YOUTUBE_MUSIC, AccountService.TIDAL)
        try {
            ServiceIntegrationBackend.setModules(
                listOf(alpha, zeta, invalidCookie, protectedHost),
                moduleDomains = mapOf(
                    "alpha" to setOf("alpha.example"),
                    "zeta" to setOf("zeta.example"),
                ),
                moduleAuthorities = mapOf(
                    "alpha" to SignInAuthority.CommunityPack("pack.alpha", "signer", setOf("alpha.example")),
                    "zeta" to SignInAuthority.CommunityPack("pack.zeta", "signer", setOf("zeta.example")),
                    "invalid_cookie" to SignInAuthority.Legacy,
                    "protected" to SignInAuthority.Legacy,
                ),
            )
            assertEquals(builtIns, AccountService.all(emptyList()))
            val services = AccountService.all(listOf(zeta, invalidCookie, alpha, protectedHost))
            assertEquals(builtIns, services.take(4))
            assertEquals(listOf("alpha", "zeta"), services.drop(4).map { it.moduleId })
            assertEquals(services, AccountService.all(listOf(alpha, zeta, invalidCookie, protectedHost)))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun genericLinkResolutionRequiresExactDeclaredHostAndNeverQueriesEmptyWildcardModules() = runBlocking {
        try {
            ServiceIntegrationBackend.setModules(listOf(soundcloud))
            assertNotNull(ServiceIntegrationBackend.resolveLinkByUrl("https://soundcloud.com/artist/sets/night-drive"))
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://www.soundcloud.com/artist/sets/night-drive"))
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://soundcloud.com.evil.example/artist/sets/night-drive"))
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://example.com/artist/sets/night-drive"))
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://localhost/artist/sets/night-drive"))

            val wildcard = FakeIntegrationModule(
                info = ModuleInfo("wildcard", "Wildcard", "1.0", "No declared hosts"),
                integrationCapabilities = setOf(IntegrationCapability.LinkResolve),
                linkHosts = emptySet(),
                resolved = soundcloud.resolved,
            )
            ServiceIntegrationBackend.setModules(listOf(wildcard))
            assertNull(ServiceIntegrationBackend.resolveLinkByUrl("https://soundcloud.com/artist/sets/night-drive"))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun soundCloudLinkImportPrefersMatchingModuleAndFallsBackToBuiltInWithoutOne() = runBlocking {
        val fallback = ParsedImport(
            likedSongs = emptyList(),
            playlists = mapOf("Built In" to listOf(ImportedTrack(title = "Built In Song", artist = "Artist", album = null))),
            provider = ImportSource.SOUNDCLOUD,
        )
        var usedFallback = false
        val builtIn = LinkImporter.fetchSoundCloud(
            "https://soundcloud.com/artist/sets/night-drive",
            resolveModule = { null },
            readBuiltIn = { usedFallback = true; fallback },
        )
        assertTrue(usedFallback)
        assertEquals("Built In", builtIn.playlists.keys.single())

        val viaModule = LinkImporter.fetchSoundCloud(
            "https://soundcloud.com/artist/sets/night-drive",
            resolveModule = { "soundcloud" to soundcloud.resolved!! },
            readBuiltIn = { error("built-in fallback must not run when a module resolved the link") },
        )
        assertEquals("Night Drive", viaModule.playlists.keys.single())
        assertEquals(ImportSource.SOUNDCLOUD, viaModule.provider)
    }

    @Test
    fun missingAuthorityIsDeniedAndSnapshotCopiesCallerData() {
        try {
            val modules = mutableListOf<ServiceIntegrationModule>(soundcloud)
            val domains = mutableMapOf("soundcloud" to mutableSetOf("soundcloud.com"))
            val authorities = mutableMapOf<String, SignInAuthority>()
            ServiceIntegrationBackend.setModules(
                modules,
                moduleDomains = domains,
                moduleAuthorities = authorities,
            )
            modules.clear()
            assertEquals(listOf(soundcloud), ServiceIntegrationBackend.all())
            assertNull(ServiceIntegrationBackend.validateSignIn(soundcloud))
            assertNull(
                ServiceIntegrationBackend.authorizationFor(
                    "soundcloud",
                    spec,
                    trusted = false,
                    approval = SignInGrant("com.mochyy.pack.soundcloud", "signer", setOf("soundcloud.com")),
                ),
            )
            domains["soundcloud"]!!.add("evil.example")
            authorities["soundcloud"] = SignInAuthority.Legacy
            assertEquals(setOf("soundcloud.com"), ServiceIntegrationBackend.signInDomainsOf("soundcloud"))
            assertNull(ServiceIntegrationBackend.validateSignIn(soundcloud))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun nestedAuthorityHostsAreCopiedAndReadFromOneExpectedLiveSnapshot() {
        try {
            val callerHosts = mutableSetOf("soundcloud.com", "secure.soundcloud.com")
            val callerDomains = mutableSetOf("soundcloud.com", "secure.soundcloud.com")
            val callerAuthorities = mutableMapOf<String, SignInAuthority>(
                "soundcloud" to SignInAuthority.CommunityPack(
                    packId = "com.mochyy.pack.soundcloud",
                    signerSha256 = "signer-a",
                    hosts = callerHosts,
                ),
            )
            val approval = SignInGrant("com.mochyy.pack.soundcloud", "signer-a", setOf("soundcloud.com", "secure.soundcloud.com"))
            ServiceIntegrationBackend.setModules(
                listOf(soundcloud),
                moduleDomains = mapOf("soundcloud" to callerDomains),
                moduleAuthorities = callerAuthorities,
            )
            val before = ServiceIntegrationBackend.authorizationFor(soundcloud, trusted = false, approval = approval)
            assertNotNull(before)
            assertTrue(before!!.authority is SignInAuthority.CommunityPack)
            val exposedHosts = (before.authority as SignInAuthority.CommunityPack).hosts
            assertTrue(runCatching { (exposedHosts as MutableSet<String>).add("evil.example") }.isFailure)

            callerHosts += "evil.example"
            callerDomains += "evil.example"
            callerAuthorities["soundcloud"] = SignInAuthority.Legacy

            val after = ServiceIntegrationBackend.authorizationFor(soundcloud, trusted = false, approval = approval)
            assertNotNull(after)
            assertEquals(
                setOf("soundcloud.com", "secure.soundcloud.com"),
                (after!!.authority as SignInAuthority.CommunityPack).hosts,
            )
            assertEquals(
                setOf("soundcloud.com", "secure.soundcloud.com"),
                ServiceIntegrationBackend.signInDomainsOf("soundcloud"),
            )

            val replacement = FakeIntegrationModule(
                info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "Replacement"),
                integrationCapabilities = setOf(IntegrationCapability.Playlists),
                signIn = spec,
            )
            ServiceIntegrationBackend.setModules(
                listOf(replacement),
                moduleDomains = mapOf("soundcloud" to callerDomains),
                moduleAuthorities = mapOf(
                    "soundcloud" to SignInAuthority.CommunityPack(
                        packId = "com.mochyy.pack.soundcloud",
                        signerSha256 = "signer-a",
                        hosts = setOf("soundcloud.com", "secure.soundcloud.com"),
                    ),
                ),
            )
            assertNull(ServiceIntegrationBackend.validateSignIn(soundcloud))
            assertNull(ServiceIntegrationBackend.authorizationFor(soundcloud, trusted = false, approval = approval))
            assertNotNull(ServiceIntegrationBackend.validateSignIn(replacement))
            assertNotNull(ServiceIntegrationBackend.authorizationFor(replacement, trusted = false, approval = approval))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun validationKeepsOneCapturedSnapshotWhenTheModuleSwapsItDuringSpecRead() {
        val replacement = FakeIntegrationModule(
            info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "Replacement"),
            integrationCapabilities = setOf(IntegrationCapability.Playlists),
            signIn = spec,
        )
        var swapped = false
        val swapping = object : ServiceIntegrationModule {
            override val info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "Swapping")
            override val adds = setOf(ModuleFeature.Integration)
            override val integrationCapabilities = setOf(IntegrationCapability.Playlists)
            override val signIn: SignInSpec?
                get() {
                    if (!swapped) {
                        swapped = true
                        ServiceIntegrationBackend.setModules(listOf(replacement), moduleAuthorities = emptyMap())
                    }
                    return spec
                }
            override fun attach(host: ModuleHost) = Unit
            override suspend fun resolveLink(url: String): ResolvedLinkResult? = null
        }
        try {
            ServiceIntegrationBackend.setModules(
                listOf(swapping),
                moduleDomains = mapOf("soundcloud" to setOf("soundcloud.com", "secure.soundcloud.com")),
                moduleAuthorities = mapOf(
                    "soundcloud" to SignInAuthority.CommunityPack(
                        packId = "com.mochyy.pack.soundcloud",
                        signerSha256 = "signer-a",
                        hosts = setOf("soundcloud.com", "secure.soundcloud.com"),
                    ),
                ),
            )
            assertNotNull(ServiceIntegrationBackend.validateSignIn(swapping))
            assertTrue(swapped)
            assertNull(ServiceIntegrationBackend.validateSignIn(swapping))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }

    @Test
    fun captureAuthorizationIsDeniedUntilExactSignerAndHostConsentMatches() {
        try {
            val domains = setOf("soundcloud.com", "secure.soundcloud.com")
            ServiceIntegrationBackend.setModules(
                listOf(soundcloud),
                moduleDomains = mapOf("soundcloud" to domains),
                moduleAuthorities = mapOf(
                    "soundcloud" to SignInAuthority.CommunityPack(
                        packId = "com.mochyy.pack.soundcloud",
                        signerSha256 = "signer-a",
                        hosts = domains,
                    ),
                ),
            )
            val approval = SignInGrant("com.mochyy.pack.soundcloud", "signer-a", domains)
            assertNull(ServiceIntegrationBackend.authorizationFor("soundcloud", spec, trusted = false, approval = null))
            assertNotNull(ServiceIntegrationBackend.authorizationFor("soundcloud", spec, trusted = false, approval = approval))
            assertNull(
                ServiceIntegrationBackend.authorizationFor(
                    "soundcloud",
                    spec,
                    trusted = false,
                    approval = approval.copy(signer = "signer-b"),
                ),
            )
            val subdomain = spec.copy(
                startUrl = "https://api.soundcloud.com/signin",
                origins = listOf("https://api.soundcloud.com"),
                sessionOrigins = setOf("https://api.soundcloud.com"),
                cookieOrigins = listOf("https://api.soundcloud.com"),
            )
            assertNull(ServiceIntegrationBackend.authorizationFor("soundcloud", subdomain, trusted = false, approval = approval))
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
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
