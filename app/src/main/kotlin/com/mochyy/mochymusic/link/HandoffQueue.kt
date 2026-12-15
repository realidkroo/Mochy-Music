package com.mochyy.mochymusic.link

import androidx.media3.common.C
import androidx.media3.common.Player
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.models.MediaMetadata

internal data class HandoffQueue(val songs: List<MediaMetadata>, val index: Int)

internal fun Player.handoffQueue(): HandoffQueue {
    val timeline = currentTimeline
    val shuffled = shuffleModeEnabled
    val songs = mutableListOf<MediaMetadata>()
    var current = -1
    var window = timeline.getFirstWindowIndex(shuffled)
    while (window != C.INDEX_UNSET) {
        getMediaItemAt(window).metadata?.let { song ->
            if (window == currentMediaItemIndex) current = songs.size
            songs.add(song)
        }
        window = timeline.getNextWindowIndex(window, Player.REPEAT_MODE_OFF, shuffled)
    }
    return HandoffQueue(songs, current)
}
