// RecommendationActions.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.component.TopToaster

// the two ways to keep something out of your recommendations, each with an undo in its toast, shared by every menu and the player
object RecommendationActions {
    fun dontRecommend(context: Context, songId: String, thumbnail: String?) {
        NotRecommended.add(songId)
        TopToaster.show(
            text = context.getString(R.string.not_recommended_done),
            thumbnail = thumbnail,
            iconRes = R.drawable.thumb_down,
            actionLabel = context.getString(R.string.undo),
            onAction = { NotRecommended.remove(songId) },
        )
    }

    fun blockArtist(
        context: Context,
        artist: MediaMetadata.Artist,
        thumbnail: String?,
        onUndo: () -> Unit = {},
    ) {
        val added = BlockedArtists.block(listOf(artist))
        TopToaster.show(
            text = context.getString(R.string.block_artist_done, artist.name),
            thumbnail = thumbnail,
            iconRes = R.drawable.block,
            actionLabel = context.getString(R.string.undo),
            onAction = {
                BlockedArtists.unblock(added)
                onUndo()
            },
        )
    }

    fun unblockArtist(context: Context, artist: MediaMetadata.Artist, thumbnail: String?) {
        BlockedArtists.unblock(artist)
        TopToaster.show(
            text = context.getString(R.string.unblock_artist_done, artist.name),
            thumbnail = thumbnail,
            iconRes = R.drawable.block,
            actionLabel = context.getString(R.string.undo),
            onAction = { BlockedArtists.block(listOf(artist)) },
        )
    }
}
