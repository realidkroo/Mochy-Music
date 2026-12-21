package com.mochyy.mochymusic.playback.queues

import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueRecommendationsTest {

    private class FakeRadioModule(private val canonicalId: String?) : ServiceIntegrationModule {
        override val info = ModuleInfo("soundcloud", "SoundCloud", "1.0", "")
        override val adds = setOf(ModuleFeature.Integration)
        override val integrationCapabilities = setOf(IntegrationCapability.Radio)
        override fun attach(host: ModuleHost) = Unit
        var linkCalls = 0

        override suspend fun matchTrackLink(
            title: String,
            artists: List<String>,
            album: String?,
            durationMs: Long?,
            isrc: String?,
        ): String? {
            linkCalls++
            return "https://soundcloud.com/artist/slug"
        }

        override suspend fun matchTrackId(
            title: String,
            artists: List<String>,
            album: String?,
            durationMs: Long?,
            isrc: String?,
        ): String? = canonicalId

        override suspend fun recommendations(
            seedTracks: List<String>,
            seedArtists: List<String>,
            limit: Int,
        ): List<IntegrationTrack> = emptyList()
    }

    @Test
    fun radioSeedUsesCanonicalMatchTrackIdInsteadOfShareSlug() = runBlocking {
        val module = FakeRadioModule("610000001")
        val seed = QueueRecommendations.canonicalSeedTrackId(
            module = module,
            title = "Eastside",
            artists = listOf("benny blanco"),
            album = "Eastside",
            durationMs = 173_000,
        )
        assertEquals("610000001", seed)
        assertEquals(0, module.linkCalls)
    }

    @Test
    fun radioSeedIsNullWhenCanonicalIdIsMissing() = runBlocking {
        val module = FakeRadioModule(null)
        assertNull(
            QueueRecommendations.canonicalSeedTrackId(
                module = module,
                title = "Eastside",
                artists = listOf("benny blanco"),
                album = null,
                durationMs = null,
            ),
        )
        assertEquals(0, module.linkCalls)
    }
}
