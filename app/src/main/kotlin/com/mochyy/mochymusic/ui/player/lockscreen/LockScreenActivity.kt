package com.mochyy.mochymusic.ui.player.lockscreen

import com.mochyy.mochymusic.modules.skin.ActiveSkin
import android.content.pm.ActivityInfo
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.BlurQualityKey
import com.mochyy.mochymusic.constants.LockScreenAlwaysOnKey
import com.mochyy.mochymusic.constants.LockScreenStyle
import com.mochyy.mochymusic.constants.LockScreenStyleKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.playback.DownloadUtil
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.MusicService.MusicBinder
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.player.styles.LocalStyleShowing
import com.mochyy.mochymusic.ui.theme.DefaultThemeColor
import com.mochyy.mochymusic.ui.theme.MochyTheme
import com.mochyy.mochymusic.ui.theme.extractThemeColor
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import javax.inject.Inject

// dedicated lock screen player host in its own task: never exposes MainActivity or the library while locked, finishes the instant the phone unlocks or the user exits
@AndroidEntryPoint
class LockScreenActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.mochyy.mochymusic.i18n.AppLanguage.wrapActivityContext(newBase))
    }

    @Inject lateinit var database: MusicDatabase
    @Inject lateinit var downloadUtil: DownloadUtil

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)
    private var artworkColor by mutableStateOf(DefaultThemeColor)
    private var unlockReceiverRegistered = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                LockScreenController.onUserPresent()
                finishQuietly()
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service !is MusicBinder) return
            val previous = playerConnection
            playerConnection = PlayerConnection(this@LockScreenActivity, service, database, lifecycleScope).also {
                it.isUiVisible.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }
            previous?.dispose()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // stand cleanly over the keyguard without dismissing it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        com.mochyy.mochymusic.ui.utils.ScreenProtection.follow(this)

        // if already unlocked by the time the activity launched, vanish immediately
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard != null && !keyguard.isKeyguardLocked) {
            finishQuietly()
            return
        }

        ContextCompat.registerReceiver(
            this,
            unlockReceiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        unlockReceiverRegistered = true

        setContent {
            val style by rememberEnumPreference(LockScreenStyleKey, LockScreenStyle.OFF)
            val blurQuality by rememberEnumPreference(BlurQualityKey, BlurQuality.HIGH)
            val alwaysOn by rememberPreference(LockScreenAlwaysOnKey, defaultValue = false)

            DisposableEffect(alwaysOn) {
                if (alwaysOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(style) {
                if (style == LockScreenStyle.OFF) finishQuietly()
            }

            // some module lock screens are only drawn for an upright phone
            val upright = style == LockScreenStyle.MODULE && ActiveSkin.lockStyle?.player?.uprightOnly == true
            LaunchedEffect(upright) {
                requestedOrientation = if (upright) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }

            // extract artwork color for Turntable tint and custom module skins
            LaunchedEffect(playerConnection) {
                val connection = playerConnection ?: return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    connection.service.currentMediaMetadata.collectLatest { song ->
                        val url = song?.thumbnailUrl
                        if (url == null) {
                            artworkColor = DefaultThemeColor
                            return@collectLatest
                        }
                        val extracted = com.mochyy.mochymusic.ui.theme.ArtworkPaletteRepository
                            .load(this@LockScreenActivity, url)
                            ?.themeColor
                        if (extracted != null) artworkColor = extracted
                    }
                }
            }

            MochyTheme(darkTheme = true, pureBlack = true) {
                CompositionLocalProvider(
                    LocalDatabase provides database,
                    LocalPlayerConnection provides playerConnection,
                    LocalDownloadUtil provides downloadUtil,
                    LocalArtworkColor provides artworkColor,
                    LocalBlurQuality provides blurQuality,
                    LocalStyleShowing provides { true },
                ) {
                    val onDismiss: () -> Unit = {
                        LockScreenController.dismissedWhileLocked = true
                        finishQuietly()
                    }
                    val onUnlock: () -> Unit = {
                        LockScreenController.dismissedWhileLocked = true
                        requestUnlockOrDismiss()
                    }
                    LockScreenSafeguardHost(
                        isCustomModule = style == LockScreenStyle.MODULE,
                        onDismiss = onDismiss,
                        onUnlock = onUnlock,
                    ) {
                        when (style) {
                            LockScreenStyle.FLAGSHIP -> FlagshipLockScreen(preview = false)
                            LockScreenStyle.TURNTABLE -> TurntableLockScreen(preview = false)
                            LockScreenStyle.MODULE -> ModuleLockScreenContent(preview = false, onExit = onDismiss)
                            LockScreenStyle.OFF -> Unit
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        LockScreenController.isVisible = true
        playerConnection?.isUiVisible?.value = true
        bindService(Intent(this, MusicService::class.java), serviceConnection, BIND_AUTO_CREATE)
    }

    override fun onResume() {
        super.onResume()
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard != null && !keyguard.isKeyguardLocked) {
            finishQuietly()
        }
    }

    override fun onStop() {
        LockScreenController.isVisible = false
        playerConnection?.isUiVisible?.value = false
        runCatching { unbindService(serviceConnection) }
        super.onStop()
    }

    override fun onDestroy() {
        LockScreenController.isVisible = false
        if (unlockReceiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            unlockReceiverRegistered = false
        }
        playerConnection?.dispose()
        playerConnection = null
        super.onDestroy()
    }

    // swipe-up unlock asks keyguard to dismiss (pops PIN/biometric on secure lock or unlocks directly on swipe lock); on error/cancel or pre-27 it falls back to closing cleanly
    private fun requestUnlockOrDismiss() {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && keyguard != null && keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        LockScreenController.onUserPresent()
                        finishQuietly()
                    }

                    override fun onDismissCancelled() {
                        finishQuietly()
                    }

                    override fun onDismissError() {
                        finishQuietly()
                    }
                },
            )
        } else {
            finishQuietly()
        }
    }

    private fun finishQuietly() {
        if (isFinishing || isDestroyed) return
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
