// RecommendationMenuItems.kt

package com.mochyy.mochymusic.ui.menu

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.utils.BlockedArtists
import com.mochyy.mochymusic.utils.RecommendationActions

// a song menu's last group: stop recommending this song, or block its main artist
@Composable
fun recommendationMenuItems(
    songId: String,
    thumbnail: String?,
    artist: MediaMetadata.Artist?,
    onDismiss: () -> Unit,
): List<Material3MenuItemData> {
    val context = LocalContext.current
    return buildList {
        add(
            Material3MenuItemData(
                title = { Text(text = stringResource(R.string.not_recommended_menu)) },
                icon = { Icon(painter = painterResource(R.drawable.thumb_down), contentDescription = null) },
                onClick = {
                    onDismiss()
                    RecommendationActions.dontRecommend(context, songId, thumbnail)
                },
            ),
        )
        artist?.takeIf { it.name.isNotBlank() }?.let { add(blockArtistMenuItem(it, thumbnail, onDismiss)) }
    }
}

@Composable
fun rememberIsBlocked(artist: MediaMetadata.Artist?): Boolean {
    val blockedChanges by BlockedArtists.changes.collectAsState()
    return remember(blockedChanges, artist) {
        artist?.let { BlockedArtists.blocks(it.id, it.name) } ?: false
    }
}

@Composable
fun blockArtistMenuItem(artist: MediaMetadata.Artist, thumbnail: String?, onDismiss: () -> Unit): Material3MenuItemData {
    val context = LocalContext.current
    val isBlocked = rememberIsBlocked(artist)
    return Material3MenuItemData(
        title = {
            Text(
                text = stringResource(
                    if (isBlocked) R.string.unblock_artist_menu else R.string.block_artist_menu,
                    artist.name,
                ),
            )
        },
        icon = { Icon(painter = painterResource(R.drawable.block), contentDescription = null) },
        onClick = {
            onDismiss()
            if (isBlocked) RecommendationActions.unblockArtist(context, artist, thumbnail)
            else RecommendationActions.blockArtist(context, artist, thumbnail)
        },
    )
}
