// HistoryActions.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Event
import com.mochyy.mochymusic.ui.component.TopToaster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object HistoryActions {
    // ticks on removal and undo, so Home reloads its history rows
    private val changeCount = MutableStateFlow(0)
    val changes: StateFlow<Int> get() = changeCount

    // one at a time, so a removal and its undo can never interleave
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun removeSong(context: Context, database: MusicDatabase, songId: String, thumbnail: String?) {
        scope.launch {
            var removed = emptyList<Event>()
            database.withTransaction {
                removed = eventsForSong(songId)
                if (removed.isNotEmpty()) deleteEventsForSong(songId)
            }
            if (removed.isEmpty()) return@launch
            changeCount.update { it + 1 }
            TopToaster.show(
                text = context.getString(R.string.removed_from_history_done),
                thumbnail = thumbnail,
                iconRes = R.drawable.delete,
                actionLabel = context.getString(R.string.undo),
                onAction = {
                    scope.launch {
                        database.withTransaction { removed.forEach { insert(it) } }
                        changeCount.update { it + 1 }
                    }
                },
            )
        }
    }
}
