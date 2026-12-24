package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.modules.isSupportedModuleApiVersion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// loads classes precompiled against the API 4 modules:api jar (see source/ next to the fixture bytes)
class LegacyApi4BinaryCompatibilityTest {

    private fun loadLegacy(name: String): Any {
        val path = "legacy-api4/com/mochyy/mochymusic/legacy/$name.class.bin"
        val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream(path)) { "missing API 4 fixture $path" }.use { it.readBytes() }
        val loader = object : ClassLoader(javaClass.classLoader) {
            fun define(): Class<*> = defineClass("com.mochyy.mochymusic.legacy.$name", bytes, 0, bytes.size)
        }
        return loader.define().getDeclaredConstructor().newInstance()
    }

    @Test
    fun realCompiledApi4StandaloneModuleLinksSixArgSignInSpecAndLoads() {
        val module = loadLegacy("LegacyApi4SignInModule") as SourceModule
        assertEquals(4, module.info.apiVersion)
        assertTrue(isSupportedModuleApiVersion(module.info.apiVersion))
        assertTrue(module.adds.single() == com.mochyy.mochymusic.module.ModuleFeature.AudioSource)

        val spec = requireNotNull(module.signIn)
        assertEquals("https://legacy.example/signin", spec.startUrl)
        assertEquals(listOf("https://legacy.example"), spec.origins)
        assertEquals(setOf("https://legacy.example"), spec.sessionOrigins)
        assertFalse(spec.desktopSite)
        assertEquals("Legacy sign in", spec.title)
        assertEquals("Legacy subtitle", spec.subtitle)
        assertTrue(spec.cookieOrigins.isEmpty())

        // legacy standalone modules keep loading and signing in with the protected-host policy, without pack consent
        val authorized = authorizeSignIn(spec, trusted = false, authority = SignInAuthority.Legacy, approval = null)
        assertNotNull(authorized)
        assertEquals(spec, authorized!!.spec)
        assertFalse(authorized.trusted)

        // they still cannot claim a protected Mochy host
        val hijack = spec.copy(
            startUrl = "https://accounts.spotify.com/login",
            origins = listOf("https://accounts.spotify.com"),
            sessionOrigins = setOf("https://accounts.spotify.com"),
        )
        assertNull(authorizeSignIn(hijack, trusted = false, authority = SignInAuthority.Legacy, approval = null))

        // new optional capabilities default safely when the old binary doesn't implement them
        assertFalse(module.worksSignedOut)
    }

    @Test
    fun realCompiledApi4CopyCallsLinkAgainstApi5SignInSpec() {
        val caller = loadLegacy("LegacyApi4SpecCopyCaller")
        val type = caller.javaClass
        val api5 = SignInSpec(
            startUrl = "https://legacy.example/signin",
            origins = listOf("https://legacy.example"),
            sessionOrigins = setOf("https://legacy.example"),
            desktopSite = true,
            title = "API 5 title",
            subtitle = "API 5 subtitle",
            cookieOrigins = listOf("https://legacy.example"),
        )
        val defaulted = type.getMethod("copyWithDefaults", SignInSpec::class.java).invoke(caller, api5) as SignInSpec
        assertEquals("copied", defaulted.title)
        assertFalse(defaulted.desktopSite)
        assertEquals(api5.cookieOrigins, defaulted.cookieOrigins)

        val explicit = type.getMethod("copyExplicit", SignInSpec::class.java).invoke(caller, api5) as SignInSpec
        assertEquals("explicit", explicit.title)
        assertEquals("sub", explicit.subtitle)
        assertTrue(explicit.desktopSite)
        assertEquals(api5.cookieOrigins, explicit.cookieOrigins)

        val origins = type.getMethod("copyOrigins", SignInSpec::class.java).invoke(caller, api5) as List<*>
        assertEquals(listOf("https://copied.example"), origins)
    }

    @Test
    fun realCompiledApi4IntegrationModuleGetsSafeApi5Defaults() = runBlocking {
        val module = loadLegacy("LegacyApi4IntegrationModule") as ServiceIntegrationModule
        assertEquals(4, module.info.apiVersion)
        assertTrue(isSupportedModuleApiVersion(module.info.apiVersion))
        assertTrue(module.adds.single() == com.mochyy.mochymusic.module.ModuleFeature.Integration)
        assertFalse(module.contributesExtraHomeShelves)
        assertTrue(module.linkHosts.isEmpty())
        // the new API 5 default canonical-id matcher runs on the old binary's existing matchTrackLink override
        assertEquals("legacy123", module.matchTrackId("Legacy Song", listOf("Legacy Artist")))
        assertNotNull(authorizeSignIn(module.signIn, trusted = false, authority = SignInAuthority.Legacy, approval = null))
    }
}
