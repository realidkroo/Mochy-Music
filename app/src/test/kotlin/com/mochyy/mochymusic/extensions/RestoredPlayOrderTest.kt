package com.mochyy.mochymusic.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoredPlayOrderTest {

    private fun restore(before: String, now: String, restored: String) =
        restoredPlayOrder(before.toList(), now.toList(), restored.toSet()).joinToString("")

    @Test
    fun `cleared songs come back in their old order`() {
        assertEquals("hcqxzya", restore("hcqxzya", "hca", "qxzy"))
    }

    @Test
    fun `songs added meanwhile stay behind the ones put back`() {
        assertEquals("cxyab", restore("cxy", "cab", "xy"))
    }

    @Test
    fun `scattered and first songs go back to their places`() {
        assertEquals("xcyaz", restore("xcyaz", "ca", "xyz"))
    }

    @Test
    fun `a song whose neighbour is gone follows the one before it`() {
        assertEquals("cxa", restore("cgxa", "ca", "x"))
    }
}
