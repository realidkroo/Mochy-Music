// RecommendationActions.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.component.TopToaster

// the two ways to keep something out of your recommendations, each with an undo in its toast, shared by every menu and the player
object RecommendationActions {
    // [replaceLike] also takes the song's like away, and undo gives it back
    fun dontRecommend(context: Context, syncUtils: SyncUtils, song: MediaMetadata, replaceLike: Boolean = false) {
        NotRecommended.add(song.id)
        // tells the account behind home and up next too, when it takes dislikes, so its own picks learn from it
        syncUtils.dislikeSong(song, true, replaceLike)
        TopToaster.show(
            text = context.getString(R.string.not_recommended_done),
            thumbnail = song.thumbnailUrl,
            iconRes = R.drawable.thumb_down,
            actionLabel = context.getString(R.string.undo),
            onAction = {
                NotRecommended.remove(song.id)
                syncUtils.dislikeSong(song, false, replaceLike)
            },
        )
    }

    fun blockArtist(context: Context, artist: MediaMetadata.Artist, thumbnail: String?) {
        val added = BlockedArtists.block(listOf(artist))
        TopToaster.show(
            text = context.getString(R.string.block_artist_done, artist.name),
            thumbnail = thumbnail,
            iconRes = R.drawable.block,
            actionLabel = context.getString(R.string.undo),
            onAction = { BlockedArtists.unblock(added) },
        )
    }
}
