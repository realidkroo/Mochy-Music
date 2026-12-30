package com.mochyy.mochymusic.utils

import android.content.Context
import java.io.File

// android compiles each effect the first time it's drawn, up to 50 ms of standing still, and forgets them all with every app update, so a copy waits beside them and moves back in on the next start (android itself drops files that no longer fit the graphics driver)
object ShaderKeep {
    private const val Suffix = "shaders_cache"

    /** before anything is drawn, the files are read once when the first window opens */
    fun restore(context: Context) = quietly {
        val live = live(context)
        if (live.shaders().isNotEmpty()) return@quietly
        val kept = kept(context).shaders().ifEmpty { return@quietly }
        live.mkdirs()
        // moved instead of copied, that costs a start nothing
        kept.forEach { it.renameTo(File(live, it.name)) }
    }

    /** when the app leaves the screen, only copies what changed since the last time */
    @Synchronized
    fun save(context: Context) = quietly {
        val kept = kept(context)
        for (file in live(context).shaders()) {
            val copy = File(kept, file.name)
            if (copy.length() == file.length() && copy.lastModified() >= file.lastModified()) continue
            kept.mkdirs()
            val half = File(kept, file.name + ".half")
            file.inputStream().use { from -> half.outputStream().use { from.copyTo(it) } }
            if (!half.renameTo(copy)) half.delete()
        }
    }

    private fun File.shaders(): List<File> = listFiles { file -> file.isFile && file.name.endsWith(Suffix) && file.length() > 0L }.orEmpty().toList()

    private fun live(context: Context) = context.unlocked().codeCacheDir

    private fun kept(context: Context) = File(context.unlocked().noBackupFilesDir, "shaders")

    // the graphics files live in the storage that's open before the phone is unlocked
    private fun Context.unlocked(): Context = createDeviceProtectedStorageContext()

    // only a head start, so nothing that goes wrong here may keep the app from opening
    private inline fun quietly(block: () -> Unit) {
        runCatching(block)
    }
}
