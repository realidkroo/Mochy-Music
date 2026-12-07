package com.mochyy.mochymusic.tv.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TvLinkAuthTest {

    @Test
    fun sharedKey_isSymmetricAcrossBothDevicesAndBindsPairingCode() {
        val phonePair = TvLinkAuth.newKeyPair()
        val tvPair = TvLinkAuth.newKeyPair()
        val ids = listOf("phone-1234", "tv-5678")

        val phoneKey = TvLinkAuth.sharedKey(phonePair, TvLinkAuth.publicText(tvPair), "123456", ids)
        val tvKey = TvLinkAuth.sharedKey(tvPair, TvLinkAuth.publicText(phonePair), "123456", ids.reversed())
        val wrongCodeKey = TvLinkAuth.sharedKey(tvPair, TvLinkAuth.publicText(phonePair), "654321", ids)

        assertNotNull(phoneKey)
        assertEquals(64, phoneKey?.length)
        assertEquals(phoneKey, tvKey)
        assertNotEquals(phoneKey, wrongCodeKey)
    }

    @Test
    fun verifier_acceptsValidSignedRequestAndRejectsTamperingOrReplay() {
        val phonePair = TvLinkAuth.newKeyPair()
        val tvPair = TvLinkAuth.newKeyPair()
        val key = requireNotNull(
            TvLinkAuth.sharedKey(phonePair, TvLinkAuth.publicText(tvPair), "908172", listOf("phone-a", "tv-b")),
        )
        val verifier = TvLinkAuth.Verifier()
        val body = """{"action":"toggle"}""".toByteArray(Charsets.UTF_8)
        val query = mapOf("tvPort" to "47803")

        val header = TvLinkAuth.header(
            id = "phone-a",
            key = key,
            skewMs = 0L,
            method = "POST",
            path = "/control",
            query = query,
            body = body,
        )

        val ok = verifier.check("POST", "/control", query, header, body) { if (it == "phone-a") key else null }
        assertEquals("phone-a", ok.id)
        assertNull(ok.reason)

        // Exact replay must be rejected
        val replay = verifier.check("POST", "/control", query, header, body) { if (it == "phone-a") key else null }
        assertNull(replay.id)
        assertEquals("replay", replay.reason)

        // Tampered body must fail signature check
        val tamperedHeader = TvLinkAuth.header("phone-a", key, 0L, "POST", "/control", query, body)
        val tampered = verifier.check("POST", "/control", query, tamperedHeader, """{"action":"next"}""".toByteArray()) {
            if (it == "phone-a") key else null
        }
        assertNull(tampered.id)
        assertEquals("signature", tampered.reason)

        // Unknown peer must be rejected
        val unknown = verifier.check("POST", "/control", query, tamperedHeader, body) { null }
        assertNull(unknown.id)
        assertEquals("unknown", unknown.reason)

        // Out-of-window clock must be rejected
        val staleHeader = TvLinkAuth.header("phone-a", key, -20 * 60_000L, "POST", "/control", query, body)
        val stale = verifier.check("POST", "/control", query, staleHeader, body) { if (it == "phone-a") key else null }
        assertNull(stale.id)
        assertEquals("clock", stale.reason)
    }
}
