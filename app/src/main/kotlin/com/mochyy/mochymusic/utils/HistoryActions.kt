// HistoryActions.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.ui.component.TopToaster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object HistoryActions {
    // ticks on removal and undo, so Home reloads its history rows
    private val changeCount = MutableStateFlow(0)
    val changes: StateFlow<Int> get() = changeCount

    fun removeSong(context: Context, database: MusicDatabase, songId: String, thumbnail: String?) {
        database.transaction {
            val removed = eventsForSong(songId)
            if (removed.isEmpty()) return@transaction
            deleteEventsForSong(songId)
            changeCount.value++
            TopToaster.show(
                text = context.getString(R.string.removed_from_history_done),
                thumbnail = thumbnail,
                iconRes = R.drawable.delete,
                actionLabel = context.getString(R.string.undo),
                onAction = {
                    database.transaction {
                        removed.forEach { insert(it) }
                        changeCount.value++
                    }
                },
            )
        }
    }
}
