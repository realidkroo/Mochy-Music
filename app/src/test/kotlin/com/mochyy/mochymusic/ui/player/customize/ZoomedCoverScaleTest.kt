package com.mochyy.mochymusic.ui.player.customize

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomedCoverScaleTest {

    @Test
    fun `square album art in edge-to-edge portrait box fits width at zoom 0 and fills height at zoom 1`() {
        val picture = Size(800f, 800f)
        val layer = Size(1512f, 1512f)
        val visible = Size(1080f, 1512f)

        // zoom 0 shrinks the 1512px layer fit down to 1080px so the whole square album is visible
        assertEquals(1080f / 1512f, zoomScale(picture, layer, visible, 0f), 0.001f)
        // zoom 1 fills the full 1080x1512 edge-to-edge box
        assertEquals(1f, zoomScale(picture, layer, visible, 1f), 0.001f)
        // midpoint sits cleanly halfway between fit and fill
        assertEquals(((1080f / 1512f) + 1f) * 0.5f, zoomScale(picture, layer, visible, 0.5f), 0.001f)
    }

    @Test
    fun `widescreen thumbnail in edge-to-edge portrait box scales from fit to full-height crop`() {
        val picture = Size(1280f, 720f)
        val layer = Size(1512f, 1512f)
        val visible = Size(1080f, 1512f)

        assertEquals(1080f / 1512f, zoomScale(picture, layer, visible, 0f), 0.001f)
        assertEquals(1280f / 720f, zoomScale(picture, layer, visible, 1f), 0.001f)
    }

    @Test
    fun `square visible box matches legacy fillScale behavior`() {
        val picture = Size(1280f, 720f)
        val box = Size(800f, 800f)

        assertEquals(1f, zoomScale(picture, box, box, 0f), 0.001f)
        assertEquals(fillScale(picture, box), zoomScale(picture, box, box, 1f), 0.001f)
    }
}
