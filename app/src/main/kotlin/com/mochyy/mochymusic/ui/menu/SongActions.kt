package com.mochyy.mochymusic.ui.menu

import android.content.Context
import android.content.Intent
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.media3.exoplayer.offline.Download
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.SheetActionCard
import com.mochyy.mochymusic.ui.component.SheetActionCardRow

@Composable
internal fun SongQueueCards(onNext: () -> Unit, onQueue: () -> Unit) {
    SheetActionCardRow {
        SheetActionCard(R.drawable.playlist_play, stringResource(R.string.play_next), onNext, Modifier.weight(1f))
        SheetActionCard(R.drawable.queue_music, stringResource(R.string.add_to_queue), onQueue, Modifier.weight(1f))
    }
}

internal fun songAction(icon: Int, title: @Composable () -> String, action: () -> Unit) =
    Material3MenuItemData(
        icon = { Icon(painterResource(icon), null) },
        title = { Text(title()) },
        onClick = action,
    )

internal fun selectSongAction(onSelect: (() -> Unit)?, dismiss: () -> Unit) = onSelect?.let {
    songAction(R.drawable.check, { stringResource(R.string.mixit_select) }) { dismiss(); it() }
}

internal fun songDownloadAction(state: Int?, onDownload: () -> Unit, onRemove: () -> Unit) = when (state) {
    Download.STATE_COMPLETED -> songAction(R.drawable.offline, { stringResource(R.string.remove_download) }, onRemove)
    Download.STATE_QUEUED, Download.STATE_DOWNLOADING, Download.STATE_RESTARTING ->
        songAction(R.drawable.close, { "Cancel download" }, onRemove)
    else -> songAction(R.drawable.download, { stringResource(R.string.action_download) }, onDownload)
}

// Navidrome artwork and stream URLs carry account credentials. Share only the display text.
internal fun shareTrackText(context: Context, title: String, artist: String, album: String?) {
    val share = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, listOfNotNull(title, artist, album).joinToString(" — "))
    context.startActivity(Intent.createChooser(share, null))
}
