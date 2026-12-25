package com.mochyy.mochymusic.utils.chylog

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import com.mochyy.mochymusic.BuildConfig
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

// how many launches and crashes are kept before the oldest go
private const val KeptSessions = 6
private const val KeptCrashes = 12

// the whole-app log rolls over at this size, a few times, so a long session can't fill the phone
private const val AppLogKb = 4096
private const val AppLogFiles = 4

// what chy'logs records; crashes stay on, the other two only cover the launches they were turned on for
data class ChyLogSettings(
    val crash: Boolean = true,
    val playback: Boolean = false,
    val app: Boolean = false,
    val oneLaunch: Boolean = true,
)

// mochy's own logs, kept in files so they outlive logcat; everything here is a plain file so the chy'logs process can read and change it without the app running
object ChyLog {
    const val ProcessSuffix = ":chylog"
    internal const val SessionsFolder = "sessions"
    internal const val CrashesFolder = "crashes"
    internal const val AppLogName = "app.log"
    internal const val PlaybackLogName = "playback.log"
    internal const val InfoName = "info.txt"
    private const val Folder = "chylog"
    private const val SettingsName = "settings.properties"
    // left behind while logcat writes for us, so the next launch can stop one a hard kill orphaned
    private const val AppLiveName = "app.live"

    // read once at launch; off means nothing is ever written or listened to
    @Volatile var crashOn = true
        private set
    @Volatile var playbackOn = false
        private set
    @Volatile private var appOn = false

    private var playbackWriter: LogWriter? = null

    fun root(context: Context): File = File(context.applicationContext.filesDir, Folder)

    fun isLogProcess(): Boolean {
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { File("/proc/self/cmdline").readText().substringBefore('\u0000').trim() }.getOrNull()
        }
        return name?.endsWith(ProcessSuffix) == true
    }

    fun readSettings(context: Context): ChyLogSettings {
        val file = File(root(context), SettingsName)
        if (!file.exists()) return ChyLogSettings()
        val props = runCatching { Properties().apply { file.inputStream().use(::load) } }.getOrNull() ?: return ChyLogSettings()
        fun flag(key: String, default: Boolean) = props.getProperty(key)?.toBooleanStrictOrNull() ?: default
        return ChyLogSettings(
            crash = flag("crash", true),
            playback = flag("playback", false),
            app = flag("app", false),
            oneLaunch = flag("oneLaunch", true),
        )
    }

    fun saveSettings(context: Context, settings: ChyLogSettings) {
        val dir = root(context).apply { mkdirs() }
        val props = Properties().apply {
            setProperty("crash", settings.crash.toString())
            setProperty("playback", settings.playback.toString())
            setProperty("app", settings.app.toString())
            setProperty("oneLaunch", settings.oneLaunch.toString())
        }
        // written aside and moved in, so the app starting halfway through a save never reads half a file
        val temp = File(dir, "$SettingsName.tmp")
        runCatching {
            temp.outputStream().use { props.store(it, null) }
            temp.renameTo(File(dir, SettingsName))
        }
    }

    // called once from the app's start in the main process; with nothing turned on it's two file checks and done
    fun start(app: Application) {
        val root = root(app)
        val marker = File(root, AppLiveName)
        if (marker.exists()) {
            // read and cleared here so this launch's own marker can't be swept away, the walk through proc runs off the main thread
            val folder = runCatching { marker.readText() }.getOrNull()
            marker.delete()
            if (!folder.isNullOrBlank()) Thread({ stopOrphanLogcat(folder) }, "ChyLogSweep").apply { isDaemon = true }.start()
        }
        val settings = readSettings(app)
        crashOn = settings.crash
        if (!settings.playback && !settings.app) return
        // one launch only: the next start is back to normal without anyone remembering to turn it off
        if (settings.oneLaunch) saveSettings(app, settings.copy(playback = false, app = false))
        // a full disk or a bad folder costs this launch its logs, never the launch itself
        runCatching {
            val session = newSession(root)
            File(session, InfoName).writeText(infoText(settings))
            if (settings.playback) {
                playbackWriter = LogWriter(File(session, PlaybackLogName))
                playbackOn = true
                playback("log started")
            }
            if (settings.app) startAppLog(root, session)
        }.onFailure { Log.w("ChyLog", "Couldn't start this launch's logs", it) }
    }

    // a line for the playback log, a no-op unless it was turned on for this launch
    fun playback(line: String) {
        if (!playbackOn) return
        playbackWriter?.write(line)
    }

    // the listener the music service hangs on each player it builds, null when the playback log is off
    fun playbackListener(name: String): androidx.media3.exoplayer.analytics.AnalyticsListener? =
        if (playbackOn) ChyLogPlaybackListener(name) else null

    // kept next to last crash txt so a crash from any launch can still be read and shared later
    fun recordCrash(context: Context, report: String) {
        if (appOn) {
            // gives logcat a moment to write down the crash lines before the process goes
            runCatching { Thread.sleep(150) }
        }
        playbackWriter?.writeNow("crashed, see the crash log")
        if (!crashOn) return
        runCatching {
            val dir = File(root(context), CrashesFolder).apply { mkdirs() }
            File(dir, "${stamp(System.currentTimeMillis())}.txt").writeText(report)
            prune(dir, KeptCrashes)
        }
    }

    private fun newSession(root: File): File {
        val sessions = File(root, SessionsFolder).apply { mkdirs() }
        prune(sessions, KeptSessions - 1)
        return File(sessions, stamp(System.currentTimeMillis())).apply { mkdirs() }
    }

    // logcat itself writes the file and rolls it over, so recording costs this process nothing but starting it
    private fun startAppLog(root: File, session: File) {
        appOn = true
        // release builds have no tree, so the app's own lines would never reach logcat without one
        if (Timber.forest().isEmpty()) Timber.plant(ChyLogTree)
        Thread({
            runCatching {
                File(root, AppLiveName).writeText(session.absolutePath)
                val process = Runtime.getRuntime().exec(
                    arrayOf(
                        "logcat", "-v", "threadtime",
                        "-f", File(session, AppLogName).absolutePath,
                        "-r", AppLogKb.toString(), "-n", AppLogFiles.toString(),
                        "--pid", android.os.Process.myPid().toString(),
                    ),
                )
                // it writes to its file, never to us, so nothing needs reading
                process.outputStream.close()
                process.inputStream.close()
                process.errorStream.close()
            }.onFailure { Log.w("ChyLog", "Couldn't start the app log", it) }
        }, "ChyLog").apply { isDaemon = true }.start()
    }

    // a logcat left from a launch that was killed outright still waits on a process that's gone, so it's stopped here
    private fun stopOrphanLogcat(folder: String) {
        File("/proc").listFiles()?.forEach { entry ->
            val pid = entry.name.toIntOrNull() ?: return@forEach
            if (pid == android.os.Process.myPid()) return@forEach
            val cmdline = runCatching { File(entry, "cmdline").readText() }.getOrNull() ?: return@forEach
            if (cmdline.startsWith("logcat") && folder in cmdline) android.os.Process.killProcess(pid)
        }
    }

    private fun infoText(settings: ChyLogSettings): String = buildString {
        appendLine("mochy ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE} ${BuildConfig.ARCHITECTURE}")
        appendLine("built ${stamp(BuildConfig.BUILD_TIME_MILLIS)}")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), android ${Build.VERSION.RELEASE} sdk ${Build.VERSION.SDK_INT}")
        appendLine("abis ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("started ${stamp(System.currentTimeMillis())}")
        appendLine("logs ${listOfNotNull("playback".takeIf { settings.playback }, "app".takeIf { settings.app }).joinToString()}")
    }

    private fun prune(dir: File, keep: Int) {
        val all = dir.listFiles()?.sortedByDescending { it.name } ?: return
        all.drop(keep.coerceAtLeast(0)).forEach { it.deleteRecursively() }
    }

    internal fun stamp(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(millis))
}

// sends timber's lines to logcat with one fixed tag, no stack walk to name them, so a release build's app log has them too
private object ChyLogTree : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        Log.println(priority, tag ?: "Mochy", if (t == null) message else "$message\n${Log.getStackTraceString(t)}")
    }
}

// one file written on its own thread, so the player's thread only hands over a string
internal class LogWriter(private val file: File) {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ChyLogWriter").apply { isDaemon = true }
    }
    private val clock = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun write(line: String) {
        val at = System.currentTimeMillis()
        executor.execute { append(at, line) }
    }

    // straight away on the calling thread, for the last words before a crash
    fun writeNow(line: String) {
        synchronized(this) { append(System.currentTimeMillis(), line) }
    }

    private fun append(at: Long, line: String) = synchronized(this) {
        runCatching { file.appendText("${clock.format(Date(at))} $line\n") }
    }
}
