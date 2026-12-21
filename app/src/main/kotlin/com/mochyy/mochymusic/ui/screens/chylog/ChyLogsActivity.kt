package com.mochyy.mochymusic.ui.screens.chylog

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.lifecycle.lifecycleScope
import com.mochyy.mochymusic.utils.chylog.ChyLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// how long android gets to let go of the old app process before the fresh one starts
private const val RestartGapMs = 400L

// cilok
class ChyLogsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                ChyLogsScreen(onRestart = { lifecycleScope.launch { restartMochy(this@ChyLogsActivity) } })
            }
        }
    }
}

// stops the running app and opens it fresh, so what was just turned on records from its very first line
private suspend fun restartMochy(context: Context) {
    val am = context.getSystemService(ActivityManager::class.java)
    am?.runningAppProcesses?.forEach { process ->
        if (process.pid != android.os.Process.myPid() && !process.processName.endsWith(ChyLog.ProcessSuffix)) {
            android.os.Process.killProcess(process.pid)
        }
    }
    delay(RestartGapMs)
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
}
