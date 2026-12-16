package com.mochyy.mochymusic.together

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test

class TogetherPlaybackClampTest {

    @Test
    fun `keeps normal in-range position unchanged`() {
        assertEquals(42_000L, clampRoomPosition(42_000L, 180_000L, 180_000L))
    }

    @Test
    fun `clamps position near or past player duration below end guard`() {
        assertEquals(179_750L, clampRoomPosition(185_000L, 180_000L, 180_000L))
        assertEquals(179_750L, clampRoomPosition(179_999L, 180_000L, 180_000L))
    }

    @Test
    fun `falls back to track duration when player duration is unset`() {
        assertEquals(119_750L, clampRoomPosition(130_000L, C.TIME_UNSET, 120_000L))
        assertEquals(50_000L, clampRoomPosition(50_000L, C.TIME_UNSET, 120_000L))
    }

    @Test
    fun `handles negative positions and unknown durations safely`() {
        assertEquals(0L, clampRoomPosition(-500L, 180_000L, 180_000L))
        assertEquals(30_000L, clampRoomPosition(30_000L, C.TIME_UNSET, null))
        assertEquals(0L, clampRoomPosition(200L, 100L, 100L))
    }
}
