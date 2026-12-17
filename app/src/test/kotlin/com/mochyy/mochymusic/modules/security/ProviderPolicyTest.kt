package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.modules.code.CodeModules
import com.mochyy.mochymusic.modules.web.ProviderRequests
import com.mochyy.mochymusic.playback.QualityAutoUpgrade
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ProviderPolicyTest {
    @Test fun onlyApprovedHosts() {
        val id = "web.test-policy"
        ModuleTraffic.restrict(id, ModuleTraffic.domains(listOf("MUSIC.example.org", "*.example.org", "example.org/path")))
        assertTrue(ModuleTraffic.permits(id, "https://music.example.org/song".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://music.example.org.example.net".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://art.example.org".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://example.org".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "http://music.example.org".toHttpUrl()))
    }

    @Test fun isolatedArchiveRequiresCompatibleDexAndRejectsNativeCode() {
        val apk = File.createTempFile("module-test-", ".apk")
        fun write(vararg names: String) {
            ZipOutputStream(apk.outputStream()).use { out ->
                names.forEach {
                    out.putNextEntry(ZipEntry(it))
                    out.write(1)
                    out.closeEntry()
                }
            }
        }
        try {
            write("classes.dex")
            val initial = CodeModules.digest(apk)
            assertFalse(CodeModules.compatibleDex(apk, 25))
            assertTrue(CodeModules.compatibleDex(apk, 26))
            write("classes.dex", "classes2.dex")
            assertNotEquals(initial, CodeModules.digest(apk))
            assertFalse(CodeModules.compatibleDex(apk, 26))
            assertTrue(CodeModules.compatibleDex(apk, 27))
            write("classes.dex", "lib/arm64-v8a/audio.so")
            assertFalse(CodeModules.compatibleDex(apk, 36))
            write("classes2.dex")
            assertFalse(CodeModules.compatibleDex(apk, 36))
            apk.writeText("invalid")
            assertFalse(CodeModules.compatibleDex(apk, 36))
        } finally {
            apk.delete()
        }
    }

    @Test fun legacyHostRequiresFailedRequestAndReview() {
        val id = "legacy-test"
        val url = "https://cdn.example.org/audio".toHttpUrl()
        ModuleTraffic.restrict(id, emptySet(), owner = "author", legacy = true)
        ModuleTraffic.setAllowed(id, url.host, true)
        assertFalse(ModuleTraffic.permits(id, url))
        assertEquals(mapOf(url.host to false), ModuleTraffic.hosts(id))
        ModuleTraffic.setAllowed(id, url.host, true)
        assertTrue(ModuleTraffic.permits(id, url))
        assertFalse(ModuleTraffic.permits(id, "http://cdn.example.org/audio".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://sub.cdn.example.org/audio".toHttpUrl()))
        ModuleTraffic.setAllowed(id, url.host, false)
        assertFalse(ModuleTraffic.permits(id, url))
        ModuleTraffic.setAllowed(id, url.host, true)
        ModuleTraffic.restrict(id, emptySet(), owner = "new-author", legacy = true)
        assertFalse(ModuleTraffic.permits(id, url))
    }

    @Test fun staleApprovalDoesNotGrantAccessAfterAnUpdateChangesOwner() {
        val id = "stale-test"
        val url = "https://cdn.example.org/audio".toHttpUrl()
        ModuleTraffic.restrict(id, emptySet(), owner = "previous", legacy = true)
        val oldKey = ModuleTraffic.policyKey(id)
        ModuleTraffic.restrict(id, emptySet(), owner = "next", legacy = true)
        assertFalse(ModuleTraffic.permits(id, url))
        ModuleTraffic.setAllowed(id, url.host, true, oldKey)
        assertFalse(ModuleTraffic.permits(id, url))
    }

    @Test fun blockedRequestsKeepOnlyEightDistinctSuggestions() {
        val id = "bounded-test"
        ModuleTraffic.restrict(id, emptySet(), legacy = true)
        repeat(12) {
            assertFalse(ModuleTraffic.permits(id, "https://cdn$it.example.org/audio".toHttpUrl()))
        }
        assertEquals(8, ModuleTraffic.hosts(id).size)
        assertFalse(ModuleTraffic.hosts(id).containsKey("cdn0.example.org"))
        assertEquals(false, ModuleTraffic.hosts(id)["cdn11.example.org"])
    }

    @Test fun explicitListCannotExpandAndCanBeRevoked() {
        val id = "declared-test"
        val url = "https://music.example.org/audio".toHttpUrl()
        val other = "https://cdn.example.org/audio".toHttpUrl()
        ModuleTraffic.restrict(id, setOf(url.host))
        assertFalse(ModuleTraffic.permits(id, other))
        ModuleTraffic.setAllowed(id, other.host, true)
        assertFalse(ModuleTraffic.permits(id, other))
        assertTrue(ModuleTraffic.permits(id, url))
        ModuleTraffic.setAllowed(id, url.host, false)
        assertFalse(ModuleTraffic.permits(id, url))
        ModuleTraffic.forget(id)
        assertTrue(ModuleTraffic.hosts(id).isEmpty())
        assertFalse(ModuleTraffic.permits(id, url))
    }

    @Test fun disabledScriptCannotReachDeclaredHost() {
        val url = "https://media.example.org/audio".toHttpUrl()
        ModuleTraffic.restrict("script-test", setOf(url.host), script = true)
        assertFalse(ModuleTraffic.permits("script-test", url))
    }

    @Test fun privateHostIsNeverOfferedToLegacyModules() {
        ModuleTraffic.restrict("private-test", emptySet(), legacy = true)
        assertFalse(ModuleTraffic.permits("private-test", "https://127.0.0.1/audio".toHttpUrl()))
        assertTrue(ModuleTraffic.hosts("private-test").isEmpty())
    }

    @Test fun retryAfterIsScopedAndHistoryIsBounded() {
        ModuleTraffic.record("a", "music.example.org", 429, "60")
        assertTrue(ModuleTraffic.cooling("a", "music.example.org"))
        assertFalse(ModuleTraffic.cooling("b", "music.example.org"))
        assertFalse(ModuleTraffic.cooling("a", "art.example.org"))
        repeat(20) { ModuleTraffic.record("a", "art.example.org", 200 + it) }
        assertEquals(8, ModuleTraffic.recent("a").size)
    }

    @Test fun durationGuardRejectsUnknownAndDifferentCuts() {
        assertFalse(QualityAutoUpgrade.durationMatches(-1, 180000))
        assertFalse(QualityAutoUpgrade.durationMatches(180000, 0))
        assertTrue(QualityAutoUpgrade.durationMatches(180000, 181900))
        assertFalse(QualityAutoUpgrade.durationMatches(180000, 182001))
        assertFalse(QualityAutoUpgrade.durationMatches(20000, 20500))
    }

    @Test fun cancellingOneReaderDoesNotRestartOrCancelTheOther() = runBlocking {
        val requests = ProviderRequests()
        val gate = CountDownLatch(1)
        val calls = AtomicInteger()
        suspend fun read() = requests.get("same") {
            calls.incrementAndGet()
            check(gate.await(3, TimeUnit.SECONDS))
            HttpResponse(200, byteArrayOf())
        }
        val first = async(start = CoroutineStart.UNDISPATCHED) { read() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { read() }
        first.cancel()
        gate.countDown()
        assertEquals(200, second.await().code)
        assertEquals(1, calls.get())
        assertEquals(200, read().code)
        assertEquals(2, calls.get())
    }
}
