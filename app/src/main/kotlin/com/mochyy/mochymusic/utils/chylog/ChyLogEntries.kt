package com.mochyy.mochymusic.utils.chylog

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.mochyy.mochymusic.utils.CrashHandler
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// what one row in chy'logs stands for
enum class ChyLogKind { LAUNCH, CRASH, NATIVE_CRASH, ANR, LOW_MEMORY }

// one saved log: a launch's files, a crash report, or an exit android remembered (anr, native crash, killed for memory)
class ChyLogEntry(
    val key: String,
    val at: Long,
    val kind: ChyLogKind,
    val bytes: Long,
    // for a launch: which logs it holds
    val parts: List<String> = emptyList(),
    internal val file: File? = null,
    internal val exit: Any? = null,
)

// the share copy is built here, never in the app's own files
private const val ShareFolder = "chylog_share"
private const val ClearedName = "cleared"
private const val MaxTraceBytes = 1 shl 20
// a java crash android remembers too, already covered by a crash report this close in time
private const val SameCrashMs = 10_000L

object ChyLogEntries {

    // reads folders and android's exit list, so it belongs off the main thread
    fun load(context: Context): List<ChyLogEntry> {
        val root = ChyLog.root(context)
        val sessions = File(root, ChyLog.SessionsFolder).listFiles().orEmpty().mapNotNull { dir ->
            val at = parseStamp(dir.name) ?: return@mapNotNull null
            val files = dir.listFiles().orEmpty()
            val parts = buildList {
                if (files.any { it.name == ChyLog.PlaybackLogName }) add(ChyLog.PlaybackLogName.substringBefore('.'))
                if (files.any { it.name.startsWith(ChyLog.AppLogName) }) add(ChyLog.AppLogName.substringBefore('.'))
            }
            ChyLogEntry("s:${dir.name}", at, ChyLogKind.LAUNCH, files.sumOf { it.length() }, parts, file = dir)
        }
        val crashes = File(root, ChyLog.CrashesFolder).listFiles().orEmpty().mapNotNull { file ->
            val at = parseStamp(file.nameWithoutExtension) ?: return@mapNotNull null
            ChyLogEntry("c:${file.name}", at, ChyLogKind.CRASH, file.length(), file = file)
        }
        val exits = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) exitEntries(context, crashes) else emptyList()
        val cleared = runCatching { File(root, ClearedName).readText().toLong() }.getOrDefault(0L)
        return (sessions + crashes + exits).filter { it.at > cleared }.sortedByDescending { it.at }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun exitEntries(context: Context, crashes: List<ChyLogEntry>): List<ChyLogEntry> {
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        val infos = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 24) }.getOrNull() ?: return emptyList()
        return infos.mapNotNull { info ->
            val kind = when (info.reason) {
                ApplicationExitInfo.REASON_CRASH -> ChyLogKind.CRASH
                ApplicationExitInfo.REASON_CRASH_NATIVE -> ChyLogKind.NATIVE_CRASH
                ApplicationExitInfo.REASON_ANR -> ChyLogKind.ANR
                ApplicationExitInfo.REASON_LOW_MEMORY -> ChyLogKind.LOW_MEMORY
                else -> return@mapNotNull null
            }
            if (kind == ChyLogKind.CRASH && crashes.any { kotlin.math.abs(it.at - info.timestamp) < SameCrashMs }) return@mapNotNull null
            ChyLogEntry("e:${info.timestamp}:${info.pid}", info.timestamp, kind, 0L, exit = info)
        }
    }

    // wipes the launches and crash reports, and hides android's exit list up to now since that one can't be deleted
    fun clear(context: Context) {
        val root = ChyLog.root(context)
        File(root, ChyLog.SessionsFolder).deleteRecursively()
        File(root, ChyLog.CrashesFolder).deleteRecursively()
        root.mkdirs()
        runCatching { File(root, ClearedName).writeText(System.currentTimeMillis().toString()) }
    }

    // a copy with tokens and cookies taken out, scrubbed here once instead of on every line written
    fun prepareShare(context: Context, entry: ChyLogEntry): File? = runCatching {
        val out = File(context.cacheDir, ShareFolder).apply {
            deleteRecursively()
            mkdirs()
        }
        val name = "chylog_${ChyLog.stamp(entry.at)}"
        when {
            entry.kind == ChyLogKind.LAUNCH && entry.file != null -> zipSession(entry.file, File(out, "$name.zip"))
            entry.file != null -> File(out, "$name.txt").apply { writeText(CrashHandler.sanitizeCrashLog(entry.file.readText())) }
            entry.exit != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                File(out, "$name.txt").apply { writeText(CrashHandler.sanitizeCrashLog(exitText(entry.exit))) }
            else -> null
        }
    }.getOrNull()

    private fun zipSession(dir: File, target: File): File {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            val writer = zip.bufferedWriter()
            dir.listFiles().orEmpty().sortedBy { it.name }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                // in chunks of lines, so a 16 mb app log never sits in memory whole
                file.bufferedReader().useLines { lines ->
                    lines.chunked(2000).forEach { chunk ->
                        writer.write(CrashHandler.sanitizeCrashLog(chunk.joinToString("\n", postfix = "\n")))
                    }
                }
                writer.flush()
                zip.closeEntry()
            }
        }
        return target
    }

    // takes the exit as any, so nothing on older androids ever names a class they don't have
    @RequiresApi(Build.VERSION_CODES.R)
    private fun exitText(exit: Any): String = buildString {
        val info = exit as ApplicationExitInfo
        appendLine("reason ${info.reason} status ${info.status} importance ${info.importance}")
        appendLine("process ${info.processName} pid ${info.pid}")
        appendLine("at ${ChyLog.stamp(info.timestamp)}")
        appendLine("pss ${info.pss} kb rss ${info.rss} kb")
        appendLine("description ${info.description}")
        // an anr's thread dump says where the main thread was stuck; a native crash's trace is a binary tombstone, so it stays out
        if (info.reason == ApplicationExitInfo.REASON_ANR) {
            val trace = runCatching {
                info.traceInputStream?.use { stream ->
                    val bytes = stream.readNBytesCompat(MaxTraceBytes)
                    String(bytes)
                }
            }.getOrNull()
            if (trace != null) {
                appendLine()
                append(trace)
            }
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseStamp(name: String): Long? =
        runCatching { SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).parse(name)?.time }.getOrNull()
}
