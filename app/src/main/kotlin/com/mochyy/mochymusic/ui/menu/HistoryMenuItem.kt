// HistoryMenuItem.kt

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
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.utils.HistoryActions

// remove from history for any song menu, not just the history screen: shown when the song has plays to remove, or when the caller already knows it does (a history row, a remote history token); onRemoved carries that caller's extra half, like telling youtube, which undo does not take back
@Composable
fun removeFromHistoryMenuItem(
    songId: String,
    thumbnail: String?,
    onDismiss: () -> Unit,
    forceShow: Boolean = false,
    onRemoved: () -> Unit = {},
): Material3MenuItemData? {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val historyCount by remember(database, songId) { database.songHistoryCount(songId) }
        .collectAsState(initial = if (forceShow) 1 else 0)
    if (!forceShow && historyCount == 0) return null
    return Material3MenuItemData(
        title = { Text(text = stringResource(R.string.remove_from_history)) },
        icon = { Icon(painter = painterResource(R.drawable.delete), contentDescription = null) },
        onClick = {
            onDismiss()
            HistoryActions.removeSong(context, database, songId, thumbnail)
            onRemoved()
        },
    )
}
