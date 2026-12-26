package com.mochyy.mochymusic.modules.special

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// where a special pack may come from: https on mochy's own host and nowhere else
class SpecialDownloadTest {

    @Test
    fun onlyMochysOwnHostCounts() {
        assertTrue(SpecialDownload.allowed("https://cdn.mochy.fun/specials/pack-1.0.0.mochyymodule.zip"))
        assertFalse(SpecialDownload.allowed("http://cdn.mochy.fun/specials/pack.zip"))
        assertFalse(SpecialDownload.allowed("https://cdn.mochy.fun.evil.example/pack.zip"))
        assertFalse(SpecialDownload.allowed("https://evil.example/cdn.mochy.fun/pack.zip"))
        assertFalse(SpecialDownload.allowed("https://cdn.mochy.fun@evil.example/pack.zip"))
        assertFalse(SpecialDownload.allowed("https://someone@cdn.mochy.fun/pack.zip"))
        assertFalse(SpecialDownload.allowed("https://cdn.mochy.fun:8443/pack.zip"))
        assertFalse(SpecialDownload.allowed("not a link"))
    }
}
