package com.mochyy.mochymusic.ui.player.lockscreen

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.mochyy.mochymusic.constants.LockScreenStyle
import com.mochyy.mochymusic.constants.LockScreenStyleKey
import com.mochyy.mochymusic.ui.player.bedside.canShowOnLockScreen
import com.mochyy.mochymusic.ui.player.bedside.openLockScreenAccess
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import timber.log.Timber

// coordinates when the lock screen player launches and avoids fighting Bedside or re-opening after the user explicitly dismissed it
internal object LockScreenController {
    @Volatile
    var isVisible: Boolean = false

    // set when the user explicitly exits back to the system lock screen; cleared once the screen turns off again or the phone unlocks
    @Volatile
    var dismissedWhileLocked: Boolean = false

    // set by BedsideWindowFlags while Bedside itself is standing over the lock screen
    @Volatile
    var bedsideOverLockScreen: Boolean = false

    fun currentStyle(context: Context): LockScreenStyle {
        val raw = runCatching { context.dataStore.get(LockScreenStyleKey, LockScreenStyle.OFF.name) }
            .getOrDefault(LockScreenStyle.OFF.name)
        return LockScreenStyle.entries.firstOrNull { it.name == raw } ?: LockScreenStyle.OFF
    }

    fun isEnabled(context: Context): Boolean = currentStyle(context) != LockScreenStyle.OFF

    // MIUI/HyperOS blocks setShowWhenLocked until enabled; Android 10+ restricts background Activity starts from a Service unless overlay is granted
    fun needsLockScreenPermission(context: Context): Boolean {
        if (!canShowOnLockScreen(context)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) return true
        return false
    }

    fun openNeededPermission(context: Context) {
        if (!canShowOnLockScreen(context)) {
            openLockScreenAccess(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }

    fun onScreenOff(context: Context, isPlaying: Boolean) {
        dismissedWhileLocked = false
        if (!isPlaying || bedsideOverLockScreen) return
        if (!isEnabled(context)) return
        launch(context)
    }

    fun onScreenOn(context: Context, isPlaying: Boolean) {
        if (!isPlaying || bedsideOverLockScreen || dismissedWhileLocked || isVisible) return
        if (!isEnabled(context)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) return
        launch(context)
    }

    fun onUserPresent() {
        dismissedWhileLocked = false
    }

    private fun launch(context: Context) {
        runCatching {
            val intent = Intent(context, LockScreenActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            }
            context.startActivity(intent)
        }.onFailure { e ->
            Timber.tag("LockScreenController").d(e, "Lock screen launch deferred by system")
        }
    }
}
