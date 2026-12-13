// LocalSongRemoval.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import com.mochyy.mochymusic.di.ImportHistoryEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

// the local list shows every file imported from the phone whether or not it's in the library, so clearing a file's library date only sent it to the end of date added; remove from library on a file takes it out the way the remove from list sheet does, and the file itself stays on the phone
object LocalSongRemoval {
    // outlives the menu or swipe that asked, which closes as soon as it's tapped
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** true for a song that is a file imported from the phone */
    fun isPhoneFile(songId: String): Boolean = songId.startsWith("LOCAL_")

    /** takes the phone files among [songIds] out of the library and the local list, the rest are left alone */
    fun remove(context: Context, songIds: Collection<String>) {
        val files = songIds.filter(::isPhoneFile)
        if (files.isEmpty()) return
        val history = EntryPointAccessors.fromApplication(context.applicationContext, ImportHistoryEntryPoint::class.java).importHistory()
        scope.launch {
            runCatching { history.removeLocalSongs(files) }.onFailure { Timber.e(it, "removing local songs failed") }
        }
    }
}
