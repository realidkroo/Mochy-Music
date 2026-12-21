package com.mochyy.mochymusic.ui.screens.chylog

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.chylog.ChyLog
import com.mochyy.mochymusic.utils.chylog.ChyLogEntries
import com.mochyy.mochymusic.utils.chylog.ChyLogEntry
import com.mochyy.mochymusic.utils.chylog.ChyLogKind
import com.mochyy.mochymusic.utils.chylog.ChyLogSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LineColor = Color(0xFFBDBDBD)
private val HeaderColor = Color(0xFFA3A3A3)
private val DimColor = Color(0xFF5C5C5C)
private val Gutter = 34.dp
// the section's words sit a hair right of the title, like the design
private val SectionIndent = 5.dp

// the date the way the design writes it, release date and log rows alike
private fun shortDate(millis: Long): String = SimpleDateFormat("dd,MM,yy HH:mm:ss", Locale.US).format(Date(millis))

// chy'logs: the build, the device, which logs the next launch records, and every saved log, a tap shares it
@Composable
fun ChyLogsScreen(onRestart: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<ChyLogSettings?>(null) }
    var entries by remember { mutableStateOf<List<ChyLogEntry>>(emptyList()) }
    var preparing by remember { mutableStateOf<String?>(null) }

    // read again each time it comes back, the app may have written a launch or a crash in between
    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            val (loadedSettings, loadedEntries) = withContext(Dispatchers.IO) {
                ChyLog.readSettings(context) to ChyLogEntries.load(context)
            }
            settings = loadedSettings
            entries = loadedEntries
        }
        onPauseOrDispose { job.cancel() }
    }

    val change: (ChyLogSettings) -> Unit = { next ->
        settings = next
        scope.launch(Dispatchers.IO) { ChyLog.saveSettings(context, next) }
    }
    val share: (ChyLogEntry) -> Unit = share@{ entry ->
        if (preparing != null) return@share
        scope.launch {
            preparing = entry.key
            val file = withContext(Dispatchers.IO) { ChyLogEntries.prepareShare(context, entry) }
            preparing = null
            if (file == null || !shareFile(context, file)) {
                Toast.makeText(context, R.string.chylog_share_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = Gutter),
    ) {
        Spacer(Modifier.height(64.dp))
        Text(
            text = stringResource(R.string.chylog_title),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            letterSpacing = (-0.05).em,
        )
        AppInfo()
        DeviceInfo()
        settings?.let { NextLaunch(it, change, onRestart) }
        SavedLogs(
            entries = entries,
            preparing = preparing,
            onShare = share,
            onClear = {
                entries = emptyList()
                scope.launch(Dispatchers.IO) { ChyLogEntries.clear(context) }
            },
        )
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun AppInfo() {
    val name = BuildConfig.VERSION_NAME
    Section(stringResource(R.string.chylog_app_info), first = true) {
        MonoLine(stringResource(R.string.chylog_version, name.substringBefore(" build#")))
        MonoLine(stringResource(R.string.chylog_build, name.substringAfter("build#", BuildConfig.VERSION_CODE.toString())))
        val built = BuildConfig.BUILD_TIME_MILLIS.takeIf { it > 0L }?.let(::shortDate) ?: "-"
        MonoLine(stringResource(R.string.chylog_release_date, built))
    }
}

@Composable
private fun DeviceInfo() {
    Section(stringResource(R.string.chylog_device)) {
        MonoLine(stringResource(R.string.chylog_model, "${Build.MANUFACTURER} ${Build.MODEL}".uppercase(Locale.ROOT)))
        MonoLine(stringResource(R.string.chylog_android, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
    }
}

@Composable
private fun NextLaunch(settings: ChyLogSettings, onChange: (ChyLogSettings) -> Unit, onRestart: () -> Unit) {
    Section(stringResource(R.string.chylog_next_launch)) {
        ToggleLine(stringResource(R.string.chylog_crash), settings.crash) { onChange(settings.copy(crash = !settings.crash)) }
        ToggleLine(stringResource(R.string.chylog_playback), settings.playback) { onChange(settings.copy(playback = !settings.playback)) }
        ToggleLine(stringResource(R.string.chylog_whole_app), settings.app) { onChange(settings.copy(app = !settings.app)) }
        ToggleLine(stringResource(R.string.chylog_one_launch), settings.oneLaunch) { onChange(settings.copy(oneLaunch = !settings.oneLaunch)) }
        TapLine(stringResource(R.string.chylog_restart), Color.White, onRestart)
    }
}

@Composable
private fun SavedLogs(
    entries: List<ChyLogEntry>,
    preparing: String?,
    onShare: (ChyLogEntry) -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    Section(stringResource(R.string.chylog_logs)) {
        if (entries.isEmpty()) {
            MonoLine(stringResource(R.string.chylog_empty), DimColor)
            return@Section
        }
        for (entry in entries) {
            val trailing = when {
                preparing == entry.key -> stringResource(R.string.chylog_preparing)
                entry.bytes > 0L -> Formatter.formatShortFileSize(context, entry.bytes).uppercase(Locale.ROOT)
                else -> ""
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onShare(entry) }
                    .padding(vertical = 6.dp),
            ) {
                MonoText(shortDate(entry.at), LineColor)
                Spacer(Modifier.width(12.dp))
                MonoText(kindLabel(entry), Color.White, Modifier.weight(1f))
                MonoText(trailing, DimColor)
            }
        }
        TapLine(stringResource(R.string.chylog_clear), DimColor, onClear)
    }
}

@Composable
private fun kindLabel(entry: ChyLogEntry): String = when (entry.kind) {
    ChyLogKind.LAUNCH -> entry.parts.map { part ->
        if (part == "playback") stringResource(R.string.chylog_playback) else stringResource(R.string.chylog_kind_app)
    }.joinToString(" ")
    ChyLogKind.CRASH -> stringResource(R.string.chylog_kind_crash)
    ChyLogKind.NATIVE_CRASH -> stringResource(R.string.chylog_kind_native_crash)
    ChyLogKind.ANR -> stringResource(R.string.chylog_kind_anr)
    ChyLogKind.LOW_MEMORY -> stringResource(R.string.chylog_kind_low_memory)
}

@Composable
private fun Section(title: String, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(if (first) 10.dp else 30.dp))
    Column(modifier = Modifier.padding(start = SectionIndent)) {
        Text(
            text = title,
            color = HeaderColor,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            letterSpacing = (-0.04).em,
        )
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun ToggleLine(label: String, on: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
    ) {
        MonoText(label, LineColor, Modifier.weight(1f))
        MonoText(stringResource(if (on) R.string.chylog_on else R.string.chylog_off), if (on) Color.White else DimColor)
    }
}

@Composable
private fun TapLine(label: String, color: Color, onClick: () -> Unit) {
    MonoText(
        text = label,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    )
}

@Composable
private fun MonoLine(text: String, color: Color = LineColor) = MonoText(text, color)

@Composable
private fun MonoText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        maxLines = 1,
        modifier = modifier,
    )
}

// the copy goes through chy'logs' own provider, granted to whichever app is picked
private fun shareFile(context: Context, file: java.io.File): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.chylog", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (file.extension == "zip") "application/zip" else "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}.isSuccess
