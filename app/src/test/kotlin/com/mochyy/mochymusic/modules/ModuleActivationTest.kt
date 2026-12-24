package com.mochyy.mochymusic.modules

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.TrackQuery
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleActivationTest {

    private class FakeSource(override val worksSignedOut: Boolean) : SourceModule {
        override val info = ModuleInfo("fake", "Fake", "1.0", "Source")
        override fun attach(host: ModuleHost) = Unit
        override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
            ResolveResult.NotFound("none")
        override suspend fun diagnose(track: TrackQuery, picks: Map<String, String>, report: (DiagnosticStep) -> Unit): ResolveResult =
            ResolveResult.NotFound("none")
    }

    private fun entry(module: SourceModule, account: AccountState, enabled: Boolean = true) = ModuleEntry(
        module = module,
        origin = ModuleOrigin.BuiltIn,
        enabled = enabled,
        picks = emptyMap(),
        account = account,
    )

    @Test
    fun legacyApi4StandaloneModulesRemainAcceptedWhileUnsupportedVersionsAreRejected() {
        assertTrue(isSupportedModuleApiVersion(4))
        assertTrue(isSupportedModuleApiVersion(5))
        assertFalse(isSupportedModuleApiVersion(3))
        assertFalse(isSupportedModuleApiVersion(6))
    }

    @Test
    fun worksSignedOutOnlyAppliesWhileActuallySignedOut() {
        val anonymous = FakeSource(worksSignedOut = true)
        assertTrue(moduleCanWork(anonymous, AccountState.SignedOut))
        assertTrue(moduleCanWork(anonymous, AccountState.SignedIn("me")))
        assertFalse(moduleCanWork(anonymous, AccountState.Expired("session expired")))
        assertTrue(entry(anonymous, AccountState.SignedOut).active)
        assertFalse(entry(anonymous, AccountState.Expired("session expired")).active)

        val accountRequired = FakeSource(worksSignedOut = false)
        assertFalse(moduleCanWork(accountRequired, AccountState.SignedOut))
        assertFalse(moduleCanWork(accountRequired, AccountState.Expired("session expired")))
        assertTrue(moduleCanWork(accountRequired, AccountState.SignedIn("me")))
        assertFalse(entry(accountRequired, AccountState.SignedOut).active)
    }
}
