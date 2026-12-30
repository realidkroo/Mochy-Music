package com.mochyy.mochymusic.ui.screens.navidrome

import com.mochyy.mochymusic.ui.component.beginsCoverDrag
import com.mochyy.mochymusic.ui.menu.selectSongAction
import com.mochyy.mochymusic.ui.menu.songDownloadAction
import androidx.media3.exoplayer.offline.Download
import org.junit.Assert.*
import org.junit.Test

class SongActionsTest {
    @Test fun coverDragRequiresMovementDuringTheHoldWindow() {
        assertFalse(beginsCoverDrag(50, 500))
        assertTrue(beginsCoverDrag(300, 500))
        assertFalse(beginsCoverDrag(500, 500))
        assertFalse(beginsCoverDrag(900, 650))
        assertFalse(beginsCoverDrag(300, 0))
        assertTrue(beginsCoverDrag(520, 650))
    }

    @Test fun selectionIsExplicitAndClosesTheSongSheet() {
        val events = mutableListOf<String>()
        val item = selectSongAction({ events.add("selected") }, { events.add("closed") })
        assertTrue(events.isEmpty())
        item!!.onClick!!.invoke()
        assertEquals(listOf("closed", "selected"), events)
        assertNull(selectSongAction(null) {})
    }

    @Test fun onlyMissingAndFailedDownloadsOfferANewDownload() {
        val actions = mutableListOf<String>()
        listOf(null, Download.STATE_FAILED, Download.STATE_COMPLETED, Download.STATE_QUEUED,
            Download.STATE_DOWNLOADING, Download.STATE_RESTARTING).forEach { state ->
            songDownloadAction(state, { actions.add("download") }, { actions.add("remove") }).onClick!!.invoke()
        }
        assertEquals(listOf("download", "download", "remove", "remove", "remove", "remove"), actions)
    }
}
