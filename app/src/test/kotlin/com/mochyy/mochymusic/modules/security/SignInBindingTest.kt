package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.SignInSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SignInBindingTest {

    private class FakeModule(
        override val info: ModuleInfo,
        override var signIn: SignInSpec?,
    ) : MochyModule {
        override val adds = emptySet<ModuleFeature>()
        override fun attach(host: ModuleHost) = Unit
    }

    private val spec = SignInSpec(
        startUrl = "https://soundcloud.com/signin",
        origins = listOf("https://soundcloud.com"),
        sessionOrigins = setOf("https://soundcloud.com"),
        desktopSite = true,
        title = "Sign in",
        subtitle = "Sub",
        cookieOrigins = listOf("https://soundcloud.com"),
    )
    private val authorized = AuthorizedSignIn(spec, SignInAuthority.Legacy, false)

    @Test
    fun bindsOnlyTheSameLiveModuleInstanceAndFreshApproval() {
        val live = FakeModule(ModuleInfo("soundcloud", "SoundCloud", "1.0", ""), spec)
        val replacement = FakeModule(ModuleInfo("soundcloud", "SoundCloud", "1.0", ""), spec)
        var approval: AuthorizedSignIn? = authorized
        fun authorize(module: MochyModule): AuthorizedSignIn? = approval?.takeIf { module === live }

        val bound = bindLiveSignIn(live, spec, live, ::authorize)
        assertNotNull(bound)
        assertSame(live, bound!!.module)
        assertEquals(authorized, bound.authorization)

        // a fresh instance with the same id must never receive the cached approval/cookies
        assertNull(bindLiveSignIn(live, spec, replacement, ::authorize))
        assertNull(bindLiveSignIn(live, spec, null, ::authorize))

        // revoked consent fails closed
        approval = null
        assertNull(bindLiveSignIn(live, spec, live, ::authorize))

        // a changed authorization spec fails closed
        approval = AuthorizedSignIn(spec.copy(title = "changed"), SignInAuthority.Legacy, false)
        assertNull(bindLiveSignIn(live, spec, live, ::authorize))
    }

    @Test
    fun changedLiveModuleSpecFailsClosed() {
        val live = FakeModule(ModuleInfo("soundcloud", "SoundCloud", "1.0", ""), spec)
        val changed = spec.copy(cookieOrigins = emptyList())
        live.signIn = changed
        assertNull(bindLiveSignIn(live, spec, live) { AuthorizedSignIn(spec, SignInAuthority.Legacy, false) })
    }
}
