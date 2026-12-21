package com.mochyy.mochymusic.ui.screens.library

import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.modules.security.SignInAuthority
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryImportMarqueeTest {

    private val upstreamOrder = listOf(
        AccountService.SPOTIFY,
        AccountService.APPLE_MUSIC,
        AccountService.TIDAL,
        AccountService.YOUTUBE_MUSIC,
    )

    private class FakeExternalModule : ServiceIntegrationModule {
        override val info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "")
        override val adds = setOf(ModuleFeature.Integration)
        override val integrationCapabilities = setOf(IntegrationCapability.Playlists)
        override val signIn = SignInSpec(
            startUrl = "https://soundcloud.com/signin",
            origins = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
            sessionOrigins = setOf("https://soundcloud.com"),
            desktopSite = true,
            title = "Sign in",
            subtitle = "Sub",
            cookieOrigins = listOf("https://soundcloud.com", "https://secure.soundcloud.com"),
        )
        override fun attach(host: ModuleHost) = Unit
    }

    @Test
    fun noPackKeepsExactUpstreamMarqueeOrder() {
        ServiceIntegrationBackend.setModules(emptyList())
        assertEquals(upstreamOrder, libraryBannerServices(emptyList()))
    }

    @Test
    fun disabledPackIsAbsentFromMarqueeOrder() {
        ServiceIntegrationBackend.setModules(emptyList())
        assertEquals(upstreamOrder, libraryBannerServices(ServiceIntegrationBackend.modules.value))
    }

    @Test
    fun enabledExternalProviderAppendsAfterUpstreamOrder() {
        val external = FakeExternalModule()
        try {
            ServiceIntegrationBackend.setModules(
                listOf(external),
                moduleDomains = mapOf("soundcloud" to setOf("soundcloud.com", "secure.soundcloud.com")),
                moduleAuthorities = mapOf(
                    "soundcloud" to SignInAuthority.CommunityPack(
                        packId = "com.mochyy.pack.soundcloud",
                        signerSha256 = "signer",
                        hosts = setOf("soundcloud.com", "secure.soundcloud.com"),
                    ),
                ),
            )
            val services = libraryBannerServices(listOf(external))
            assertEquals(upstreamOrder, services.take(4))
            assertEquals("soundcloud", services.drop(4).single().moduleId)
        } finally {
            ServiceIntegrationBackend.setModules(emptyList())
        }
    }
}
