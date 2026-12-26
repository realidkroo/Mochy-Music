// HeartHoldMenu.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.ui.component.LookDropdownMenu
import com.mochyy.mochymusic.ui.component.LookDropdownMenuItem
import com.mochyy.mochymusic.ui.menu.AddToPlaylistDialog
import com.mochyy.mochymusic.ui.theme.LookTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// press and hold the heart for a small menu: like, dislike, add to playlist; [button] gets what to run on the hold
@Composable
fun HeartHoldMenu(
    liked: Boolean,
    onLike: () -> Unit,
    button: @Composable (onHold: () -> Unit) -> Unit,
) {
    val connection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var canDislike by remember { mutableStateOf(false) }
    // the song it was opened on, so a song change behind the picker doesn't swap what gets added
    var adding by remember { mutableStateOf<MediaMetadata?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }

    Box {
        button {
            scope.launch {
                // only when whoever fills home or up next takes dislikes
                canDislike = connection?.canDislikeCurrent == true && withContext(Dispatchers.IO) { AppRoutes.dislikeTargets().isNotEmpty() }
                open = true
            }
        }
        if (open) {
            LookDropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                HeartMenuRow(
                    icon = if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                    text = stringResource(if (liked) R.string.menu_remove_from_liked else R.string.like),
                ) {
                    open = false
                    onLike()
                }
                if (canDislike) {
                    HeartMenuRow(R.drawable.thumb_down, stringResource(R.string.dislike)) {
                        open = false
                        connection?.dislikeCurrent()
                    }
                }
                HeartMenuRow(R.drawable.playlist_add, stringResource(R.string.add_to_playlist)) {
                    open = false
                    adding = connection?.mediaMetadata?.value
                    pickerOpen = true
                }
            }
        }
    }

    // stays here once closed, the add itself still runs in its scope
    adding?.let { song ->
        val database = LocalDatabase.current
        AddToPlaylistDialog(
            isVisible = pickerOpen,
            onGetSong = {
                // the playlist stores the song by id, so it has to be in the database first
                database.transaction { insert(song) }
                listOf(song.id)
            },
            onDismiss = { pickerOpen = false },
            topSongId = song.id,
            topSongArtworkUrl = song.thumbnailUrl,
        )
    }
}

@Composable
private fun HeartMenuRow(icon: Int, text: String, onClick: () -> Unit) {
    val ink = LookTheme.ink ?: Color.White
    LookDropdownMenuItem(
        text = { Text(text = text, color = ink) },
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp)) },
        onClick = onClick,
    )
}
