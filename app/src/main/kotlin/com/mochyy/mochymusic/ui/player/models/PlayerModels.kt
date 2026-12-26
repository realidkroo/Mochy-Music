package com.mochyy.mochymusic.ui.player.models

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import com.mochyy.mochymusic.R

@Immutable
data class TransportState(
    val isPlaying: Boolean = false,
    val shuffleModeEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val canSkipNext: Boolean = true,
    val canSkipPrevious: Boolean = true,
    val playbackState: Int = Player.STATE_IDLE,
)

@Immutable
data class TrackInfo(
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",

    val album: String = "",
    val thumbnailUrl: String? = null,
    val liked: Boolean = false,
)

@Immutable
data class QueueItemData(
    val uid: Int,
    val mediaId: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    val duration: Long = 0L,
    /** Lined up by the infinite queue rather than by the user - the queue's Autoplay section. */
    val isAutoplay: Boolean = false,
    /** Queued by the user with "Add to Queue" / "Play next" - the queue's Next in Queue section. */
    val isManual: Boolean = false,
    /** Mixed in by smart shuffle. */
    val isSuggested: Boolean = false,
    val metadata: com.mochyy.mochymusic.models.MediaMetadata? = null,
)

/** The queue row's second line: the artist, and whether smart shuffle brought the song in. */
@Composable
fun QueueItemData.artistLine(): String = if (isSuggested) stringResource(R.string.shuffle_suggested, artist) else artist

@Immutable
data class QueueState(
    val items: List<QueueItemData> = emptyList(),
    val currentIndex: Int = -1,
    val title: String = "",
)

@Immutable
data class ProgressState(
    val position: Long = 0L,
    val duration: Long = 0L,
    val percentage: Float = 0f,
)
