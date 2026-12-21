// HistoryActions.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.ui.component.TopToaster

// taking one song out of listen history from wherever its menu was opened, with an undo in its toast like the recommendation actions
object HistoryActions {
    fun removeSong(context: Context, database: MusicDatabase, songId: String, thumbnail: String?) {
        database.transaction {
            val removed = eventsForSong(songId)
            if (removed.isEmpty()) return@transaction
            deleteEventsForSong(songId)
            TopToaster.show(
                text = context.getString(R.string.removed_from_history_done),
                thumbnail = thumbnail,
                iconRes = R.drawable.delete,
                actionLabel = context.getString(R.string.undo),
                onAction = {
                    database.transaction {
                        removed.forEach { insert(it) }
                    }
                },
            )
        }
    }
}
