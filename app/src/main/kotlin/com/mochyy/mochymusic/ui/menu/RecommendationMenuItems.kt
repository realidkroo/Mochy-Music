// RecommendationMenuItems.kt

package com.mochyy.mochymusic.ui.menu

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.LocalSyncUtils
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.utils.RecommendationActions

// a song menu's last group: stop recommending this song, or block its main artist
@Composable
fun recommendationMenuItems(
    song: MediaMetadata,
    onDismiss: () -> Unit,
): List<Material3MenuItemData> {
    val context = LocalContext.current
    val syncUtils = LocalSyncUtils.current
    return buildList {
        add(
            Material3MenuItemData(
                title = { Text(text = stringResource(R.string.not_recommended_menu)) },
                icon = { Icon(painter = painterResource(R.drawable.thumb_down), contentDescription = null) },
                onClick = {
                    onDismiss()
                    RecommendationActions.dontRecommend(context, syncUtils, song)
                },
            ),
        )
        song.artists.firstOrNull { it.name.isNotBlank() }?.let { add(blockArtistMenuItem(it, song.thumbnailUrl, onDismiss)) }
    }
}

@Composable
fun blockArtistMenuItem(artist: MediaMetadata.Artist, thumbnail: String?, onDismiss: () -> Unit): Material3MenuItemData {
    val context = LocalContext.current
    return Material3MenuItemData(
        title = { Text(text = stringResource(R.string.block_artist_menu, artist.name)) },
        icon = { Icon(painter = painterResource(R.drawable.block), contentDescription = null) },
        onClick = {
            onDismiss()
            RecommendationActions.blockArtist(context, artist, thumbnail)
        },
    )
}
