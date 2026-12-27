// MainActivity.kt

package com.mochyy.mochymusic

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.mochyy.mochymusic.ui.component.LocalSharedTransitionScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.areNavigationBarsVisible
import androidx.compose.foundation.layout.areStatusBarsVisible
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateFloatAsState
import com.mochyy.mochymusic.ui.component.lookScreen
import com.mochyy.mochymusic.ui.component.lookTransitionGlitch
import androidx.compose.ui.draw.drawWithCache
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.isWideLayout
import com.mochyy.mochymusic.link.isTelevision
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AppBarHeight
import com.mochyy.mochymusic.constants.DarkModeKey
import com.mochyy.mochymusic.ui.utils.defaultMotionEnter
import com.mochyy.mochymusic.ui.utils.defaultMotionExit
import com.mochyy.mochymusic.ui.theme.ForceDarkTheme
import com.mochyy.mochymusic.constants.DefaultOpenTabKey
import com.mochyy.mochymusic.constants.CropAlbumArtKey
import com.mochyy.mochymusic.constants.GridItemsSizeKey
import com.mochyy.mochymusic.constants.GridItemSize
import com.mochyy.mochymusic.constants.SwipeToSongKey
import com.mochyy.mochymusic.constants.DynamicThemeKey
import com.mochyy.mochymusic.constants.EnableHighRefreshRateKey
import com.mochyy.mochymusic.constants.MiniPlayerBottomSpacing
import com.mochyy.mochymusic.constants.MiniPlayerHeight
import com.mochyy.mochymusic.constants.NavigationBarHeight
import com.mochyy.mochymusic.constants.SlimNavBarHeight
import com.mochyy.mochymusic.constants.SlimNavBarKey
import com.mochyy.mochymusic.constants.StopMusicOnTaskClearKey

import com.mochyy.mochymusic.core.updater.getAutoUpdateCheckSetting
import com.mochyy.mochymusic.core.updater.isNewerVersion
import com.mochyy.mochymusic.core.updater.saveUpdateAvailableState
import com.mochyy.mochymusic.core.updater.getUpdateNotificationsSetting
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.constants.PauseListenHistoryKey
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.constants.PureBlackKey
import com.mochyy.mochymusic.constants.SelectedThemeColorKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.DownloadUtil
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.MusicService.MusicBinder
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.AppNavigationBar
import com.mochyy.mochymusic.ui.component.navigateToTab
import com.mochyy.mochymusic.ui.component.LookTopBar
import com.mochyy.mochymusic.ui.component.onTabTapped
import com.mochyy.mochymusic.ui.component.LocalBottomSheetPageState
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.BottomSheetState
import com.mochyy.mochymusic.ui.component.rememberBottomSheetState
import com.mochyy.mochymusic.ui.component.shimmer.ShimmerTheme
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.player.BottomSheetPlayer
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.search.requestSearchFocus
import com.mochyy.mochymusic.ui.screens.search.searchRoute
import com.mochyy.mochymusic.ui.screens.navigationBuilder
import com.mochyy.mochymusic.ui.screens.DarkMode
import com.mochyy.mochymusic.ui.screens.NavigationTab
import com.mochyy.mochymusic.ui.theme.ColorSaver
import com.mochyy.mochymusic.ui.theme.DefaultThemeColor
import com.mochyy.mochymusic.ui.theme.MochyTheme
import com.mochyy.mochymusic.ui.theme.extractThemeColor
import com.mochyy.mochymusic.ui.utils.appBarScrollBehavior
import com.mochyy.mochymusic.ui.utils.resetHeightOffset
import com.mochyy.mochymusic.ui.utils.handOffToLaunchIntro
import com.mochyy.mochymusic.ui.launch.LaunchGate
import com.mochyy.mochymusic.ui.launch.LaunchIntroOverlay
import com.mochyy.mochymusic.ui.launch.LaunchIntroState
import com.mochyy.mochymusic.ui.launch.LocalLaunchIntro
import com.mochyy.mochymusic.ui.launch.launchRise
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.utils.reportException
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import com.mochyy.mochymusic.ui.screens.setup.SetupWizardContainer
import kotlinx.coroutines.Dispatchers
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import com.mochyy.mochymusic.ui.component.listensForBar

private const val BackgroundZoomOnExpand = true

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")

private const val SETUP_MARKER_FILE = "setup_wizard_completed"

private fun hasOnboardedOnThisInstall(context: android.content.Context): Boolean {
    if (runCatching { java.io.File(context.noBackupFilesDir, SETUP_MARKER_FILE).exists() }.getOrDefault(false)) {
        return true
    }

    if (isUpgradedInstall(context)) {
        markOnboardedOnThisInstall(context)
        return true
    }
    return false
}

/** True when this package has been updated in place at least once, i.e. it is not a fresh install. */
private fun isUpgradedInstall(context: android.content.Context): Boolean =
    runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.lastUpdateTime > info.firstInstallTime
    }.getOrDefault(false)

// also called by the import once it has swapped the old library in, so onboarding doesn't show again
internal fun markOnboardedOnThisInstall(context: android.content.Context) {
    runCatching { java.io.File(context.noBackupFilesDir, SETUP_MARKER_FILE).createNewFile() }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.mochyy.mochymusic.i18n.AppLanguage.wrapActivityContext(newBase))
    }
    companion object {
        private const val ACTION_SEARCH = "com.mochyy.mochymusic.action.SEARCH"
        private const val ACTION_LIBRARY = "com.mochyy.mochymusic.action.LIBRARY"
    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var sharedPlaylists: dagger.Lazy<com.mochyy.mochymusic.social.SharedPlaylists>

    @Inject
    lateinit var essentialPacks: dagger.Lazy<com.mochyy.mochymusic.modules.EssentialPacks>

    @Inject
    lateinit var specialPacks: dagger.Lazy<com.mochyy.mochymusic.modules.special.SpecialPacks>

    // made only when first used, so a phone with nothing paired never builds it on the way in
    @Inject
    lateinit var phoneLink: dagger.Lazy<com.mochyy.mochymusic.link.phone.PhoneLinkHost>

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    /** Bumped when launched from an update notification; the composition opens the version sheet. */
    private var openUpdateRequests by mutableStateOf(0)

    // the device link's notification asks for its sheet through this
    private var openDevicesRequests by mutableStateOf(0)

    /** A fresh launch from the launcher plays the launch intro (ui/launch/LaunchIntro.kt). */
    private var introRequested = false
    private var animationPreload: kotlinx.coroutines.Job? = null

    // keeps the app's animation speed following android's own animation scale while we're open
    private var systemScaleObserver: android.database.ContentObserver? = null
    private var introPlays = false
    private var rootGlassState: GlassState? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) {
                try {
                    connectTo(service)
                    Timber.tag("MainActivity").d("PlayerConnection created successfully")
                } catch (e: Exception) {
                    Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")

                    lifecycleScope.launch {
                        delay(500)
                        try {
                            connectTo(service)
                        } catch (e2: Exception) {
                            Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                        }
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            com.mochyy.mochymusic.link.LinkPlayer.release(playerConnection)
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    // rebinding to the same service after a short trip away keeps the queue, listeners and screens intact
    private fun connectTo(binder: MusicBinder) {
        val previous = playerConnection
        if (previous != null && previous.service === binder.service) {
            com.mochyy.mochymusic.link.LinkPlayer.connection = previous
            return
        }
        playerConnection = PlayerConnection(this, binder, database, lifecycleScope).also {
            // the retry above can land after onStop, so it starts resting if the app is already hidden
            it.isUiVisible.value = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
            // another phone steering this one plays through it
            com.mochyy.mochymusic.link.LinkPlayer.connection = it
        }
        com.mochyy.mochymusic.link.LinkPlayer.release(previous)
        previous?.dispose()
    }

    override fun onStart() {
        super.onStart()
        playerConnection?.isUiVisible?.value = true
        // paired phones are checked on only when at least one device is paired, keeping PhoneLinkHost lazy otherwise
        if (!isTelevision() && com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(this)) {
            phoneLink.get().appShown()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
            }
        }

        bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            BIND_AUTO_CREATE
        )
    }

    override fun onStop() {
        selection.reset()
        playerConnection?.isUiVisible?.value = false
        if (!isTelevision() && com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(this)) {
            phoneLink.get().appHidden()
        }
        if (isChangingConfigurations) {
            com.mochyy.mochymusic.ui.component.GlassState.discardAll()
            com.mochyy.mochymusic.ui.player.video.YouTubeVideoSessions.releaseIdle()
        } else {
            // the normal memory trim already discards the glass and idle videos
            (application as? App)?.let { com.mochyy.mochymusic.utils.AppMemory.onWindowHidden(it, it.applicationScope) }
        }
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        systemScaleObserver?.let { contentResolver.unregisterContentObserver(it) }
        systemScaleObserver = null
        if (dataStore.get(StopMusicOnTaskClearKey, false) &&
            playerConnection?.isPlaying?.value == true &&
            isFinishing
        ) {
            stopService(Intent(this, MusicService::class.java))
            // onStop already unbound serviceConnection, so guard against a double unbind aborting cleanup below
            runCatching { unbindService(serviceConnection) }
        }
        rootGlassState?.discard()
        rootGlassState = null
        // the service outlives us, so take our listener off its player or a recreate leaves the old one firing
        com.mochyy.mochymusic.link.LinkPlayer.release(playerConnection)
        playerConnection?.dispose()
        playerConnection = null
        // closed for good while the music plays on: the covers decoded for this screen have nothing left to show on
        if (isFinishing) {
            if (!isChangingConfigurations && !MusicService.isRunning) {
                runCatching {
                    dagger.hilt.android.EntryPointAccessors
                        .fromApplication(applicationContext, com.mochyy.mochymusic.di.SocialsEntryPoint::class.java)
                        .together()
                        .onAppClosing()
                }
            }
            coil3.SingletonImageLoader.get(this).memoryCache?.clear()
        }
    }

    // only a phone with something paired can be steering anything, so nothing of the link wakes up for everyone else
    private fun steeringRemote(): com.mochyy.mochymusic.link.remote.RemoteControl? {
        if (isTelevision() || !com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(this)) return null
        return dagger.hilt.android.EntryPointAccessors.fromApplication(
            applicationContext,
            com.mochyy.mochymusic.link.remote.RemoteControlEntryPoint::class.java,
        ).remoteControl()
    }

    // steering a device and playing nothing here, the volume keys turn that device up and down like its own remote
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val code = event.keyCode
        if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP || code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
            val remote = steeringRemote()
            if (remote != null && remote.takesVolumeKeys()) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN) remote.stepVolume(up = code == android.view.KeyEvent.KEYCODE_VOLUME_UP)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // home can show the same playlist in two rows, so the card under the finger claims the page's grow animation before the tap lands
    private val selection by lazy {
        com.mochyy.mochymusic.ui.component.SongSelection(window.decorView, ::dispatchToContent)
    }

    private fun dispatchToContent(event: MotionEvent) = super.dispatchTouchEvent(event)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            com.mochyy.mochymusic.ui.component.claimContainerTransformAt(androidx.compose.ui.geometry.Offset(ev.x, ev.y))
            com.mochyy.mochymusic.ui.component.OpenSwipeRow.touchedAt(androidx.compose.ui.geometry.Offset(ev.x, ev.y))
        }
        // a hold on a pile or a drag on one of its balls is the overlay's, everything else goes on as always
        if (com.mochyy.mochymusic.ui.overlay.StackHands.dispatch(ev, selection::dispatch)) return true
        return selection.dispatch(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == com.mochyy.mochymusic.ui.screens.update.ActionOpenUpdate) {
            openUpdateRequests++
            return
        }
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().handOffToLaunchIntro { introPlays }
        super.onCreate(savedInstanceState)
        // a tv that opens the phone app from an old shortcut gets the big-screen one instead
        if (savedInstanceState == null && intent?.action == Intent.ACTION_MAIN && isTelevision()) {
            startActivity(Intent(this, com.mochyy.mochymusic.ui.tv.TvActivity::class.java))
            finish()
            return
        }
        introRequested = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN
        if (introRequested) LaunchGate.begin() else LaunchGate.skip()
        if (introRequested) {
            animationPreload = lifecycleScope.launch {
                com.mochyy.mochymusic.ui.launch.preloadAnimations(applicationContext)
            }
        }
        // kept in step with the icon in use, in case it was switched some way other than customisation
        com.mochyy.mochymusic.utils.AppIcons.syncSplash(this)
        // the first start after an import says so once the intro is out of the way
        com.mochyy.mochymusic.importer.transfer.TransferRestore.takeRestoredNote(this)?.let { note ->
            lifecycleScope.launch {
                LaunchGate.awaitIntro()
                com.mochyy.mochymusic.ui.component.TopToaster.show(note, iconRes = R.drawable.backup, durationMs = 5000L)
            }
        }
        if (savedInstanceState == null && intent?.action == com.mochyy.mochymusic.ui.screens.update.ActionOpenUpdate) {
            openUpdateRequests++
        }

        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // upright unless landscape is unlocked in Experimental; set before the first frame, so it never opens sideways and then turns
        if (!isTelevision()) {
            com.mochyy.mochymusic.ui.utils.WindowTurning.setUnlocked(this, dataStore[com.mochyy.mochymusic.constants.LandscapeUnlockedKey] == true)
        }
        systemScaleObserver = com.mochyy.mochymusic.ui.utils.AppMotion.followSystemScale(this)
        moveOffOldLyricsShaderSwitch()
        followLookSettings()

        com.mochyy.mochymusic.ui.utils.ScreenProtection.follow(this)

        // our own animation scale goes into the window's recomposer, so the customize speed and the off switch reach every animation
        val motionRecomposer = window.decorView.createLifecycleAwareWindowRecomposer(
            com.mochyy.mochymusic.ui.utils.AppMotion.durationScale,
            lifecycle,
        )
        setContent(parent = motionRecomposer) {
            mochyApp(
                playerConnection = playerConnection,
                database = database,
                downloadUtil = downloadUtil,
                syncUtils = syncUtils,
            )
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
    @Composable
    private fun mochyApp(
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
    ) {
        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
        val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
        val context = LocalContext.current

        LaunchedEffect(Unit) {
            if (getAutoUpdateCheckSetting(context)) {

                delay(2000L)
                // same cached lookup the version sheet and home prompt use, this app's own releases, launch time only and nothing about updates runs in the background
                val channel = com.mochyy.mochymusic.core.updater.updateChannel(context)
                val release = com.mochyy.mochymusic.core.updater.getLatestRelease(channel).getOrNull()
                val isAvailable = release != null &&
                    com.mochyy.mochymusic.core.updater.isNewerThanInstalled(release.version)
                saveUpdateAvailableState(context, isAvailable)

                if (release != null && isAvailable && getUpdateNotificationsSetting(context)) {
                    // At most three reminders per release (now, +2 weeks, +3 months).
                    com.mochyy.mochymusic.ui.screens.update.maybeNotifyUpdate(context, release)
                }
            }
        }

        // keep screen on from the player's menu or a chevron button, the window flag only holds whlie the app is in front which is the point
        val keepScreenOn by rememberPreference(com.mochyy.mochymusic.constants.KeepScreenOn, defaultValue = false)
        val rootView = androidx.compose.ui.platform.LocalView.current
        val mochyHaptics = com.mochyy.mochymusic.ui.component.rememberMochyHaptics()
        LaunchedEffect(Unit) {
            dataStore.data.collect { prefs ->
                com.mochyy.mochymusic.ui.component.MochyHapticsConfig.enabled =
                    prefs[com.mochyy.mochymusic.constants.HapticsEnabledKey] ?: true
                com.mochyy.mochymusic.ui.component.MochyHapticsConfig.strength =
                    prefs[com.mochyy.mochymusic.constants.HapticStrengthKey]
                        .toEnum(defaultValue = com.mochyy.mochymusic.constants.HapticStrength.GENTLE)
            }
        }
        DisposableEffect(keepScreenOn) {
            rootView.keepScreenOn = keepScreenOn
            onDispose { rootView.keepScreenOn = false }
        }

        LaunchedEffect(enableHighRefreshRate) {
            val window = this@MainActivity.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val layoutParams = window.attributes
                if (enableHighRefreshRate) {
                    layoutParams.preferredDisplayModeId = highRefreshModeId()
                } else {
                    val modes = window.windowManager.defaultDisplay.supportedModes
                    val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                        ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                    if (mode60 != null) {
                        layoutParams.preferredDisplayModeId = mode60.modeId
                    }
                }
                window.attributes = layoutParams
            } else {
                val params = window.attributes
                if (enableHighRefreshRate) {
                    params.preferredRefreshRate = 0f
                    params.preferredDisplayModeId = highRefreshModeId()
                } else {
                    params.preferredRefreshRate = 60f
                    params.preferredDisplayModeId = 0
                }
                window.attributes = params
            }
        }

        val useDarkTheme = ForceDarkTheme

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        // pure black only makes sense on the dark scheme, in light mode it paints black under light colours and the app looks dark on a phone set to light
        val pureBlack = pureBlackEnabled && useDarkTheme

        val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, defaultValue = DefaultThemeColor.toArgb())
        val selectedThemeColor = Color(selectedThemeColorInt)

        val themeColorState = rememberSaveable(stateSaver = ColorSaver) {
            mutableStateOf(selectedThemeColor)
        }

        LaunchedEffect(selectedThemeColor) {
            if (!enableDynamicTheme) {
                themeColorState.value = selectedThemeColor
            }
        }

        // the launch intro waits for this so the whole app doesn't recompose for a new colour scheme halfway through it
        var themeSettled by remember { mutableStateOf(false) }

        LaunchedEffect(playerConnection, enableDynamicTheme, selectedThemeColor) {
            val playerConnection = playerConnection
            if (!enableDynamicTheme || playerConnection == null) {
                themeColorState.value = selectedThemeColor
                if (!enableDynamicTheme) themeSettled = true
                return@LaunchedEffect
            }

            // share artwork color extraction through one coalesced repository so song switches decode once
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                playerConnection.service.currentMediaMetadata.collectLatest { song ->
                    val url = song?.thumbnailUrl
                    themeColorState.value = if (url != null) {
                        com.mochyy.mochymusic.ui.theme.ArtworkPaletteRepository
                            .load(this@MainActivity, url)
                            ?.themeColor ?: selectedThemeColor
                    } else {
                        selectedThemeColor
                    }
                    themeSettled = true
                }
            }
        }

        MochyTheme(
            darkTheme = useDarkTheme,
            pureBlack = pureBlack,
        ) {
            // a look theme's paper goes behind everything, and its screen shader over everything
            val lookPaper = com.mochyy.mochymusic.modules.skin.ActiveSkin.theme?.color { background }
            val density = LocalDensity.current
            val windowSize = LocalWindowInfo.current.containerSize
            val config = LocalConfiguration.current
            val rootMaxWidth = if (windowSize.width > 0) with(density) { windowSize.width.toDp() } else config.screenWidthDp.dp
            val rootMaxHeight = if (windowSize.height > 0) with(density) { windowSize.height.toDp() } else config.screenHeightDp.dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .lookScreen()
                    .background(lookPaper ?: if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
            ) {
                val glassState = remember { GlassState().also { rootGlassState = it } }
                val hideAppChrome = remember { mutableStateOf(false) }
                val detailAccentState = remember { com.mochyy.mochymusic.ui.theme.DetailAccentState() }
                val focusManager = LocalFocusManager.current
                val cutoutInsets = WindowInsets.displayCutout

                @OptIn(ExperimentalLayoutApi::class)
                val windowsInsets = WindowInsets.systemBarsIgnoringVisibility
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }

                val navController = rememberNavController()
                SideEffect { this@MainActivity.navController = navController }

                val navigationItems = remember {
                        Screens.MainScreens
                }
                val (slimNav) = rememberPreference(SlimNavBarKey, defaultValue = false)
                // flipped in Experimental while the app is open: it starts (or stops) turning right away
                val (landscapeUnlocked) = rememberPreference(com.mochyy.mochymusic.constants.LandscapeUnlockedKey, defaultValue = false)
                LaunchedEffect(landscapeUnlocked) {
                    if (!isTelevision()) com.mochyy.mochymusic.ui.utils.WindowTurning.setUnlocked(this@MainActivity, landscapeUnlocked)
                }

                val defaultOpenTab = remember {
                    dataStore[DefaultOpenTabKey].toEnum<NavigationTab>(defaultValue = NavigationTab.HOME)
                }
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.SEARCH
                        ACTION_LIBRARY -> NavigationTab.SEARCH
                        else -> null
                    }
                }

                // a look theme holds the splash's black until it has loaded and plays its own startup if it has one, so mochy's intro steps aside
                val lookStartup = remember { introRequested && com.mochyy.mochymusic.ui.launch.LookStartup.armed(this@MainActivity) }

                // the intro flies the splash mark into Home's logo, so it plays only when Home is first
                val launchIntro = remember {
                    val plays = introRequested && !lookStartup && (tabOpenedFromShortcut ?: defaultOpenTab) == NavigationTab.HOME
                    introPlays = plays
                    if (introRequested && !plays) LaunchGate.skip()
                    // an anime icon's splash shows the icon itself, so the intro bounces out of it; every other launch starts from the bare mark
                    val icon = com.mochyy.mochymusic.utils.AppIcons.launchedFrom(intent)?.takeIf(com.mochyy.mochymusic.utils.AppIcons::splashShows)
                    LaunchIntroState(plays, icon)
                }

                val topLevelScreens = remember {
                    listOf(
                        Screens.Home.route,
                        "settings",
                    )
                }

                // the state itself, never read here: the sideways search pane writes it on every keystroke, and a read at this level recomposed the whole app per key
                val queryState = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }
                val onQueryChange: (TextFieldValue) -> Unit = remember(queryState) { { queryState.value = it } }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate(searchRoute(searchQuery))

                            if (dataStore[PauseSearchHistoryKey] != true) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }

                val tabOwnership = remember(navigationItems) {
                    com.mochyy.mochymusic.ui.component.TabOwnership(navigationItems)
                }
                // a phone on its side or a tablet: the mini player and the tabs share one pill along the bottom; check actual maxWidth too so a mid-rotation frame never feeds portrait width into the wide bar
                val wideWindow = isWideLayout() && rootMaxWidth >= 600.dp
                // a look can keep its own bar on a wide window, or swap it for a column of places where there's room for one
                val lookWideBar = com.mochyy.mochymusic.modules.skin.ActiveSkin.wideBar?.takeIf { wideWindow && !com.mochyy.mochymusic.ui.utils.isTvLayout() }
                // too narrow to give the column room of its own, a look with a bar at the top still has it come out over the page
                val sidebar = lookWideBar?.bar?.sidebar?.takeIf { rootMaxHeight >= 600.dp && (rootMaxWidth >= it.from || it.folded != null) }
                val sidebarFold = com.mochyy.mochymusic.ui.component.rememberSidebarFold(sidebar, over = sidebar != null && rootMaxWidth < sidebar.from)
                val besideWidth = sidebar?.width ?: 0.dp
                val lookPlace = when {
                    lookWideBar == null -> com.mochyy.mochymusic.modules.skin.LookPlace.Phone
                    sidebar == null -> com.mochyy.mochymusic.modules.skin.LookPlace.Wide
                    else -> com.mochyy.mochymusic.modules.skin.LookPlace.Beside
                }
                val wideBar = if (wideWindow && lookWideBar == null) {
                    com.mochyy.mochymusic.ui.component.rememberWideBar(rootMaxWidth, rootMaxHeight, navigationItems.size)
                } else null
                // a look can bring its own pill, slimmer or wider than mochy's, and everything that leaves room for the mini player follows it
                val lookMini = com.mochyy.mochymusic.modules.skin.ActiveSkin.mini
                val moduleMiniPill = remember(lookMini, lookPlace, lookWideBar) {
                    // on a wide window it's as wide as the bar unless it says otherwise, never the whole screen
                    lookMini?.pill(lookPlace) ?: lookWideBar?.bar?.let { com.mochyy.mochymusic.modules.skin.SkinMiniPill(MiniPlayerHeight, it.side, it.widest) }
                }
                val chromeRoom = com.mochyy.mochymusic.ui.component.rememberChromeRoom()
                val besideNow = sidebarFold?.beside ?: 0.dp
                val phoneMiniPill = remember(moduleMiniPill, lookPlace, chromeRoom, besideNow, sidebarFold) {
                    moduleMiniPill?.let {
                        if (lookPlace != com.mochyy.mochymusic.modules.skin.LookPlace.Phone) {
                            return@let com.mochyy.mochymusic.ui.component.lookMiniFrame(it, lookPlace, chromeRoom, besideNow, if (sidebarFold?.over == false) besideWidth else besideNow)
                        }
                        com.mochyy.mochymusic.ui.component.MiniPillFrame(start = it.side, end = it.side, merged = false, withPrevious = false, height = it.height)
                    } ?: com.mochyy.mochymusic.ui.component.PhoneMiniPill
                }
                val miniPill = wideBar?.miniFrame ?: phoneMiniPill
                val phoneMiniHeight = moduleMiniPill?.height ?: MiniPlayerHeight

                // the row the tabs take along the bottom: the wide bar's shrinks with a short screen
                val moduleBar = when {
                    wideBar != null || sidebar != null -> null
                    else -> lookWideBar ?: com.mochyy.mochymusic.modules.skin.ActiveSkin.bar
                }
                // a look's bar can ask for more room than mochy's own, or next to none once it's gone; beside a column of places the mini player has the foot of the screen to itself
                val moduleRoom = if (sidebar != null) 10.dp else moduleBar?.bar?.room
                val navRowHeight = wideBar?.rowHeight ?: moduleRoom ?: NavigationBarHeight
                val navPadding = if (slimNav && wideBar == null && moduleRoom == null) SlimNavBarHeight else navRowHeight

                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = if (wideBar != null) {
                        // level with the tabs, in the same pill
                        bottomInset + navPadding - wideBar.pillGap
                    } else {
                        bottomInset + navPadding + phoneMiniHeight
                    },
                    expandedBound = rootMaxHeight,
                )

                PlayerSystemBarsSync(playerBottomSheetState)

                // stop blurring the capsule once the bar is invisible
                val chromeHidden = remember(playerBottomSheetState) {
                    derivedStateOf { playerBottomSheetState.progress >= 0.6f }
                }
                // get a fresh backdrop just before the capsule starts coming back at sixty percent
                val chromeCapturePaused = remember(playerBottomSheetState) {
                    derivedStateOf { playerBottomSheetState.progress >= 0.65f }
                }
                val sharedBarRow = wideBar != null
                val playerAwareWindowInsets = remember(
                    bottomInset,
                    navRowHeight,
                    playerBottomSheetState.isDismissed,
                    sharedBarRow,
                    phoneMiniHeight,
                ) {
                    var bottom = bottomInset + navRowHeight
                    // in the wide bar the mini player shares the tabs' row, so it takes no room of its own
                    if (!playerBottomSheetState.isDismissed && !sharedBarRow) bottom += phoneMiniHeight
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                }
                val topAppBarScrollBehavior = appBarScrollBehavior(
                    canScroll = {
                        navController.currentDestination?.route?.startsWith("search/") != true &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    },
                )

                val currentPlayerBottomSheetState by androidx.compose.runtime.rememberUpdatedState(playerBottomSheetState)
                // keep the mini player in sync with whichever song is loaded (this phone's or a steered device's), including when a persisted queue finishes restoring while a dismiss is still animating
                LaunchedEffect(playerConnection) {
                    val connection = playerConnection ?: return@LaunchedEffect
                    kotlinx.coroutines.flow.combine(
                        connection.mediaMetadata,
                        connection.steeredSongId,
                    ) { meta, steered -> meta != null || steered != null }
                        .distinctUntilChanged()
                        .collect { hasSong ->
                            val sheet = currentPlayerBottomSheetState
                            if (hasSong) {
                                if (sheet.isDismissed || sheet.isDismissedOrDismissing) {
                                    sheet.collapseSoft()
                                }
                            } else if (!sheet.isDismissed && !sheet.isDismissedOrDismissing) {
                                sheet.dismiss()
                            }
                        }
                }

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    if (pendingIntent != null) {
                        handleDeepLinkIntent(pendingIntent!!, navController)
                        pendingIntent = null
                    } else {
                        handleDeepLinkIntent(intent, navController)
                    }
                }

                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        handleDeepLinkIntent(intent, navController)
                    }

                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }

                val pauseListenHistory by rememberPreference(PauseListenHistoryKey, defaultValue = false)
                // only whether there's any history at all: the count itself grows with every song played, and collecting it here recomposed the whole app on each song change
                val hasEvents by remember(database) { database.eventCount().map { it > 0 }.distinctUntilChanged() }.collectAsState(initial = true)
                val showHistoryButton = remember(pauseListenHistory, hasEvents) {
                    !(pauseListenHistory && !hasEvents)
                }

                val baseBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer

                val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
                val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
                val blurQuality by rememberEnumPreference(
                    com.mochyy.mochymusic.constants.BlurQualityKey,
                    com.mochyy.mochymusic.ui.component.DefaultBlurQuality,
                )
                val swipeToSong by rememberPreference(SwipeToSongKey, false)

                val setupCompleted by rememberPreference(com.mochyy.mochymusic.constants.SetupCompletedKey, false)
                val modulePackPrompted by rememberPreference(com.mochyy.mochymusic.constants.ModulePackPromptedKey, false)
                var forceShowSetup by remember { mutableStateOf(false) }
                // seeded once per process since a restored backup can say setup is done on an install that never showed the wizard, kept as state so finishing the wizard dismisses it right away
                var onboardedHere by remember { mutableStateOf(hasOnboardedOnThisInstall(context)) }
                // with more than one profile, who's listening is asked before the intro plays
                var choosingProfile by remember { mutableStateOf(com.mochyy.mochymusic.ui.screens.profiles.ProfileGate.needed(context)) }
                val profileSheet = remember { com.mochyy.mochymusic.ui.screens.profiles.ProfileSheetController() }
                val profileQuickPopup = remember { com.mochyy.mochymusic.ui.screens.profiles.ProfileQuickPopupController() }
                // a restore from setup restarts mochy with setup already marked done, so setup comes back once for the tutorial and the card
                var finishingSetup by remember { mutableStateOf(com.mochyy.mochymusic.viewmodels.OnboardingViewModel.isResumingAfterRestore(context)) }
                var showModulePackPrompt by remember { mutableStateOf(false) }
                // a pack offered for a few days is asked about before the app shows, but never on top of setup
                val specialOffer = remember { com.mochyy.mochymusic.ui.launch.SpecialOfferState(asks = introRequested) }
                val packOpening = remember { com.mochyy.mochymusic.ui.launch.PackOpeningState() }
                LaunchedEffect(Unit) {
                    if (introRequested) specialOffer.decide(if (setupCompleted && onboardedHere && !finishingSetup) specialPacks.get().due() else null)
                    com.mochyy.mochymusic.ui.launch.LaunchGate.awaitIntro()
                    delay(6_000L)
                    specialPacks.get().refresh()
                }

                // Existing users updating to BYOS without any modulepack installed are sent once to the modulepack picker
                LaunchedEffect(setupCompleted, onboardedHere, modulePackPrompted) {
                    if (!setupCompleted || !onboardedHere || modulePackPrompted) {
                        showModulePackPrompt = false
                        return@LaunchedEffect
                    }
                    if (essentialPacks.get().hasAnyPack()) {
                        dataStore.updateData { prefs ->
                            prefs.toMutablePreferences().apply {
                                set(com.mochyy.mochymusic.constants.ModulePackPromptedKey, true)
                            }
                        }
                        showModulePackPrompt = false
                    } else {
                        com.mochyy.mochymusic.ui.launch.LaunchGate.awaitIntro()
                        delay(120)
                        showModulePackPrompt = true
                    }
                }


                val chromeScrollCollapse = remember { com.mochyy.mochymusic.ui.component.ChromeScrollCollapseState() }
                val barStripPx by rememberUpdatedState(with(density) { (bottomInset + navPadding).toPx() })
                val barStrip = remember { { barStripPx } }
                val activeModuleBar = moduleBar
                val collapseDensity = LocalDensity.current
                LaunchedEffect(activeModuleBar, collapseDensity) {
                    val cfg = activeModuleBar?.bar?.takeIf { it.folds }?.collapse?.takeIf { it.onScroll && it.condition?.holdsFor(activeModuleBar.values) != false }
                    chromeScrollCollapse.enabled = cfg != null
                    chromeScrollCollapse.mergesMini = cfg?.mergeMini == true
                    chromeScrollCollapse.thresholdPx = with(collapseDensity) { (cfg?.thresholdDp ?: 50.dp).toPx() }
                    if (cfg == null) chromeScrollCollapse.expand()
                }
                // watch route changes off composition so navigating never recomposes the root shell
                LaunchedEffect(navController, navigationItems, tabOwnership, topAppBarScrollBehavior, chromeScrollCollapse) {
                    navController.currentBackStackEntryFlow.collect { entry ->
                        tabOwnership.update(navController.currentBackStack.value)
                        val route = entry.destination.route
                        if (route?.startsWith("search/") == true) {
                            val searchQuery = entry.arguments?.getString("query").orEmpty()
                            onQueryChange(TextFieldValue(searchQuery, TextRange(searchQuery.length)))
                        } else if (navigationItems.fastAny { it.route == route }) {
                            onQueryChange(TextFieldValue())
                        }
                        topAppBarScrollBehavior.state.resetHeightOffset()
                        chromeScrollCollapse.expand()
                        chromeScrollCollapse.page.reset()
                    }
                }

                val stretch = androidx.compose.foundation.LocalOverscrollFactory.current
                CompositionLocalProvider(
                    androidx.compose.foundation.LocalOverscrollFactory provides
                        if (com.mochyy.mochymusic.ui.utils.AppMotion.edgeBounce) com.mochyy.mochymusic.ui.utils.EdgeBounceFactory else stretch,
                    androidx.compose.ui.platform.LocalHapticFeedback provides mochyHaptics,
                    com.mochyy.mochymusic.ui.component.LocalMochyHaptics provides mochyHaptics,
                    com.mochyy.mochymusic.ui.component.LocalSongSelection provides selection,
                    LocalDatabase provides database,
                    LocalContentColor provides (com.mochyy.mochymusic.modules.skin.ActiveSkin.theme?.color { ink }
                        ?: if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface)),
                    com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState provides playerBottomSheetState,
                    com.mochyy.mochymusic.ui.component.LocalChromeScrollCollapse provides chromeScrollCollapse,

                    LocalPlayerConnection provides playerConnection,
                    LocalGlassState provides glassState,
                    LocalHideAppChrome provides hideAppChrome,
                    com.mochyy.mochymusic.ui.theme.LocalDetailAccentState provides detailAccentState,
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides ShimmerTheme,
                    LocalSyncUtils provides syncUtils,
                    LocalCropAlbumArt provides cropAlbumArt,
                    LocalGridItemSize provides gridItemSize,
                    LocalSwipeToSong provides swipeToSong,
                    LocalLaunchIntro provides launchIntro,
                    com.mochyy.mochymusic.ui.component.LocalBlurQuality provides blurQuality,
                    com.mochyy.mochymusic.ui.screens.profiles.LocalProfileSheet provides profileSheet,
                    com.mochyy.mochymusic.ui.screens.profiles.LocalProfileQuickPopup provides profileQuickPopup,
                ) {
                    Box(Modifier.fillMaxSize()) {
                    ArtworkColorProvider(themeColorState) {
                    val menuStateLocal = com.mochyy.mochymusic.ui.component.LocalMenuState.current
                    val bottomSheetPageStateLocal = com.mochyy.mochymusic.ui.component.LocalBottomSheetPageState.current
                    val zoomOutOverlayStateLocal = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
                    val popupStates = remember(menuStateLocal, bottomSheetPageStateLocal, zoomOutOverlayStateLocal) {
                        listOf(menuStateLocal, bottomSheetPageStateLocal, zoomOutOverlayStateLocal)
                    }
                    com.mochyy.mochymusic.ui.component.PopupSheetHost(
                        states = popupStates,
                    ) {
                    com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationOpener(requests = openDevicesRequests)
                    // a phone paired before android 17 can't reach its devices until it's allowed on the wi-fi again
                    val linkPaired = remember { !isTelevision() && com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(this@MainActivity) }
                    com.mochyy.mochymusic.link.AskForLocalNetwork(wanted = linkPaired, onGranted = { phoneLink.get().advertiseAgain() })
                    com.mochyy.mochymusic.ui.screens.update.UpdateNotificationOpener(
                        requests = openUpdateRequests,
                        onOpenDevSpace = { personIndex ->
                            navController.navigate("developer_space?person=$personIndex")
                        },
                    )
                    com.mochyy.mochymusic.ui.screens.donate.DonatePromptScheduler(
                        enabled = setupCompleted && onboardedHere && !forceShowSetup && !finishingSetup && !showModulePackPrompt,
                    )
                        SetupWizardContainer(
                            isVisible = !setupCompleted || !onboardedHere || forceShowSetup || finishingSetup || showModulePackPrompt,
                            modulePackOnly = showModulePackPrompt && setupCompleted && onboardedHere && !forceShowSetup && !finishingSetup,
                            onModulePackDone = {
                                showModulePackPrompt = false
                                coroutineScope.launch(Dispatchers.IO) {
                                    dataStore.updateData { prefs ->
                                        prefs.toMutablePreferences().apply {
                                            set(com.mochyy.mochymusic.constants.ModulePackPromptedKey, true)
                                        }
                                    }
                                }
                            },
                            onSetupCompleted = { username, uri ->
                                markOnboardedOnThisInstall(context)
                                onboardedHere = true
                                finishingSetup = false
                                showModulePackPrompt = false
                                coroutineScope.launch(Dispatchers.IO) {
                                    val savedUriStr = uri?.let { com.mochyy.mochymusic.ui.screens.profile.ProfileStore.copyPhoto(context, it) }.orEmpty()

                                    dataStore.updateData { prefs ->
                                        prefs.toMutablePreferences().apply {
                                            set(com.mochyy.mochymusic.constants.SetupCompletedKey, true)
                                            set(com.mochyy.mochymusic.constants.ModulePackPromptedKey, true)
                                            // finishing after a restore hands back the restored name, which a blank one must not wipe
                                            if (username.isNotBlank()) {
                                                set(com.mochyy.mochymusic.constants.UsernameKey, username)
                                            }
                                            if (savedUriStr.isNotEmpty()) {
                                                set(com.mochyy.mochymusic.constants.ProfilePicUriKey, savedUriStr)
                                            }
                                        }
                                    }
                                }
                                forceShowSetup = false
                            }
                        ) {
                            Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                // read the current route only inside the top bar so route changes skip the root scaffold
                                com.mochyy.mochymusic.ui.utils.OwnScope {
                                    val entry by navController.currentBackStackEntryAsState()
                                    val route = entry?.destination?.route
                                    val shouldShowTopBar = route in topLevelScreens &&
                                        route != "settings" &&
                                        route != Screens.Search.route &&
                                        route != Screens.Home.route
                                    val currentTitleRes = when (route) {
                                        Screens.Home.route -> R.string.music
                                        Screens.Search.route -> R.string.search
                                        else -> null
                                    }
                                    AnimatedVisibility(
                                        visible = shouldShowTopBar && !com.mochyy.mochymusic.ui.theme.LookTheme.hideTopBar,
                                        enter = fadeIn(animationSpec = tween(durationMillis = 300)),
                                        exit = fadeOut(animationSpec = tween(durationMillis = 200))
                                    ) {
                                        Row {
                                            val profilePicStr by rememberPreference(com.mochyy.mochymusic.constants.ProfilePicUriKey, "")
                                            TopAppBar(
                                                navigationIcon = {},
                                                title = {
                                                    Text(
                                                        text = currentTitleRes?.let { stringResource(it) } ?: "",
                                                        style = MaterialTheme.typography.titleLarge.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 24.sp
                                                        ),
                                                    )
                                                },
                                                actions = {
                                                    if (showHistoryButton) {
                                                        IconButton(onClick = { navController.navigate("history") }) {
                                                            if (profilePicStr.isNotEmpty()) {
                                                                coil3.compose.AsyncImage(
                                                                    model = if (profilePicStr.contains("://")) profilePicStr else "file://$profilePicStr",
                                                                    contentDescription = stringResource(R.string.profile_label),
                                                                    modifier = Modifier
                                                                        .size(32.dp)
                                                                        .clip(CircleShape),
                                                                    contentScale = ContentScale.Crop
                                                                )
                                                            } else {
                                                                Icon(
                                                                    painter = painterResource(R.drawable.music_history),
                                                                    contentDescription = stringResource(R.string.history)
                                                                )
                                                            }
                                                        }
                                                    }
                                                },
                                                scrollBehavior = topAppBarScrollBehavior,
                                                colors = TopAppBarDefaults.topAppBarColors(
                                                    containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer,
                                                    scrolledContainerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer,
                                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                modifier = Modifier.windowInsetsPadding(
                                                    cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End)
                                                )
                                            )
                                        }
                                    }
                                }
                            },
                            bottomBar = {
                                // only flips on wrapped, update and app manager so normal navigation never recomposes BottomSheetPlayer
                                val hideBottomChrome by remember(navController) {
                                    navController.currentBackStackEntryFlow
                                        .map { isHiddenChromeRoute(it.destination.route) }
                                        .distinctUntilChanged()
                                }.collectAsState(initial = false)

                                val onNavItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                    { screen: Screens, isSelected: Boolean ->
                                        if (playerBottomSheetState.isExpanded) {
                                            playerBottomSheetState.collapseSoft()
                                        }
                                        navController.onTabTapped(screen, isSelected) {
                                            coroutineScope.launch {
                                                topAppBarScrollBehavior.state.resetHeightOffset()
                                            }
                                        }
                                    }
                                }

                                // two quick taps on search open its field ready to type, a hold used to open song recognition whose page is gone and it crashed the app
                                val onSearchDoubleTap: () -> Unit = remember(navController) {
                                    { navController.requestSearchFocus() }
                                }
                                val onOpenRoute: (String) -> Unit = remember(navController, playerBottomSheetState) {
                                    { route ->
                                        if (playerBottomSheetState.isExpanded) playerBottomSheetState.collapseSoft()
                                        navController.navigateToTab(route)
                                    }
                                }
                                val navBarTotalHeight = bottomInset + navRowHeight

                                if (!hideBottomChrome) {

                                    Box {

                                        if (!hideAppChrome.value) {
                                        // keep the detail-accent colour fade in its own scope and read it at draw time so transitions never recompose BottomSheetPlayer or the nav bar
                                        com.mochyy.mochymusic.ui.utils.OwnScope {
                                            val detailAccent = com.mochyy.mochymusic.ui.theme.LocalDetailAccentState.current
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .launchRise(order = 3)
                                                    .fillMaxWidth()
                                                    .height(bottomInset + navPadding + 40.dp)
                                                    .drawWithCache {
                                                        detailAccent.scrimHeightPx = size.height
                                                        val mask = androidx.compose.ui.graphics.Brush.verticalGradient(
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                Color.White.copy(alpha = 0.5f),
                                                                Color.White.copy(alpha = 0.9f),
                                                                Color.White
                                                            )
                                                        )
                                                        onDrawBehind {
                                                            val baseTint = com.mochyy.mochymusic.ui.theme.LookTheme.background ?: Color.Black
                                                            // the column beside the page is its own ground all the way down
                                                            val from = if (sidebarFold != null && !sidebarFold.over) (chromeRoom.start + besideWidth).toPx() * sidebarFold.out.value else 0f
                                                            drawRect(
                                                                brush = mask,
                                                                topLeft = androidx.compose.ui.geometry.Offset(from, 0f),
                                                                size = androidx.compose.ui.geometry.Size((size.width - from).coerceAtLeast(0f), size.height),
                                                                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                                                                    detailAccent.scrimColor(baseTint),
                                                                    androidx.compose.ui.graphics.BlendMode.Modulate,
                                                                ),
                                                            )
                                                        }
                                                    }
                                                    .graphicsLayer {
                                                        val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                        alpha = (1f - progress / 0.6f).coerceIn(0f, 1f)
                                                        translationY = navBarTotalHeight.toPx() * progress.coerceAtMost(0.6f)
                                                    }
                                            )
                                        }

                                        }

                                        if (!hideAppChrome.value) {
                                        // the player comes in front once the bar has faded out at 0.6, so a tap on its lyrics line never lands on the hidden tabs; read in placement so the flip doesn't recompose this screen
                                        val playerAboveChrome = remember(playerBottomSheetState) {
                                            derivedStateOf { playerBottomSheetState.progress >= 0.6f }
                                        }
                                        // the bar slides away as the player opens, and freezes translation past 0.6 once alpha reaches 0 so invisible chrome stops moving and firing layout callbacks
                                        val barVisual = Modifier
                                            .align(Alignment.BottomCenter)
                                            .launchRise(order = 3)
                                            .height(bottomInset + navPadding)
                                            .graphicsLayer {
                                                val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                val a = (1f - progress / 0.6f).coerceIn(0f, 1f)
                                                alpha = a
                                                translationY = navBarTotalHeight.toPx() * progress.coerceAtMost(0.6f)
                                            }
                                        // the fading tabs ignore taps once the player starts opening, checked as each touch comes in; kept off the wide bar's full-width wrapper boxes so they never swallow touches meant for siblings underneath
                                        val barTapGuard = Modifier.pointerInput(playerBottomSheetState) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    if (playerBottomSheetState.progress > 0.01f) event.changes.forEach { it.consume() }
                                                }
                                            }
                                        }
                                        val barMotion = barVisual.then(barTapGuard)
                                        val chromeObscured = remember(chromeHidden) { { chromeHidden.value } }
                                        val withPlayerNow: (() -> Float)? = if (wideBar != null) {
                                            // the wide pill shrinks onto the tabs while nothing is playing, only allocated on tablets/landscape
                                            val withPlayer = animateFloatAsState(
                                                targetValue = if (playerBottomSheetState.isDismissed) 0f else 1f,
                                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                                                label = "wideBarWithPlayer",
                                            )
                                            remember(withPlayer) { { withPlayer.value } }
                                        } else null

                                        if (wideBar != null && withPlayerNow != null) {
                                            com.mochyy.mochymusic.ui.component.WideBarBackground(
                                                bar = wideBar,
                                                withPlayer = withPlayerNow,
                                                pureBlack = pureBlack,
                                                modifier = barVisual.fillMaxWidth(),
                                                obscured = chromeObscured,
                                            )
                                        }

                                        // folding into a module bar, the bar's capsule takes this pill's exact place on the fold's first frame and reshapes from there, so this one steps aside instead of fading
                                        val foldsMini = wideBar == null && chromeScrollCollapse.mergesMini
                                        val capsuleShift = remember { com.mochyy.mochymusic.ui.component.CapsuleShift() }
                                        CompositionLocalProvider(com.mochyy.mochymusic.ui.component.LocalMiniPillFrame provides miniPill) {
                                        // the whole player comes in front, its chevron menu and sheets with it; on the sheet alone it covered them and the chevron's menu opened unseen behind it
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .layout { measurable, constraints ->
                                                    val placeable = measurable.measure(constraints)
                                                    layout(placeable.width, placeable.height) {
                                                        placeable.place(0, 0, zIndex = if (playerAboveChrome.value) 1f else 0f)
                                                    }
                                                },
                                        ) {
                                            BottomSheetPlayer(
                                                state = playerBottomSheetState,
                                                navController = navController,
                                                pureBlack = pureBlack,
                                                modifier = Modifier
                                                    .launchRise(order = 3)
                                                    .then(
                                                        if (sidebarFold != null) Modifier.graphicsLayer { with(sidebarFold) { slideMini(playerBottomSheetState.progress.coerceIn(0f, 1f)) } } else Modifier
                                                    )
                                                    // a look's bar that slides away can take the mini player along, back in its place as the player opens
                                                    .then(
                                                        if (wideBar == null && chromeScrollCollapse.carryMini != null) {
                                                            Modifier.graphicsLayer {
                                                                translationY = (chromeScrollCollapse.carryMini?.invoke() ?: 0f) * (1f - (playerBottomSheetState.progress / 0.2f).coerceIn(0f, 1f))
                                                            }
                                                        } else Modifier
                                                    )
                                                    .then(
                                                        if (foldsMini) {
                                                            Modifier.graphicsLayer {
                                                                val fold = chromeScrollCollapse.miniFold.value
                                                                if (fold <= 0.001f) return@graphicsLayer
                                                                // pressed into the capsule's shape and carried along with it, so the two are one thing while they swap, and back in its own shape as the player opens
                                                                val opening = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                                val hold = (1f - opening / 0.22f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                                                                chromeScrollCollapse.capsule?.invoke(capsuleShift)
                                                                translationX = capsuleShift.x * hold
                                                                translationY = capsuleShift.y * hold
                                                                scaleX = 1f + (capsuleShift.scaleX - 1f) * hold
                                                                scaleY = 1f + (capsuleShift.scaleY - 1f) * hold
                                                                if (size.width > 0f && size.height > 0f) {
                                                                    val middle = size.width / 2f + (miniPill.start - miniPill.end).toPx() / 2f
                                                                    val pillMiddle = size.height - (playerBottomSheetState.collapsedBound - miniPill.height / 2).toPx()
                                                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(middle / size.width, pillMiddle / size.height)
                                                                }
                                                                // hidden only once the capsule covers all of it
                                                                val covered = if (com.mochyy.mochymusic.ui.component.capsuleShown(fold) >= 1f) 1f else 0f
                                                                alpha = 1f - covered * (1f - com.mochyy.mochymusic.ui.component.sheetTakesOver(opening))
                                                            }
                                                        } else Modifier
                                                    ),
                                            )
                                        }
                                        }

                                        if (wideBar != null && withPlayerNow != null) {
                                            com.mochyy.mochymusic.ui.utils.OwnScope {
                                                val backStack by navController.currentBackStack.collectAsState()
                                                val selectedTabRoute by remember(navigationItems) {
                                                    derivedStateOf { com.mochyy.mochymusic.ui.component.owningTab(backStack, navigationItems) }
                                                }
                                                com.mochyy.mochymusic.ui.component.WideBarTabs(
                                                    bar = wideBar,
                                                    withPlayer = withPlayerNow,
                                                    navigationItems = navigationItems,
                                                    selectedTabRoute = selectedTabRoute,
                                                    onItemClick = onNavItemClick,
                                                    onSearchDoubleTap = onSearchDoubleTap,
                                                    modifier = barVisual.fillMaxWidth(),
                                                    rowModifier = barTapGuard,
                                                )
                                            }
                                            com.mochyy.mochymusic.ui.component.WideBarExtras(
                                                bar = wideBar,
                                                withPlayer = withPlayerNow,
                                                shown = !playerBottomSheetState.isDismissed,
                                                modifier = barVisual.fillMaxWidth(),
                                                rowModifier = barTapGuard,
                                            )
                                        } else if (sidebar == null) {
                                            // isolate nav route reads here so switching tabs only recomposes the bar, never the player sheet
                                            com.mochyy.mochymusic.ui.utils.OwnScope {
                                                val navEntry by navController.currentBackStackEntryAsState()
                                                val backStack by navController.currentBackStack.collectAsState()
                                                val currentRoute = navEntry?.destination?.route
                                                val selectedTabRoute by remember(navigationItems) {
                                                    derivedStateOf { com.mochyy.mochymusic.ui.component.owningTab(backStack, navigationItems) }
                                                }
                                                val currentModulePage = navEntry?.takeIf { it.destination.route == com.mochyy.mochymusic.ui.screens.settings.modules.ModulePageRoutePattern }
                                                    ?.arguments?.let { "${it.getString("id")}/${it.getString("page")}" }
                                                AppNavigationBar(
                                                    navigationItems = navigationItems,
                                                    currentRoute = currentRoute,
                                                    selectedTabRoute = selectedTabRoute,
                                                    onItemClick = onNavItemClick,
                                                    pureBlack = pureBlack,
                                                    slimNav = slimNav,
                                                    onSearchDoubleTap = onSearchDoubleTap,
                                                    currentPage = currentModulePage,
                                                    onOpenRoute = onOpenRoute,
                                                    onBack = { navController.navigateUp() },
                                                    obscured = chromeObscured,
                                                    moduleBar = moduleBar,
                                                    modifier = barMotion,
                                                )
                                            }
                                        } else if (sidebarFold != null && lookWideBar != null) {
                                            LookTopBar(
                                                active = lookWideBar,
                                                fold = sidebarFold,
                                                navController = navController,
                                                navigationItems = navigationItems,
                                                onItemClick = onNavItemClick,
                                                onOpenRoute = onOpenRoute,
                                                onSearchDoubleTap = onSearchDoubleTap,
                                                pureBlack = pureBlack,
                                                obscured = chromeObscured,
                                                playerOpen = { playerBottomSheetState.progress.coerceIn(0f, 1f) },
                                                modifier = Modifier.align(Alignment.TopCenter).then(barTapGuard),
                                            )
                                        }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .listensForBar(chromeScrollCollapse.page, barStrip)
                                .nestedScroll(chromeScrollCollapse.nestedScrollConnection)
                                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                        ) {
                            Row(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier
                                        .weight(1f)

                                        .graphicsLayer {
                                            val p = if (BackgroundZoomOnExpand) {
                                                playerBottomSheetState.progress.coerceIn(0f, 1f)
                                            } else 0f
                                            if (p > 0.001f) {
                                                val scale = 1f - 0.06f * p
                                                scaleX = scale
                                                scaleY = scale

                                                alpha = ((1f - p) / 0.25f).coerceIn(0f, 1f)
                                                // while the player slides over it the app behind doesn't change but the zoom redrew it in full every frame, kept in a layer it's drawn once and the zoom and fade move that, and at alpha 0 it isn't drawn at all
                                                if (p < 0.999f) {
                                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                                }
                                            }

                                        }
                                ) {

                                    // from the moment the player starts to open, not only once it's all the way up, anything still animating in the cached app layer made it render again on every frame of the open and close
                                    val appContentObscured = remember(playerBottomSheetState) {
                                        derivedStateOf { playerBottomSheetState.progress > 0.001f }
                                    }
                                    SharedTransitionLayout {
                                    CompositionLocalProvider(
                                        LocalSharedTransitionScope provides this,
                                        LocalAppContentObscured provides appContentObscured,
                                        // beside a column of places the pages lay themselves out for the room they really have
                                        LocalConfiguration provides com.mochyy.mochymusic.ui.utils.rememberNarrowed(if (sidebarFold?.makesRoom == true && !hideAppChrome.value) besideWidth else 0.dp),
                                        // a module page standing in for one of mochy's opens things the way the page it replaces would
                                        com.mochyy.mochymusic.ui.screens.settings.modules.LocalModuleNavController provides navController,
                                    ) {
                                    // one glass capture for both panes so the bar frosts what's under it (including any app-wide module background)
                                    LaunchedEffect(glassState, navController) {
                                        snapshotFlow {
                                            com.mochyy.mochymusic.ui.theme.LookTheme.noBlur || hideAppChrome.value
                                        }.distinctUntilChanged().collect { hidden ->
                                            if (hidden) glassState.discard()
                                        }
                                    }
                                    LaunchedEffect(glassState, navController) {
                                        navController.currentBackStackEntryFlow
                                            .map { isHiddenChromeRoute(it.destination.route) }
                                            .distinctUntilChanged()
                                            .collect { hidden -> if (hidden) glassState.discard() }
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.stableSystemBars.only(WindowInsetsSides.Horizontal))
                                            // the zoom moves the whole layer without recording it again for every finger position
                                            .glassRoot(
                                                glassState,
                                                isActive = {
                                                    !com.mochyy.mochymusic.ui.theme.LookTheme.noBlur &&
                                                        !hideAppChrome.value &&
                                                        !isHiddenChromeRoute(navController.currentDestination?.route) &&
                                                        // keep the same capture through the visible part of the swipe, including a reversed drag
                                                        (!glassState.hasBackdropContent ||
                                                            (!chromeCapturePaused.value && !this@SharedTransitionLayout.isTransitionActive))
                                                },
                                            )
                                            // pages slide while a column of places folds, and the glass over the strip they leave would have nothing to show
                                            .then(if (sidebarFold != null) Modifier.background(com.mochyy.mochymusic.ui.theme.LookTheme.background ?: Color.Black) else Modifier)
                                    ) {
                                    // skip route observation unless a look module actually supplied an app background
                                    if (com.mochyy.mochymusic.modules.skin.ActiveSkin.appBackground != null) {
                                        com.mochyy.mochymusic.ui.utils.OwnScope {
                                            val bgEntry by navController.currentBackStackEntryAsState()
                                            com.mochyy.mochymusic.ui.screens.settings.modules.ModuleAppBackground(
                                                currentRoute = bgEntry?.destination?.route,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    val showsSidebar = sidebarFold != null && !hideAppChrome.value
                                    val topBarRoom = if (showsSidebar) sidebarFold?.topRoom ?: 0.dp else 0.dp
                                    CompositionLocalProvider(
                                        // under a bar along the top the pages start a little lower, their own headers with them
                                        com.mochyy.mochymusic.ui.utils.LocalTopBarRoom provides topBarRoom,
                                        LocalPlayerAwareWindowInsets provides (if (topBarRoom > 0.dp) playerAwareWindowInsets.add(WindowInsets(top = topBarRoom)) else playerAwareWindowInsets),
                                    ) {
                                    Row(
                                        Modifier
                                            .fillMaxSize()
                                            .padding(start = if (showsSidebar && sidebarFold?.makesRoom == true) besideWidth else 0.dp)
                                            .then(if (showsSidebar && sidebarFold != null) Modifier.graphicsLayer { with(sidebarFold) { slidePage() } } else Modifier),
                                    ) {
                                    if (isWideLayout() && rootMaxWidth >= 600.dp) {
                                        com.mochyy.mochymusic.ui.utils.OwnScope {
                                            val backStack by navController.currentBackStack.collectAsState()
                                            val entry by navController.currentBackStackEntryAsState()
                                            val route = entry?.destination?.route
                                            if (com.mochyy.mochymusic.ui.screens.settings.showsSettingsPane(backStack, route)) {
                                                com.mochyy.mochymusic.ui.screens.settings.SettingsListPane(
                                                    navController = navController,
                                                    selectedRoute = com.mochyy.mochymusic.ui.screens.settings.settingsPaneSelection(backStack),
                                                )
                                            }
                                            // on its side the search field and its history stay at the left while the categories or results change beside it
                                            if (com.mochyy.mochymusic.ui.utils.isLandscapeLayout() &&
                                                com.mochyy.mochymusic.ui.screens.search.showsSearchPane(route)
                                            ) {
                                                com.mochyy.mochymusic.ui.screens.search.SearchSidePane(
                                                    navController = navController,
                                                    currentRoute = route,
                                                    query = queryState,
                                                    onQueryChange = onQueryChange,
                                                    pureBlack = pureBlack,
                                                )
                                            }
                                        }
                                    }
                                    val glitchActive = com.mochyy.mochymusic.ui.theme.LookTheme.flickerMotion ||
                                        com.mochyy.mochymusic.ui.theme.LookTheme.glitchMotion
                                    val navModifier = if (glitchActive) {
                                        val glitchEntry by navController.currentBackStackEntryAsState()
                                        Modifier.weight(1f).lookTransitionGlitch(glitchEntry?.destination?.route)
                                    } else {
                                        Modifier.weight(1f)
                                    }
                                    com.mochyy.mochymusic.ui.component.BridgedBack {
                                    NavHost(
                                        navController = navController,
                                        startDestination = when (tabOpenedFromShortcut ?: defaultOpenTab) {
                                            NavigationTab.HOME -> Screens.Home
                                            NavigationTab.SEARCH -> Screens.Search
                                            else -> Screens.Home
                                        }.route,

                                        // each page slides by the tab it belongs to not its own route, so an album open in the library moves like the library when you switch tabs
                                        enterTransition = {
                                            defaultMotionEnter {
                                                val stack = navController.currentBackStack.value
                                                val currentRouteIndex = tabOwnership.indexOf(targetState, stack)
                                                val previousRouteIndex = tabOwnership.indexOf(initialState, stack)

                                                if (currentRouteIndex == -1 || currentRouteIndex >= previousRouteIndex)
                                                    slideInHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { it / 8 } + fadeIn(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                                else
                                                    slideInHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { -it / 8 } + fadeIn(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                            }
                                        },

                                        exitTransition = {
                                            defaultMotionExit {
                                                val stack = navController.currentBackStack.value
                                                val currentRouteIndex = tabOwnership.indexOf(initialState, stack)
                                                val targetRouteIndex = tabOwnership.indexOf(targetState, stack)

                                                if (targetRouteIndex == -1 || targetRouteIndex >= currentRouteIndex)
                                                    slideOutHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { -it / 8 } + fadeOut(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                                else
                                                    slideOutHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { it / 8 } + fadeOut(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                            }
                                        },

                                        popEnterTransition = {
                                            defaultMotionEnter {
                                                val stack = navController.currentBackStack.value
                                                val currentRouteIndex = tabOwnership.indexOf(targetState, stack)
                                                val previousRouteIndex = tabOwnership.indexOf(initialState, stack)

                                                if (previousRouteIndex != -1 && previousRouteIndex < currentRouteIndex)
                                                    slideInHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { it / 8 } + fadeIn(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                                else
                                                    slideInHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { -it / 8 } + fadeIn(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                            }
                                        },

                                        popExitTransition = {
                                            defaultMotionExit {
                                                val stack = navController.currentBackStack.value
                                                val currentRouteIndex = tabOwnership.indexOf(initialState, stack)
                                                val targetRouteIndex = tabOwnership.indexOf(targetState, stack)

                                                if (currentRouteIndex != -1 && currentRouteIndex < targetRouteIndex)
                                                    slideOutHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { -it / 8 } + fadeOut(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                                else
                                                    slideOutHorizontally(com.mochyy.mochymusic.ui.utils.MochyMotion.NavSlide) { it / 8 } + fadeOut(com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade)
                                            }
                                        },
                                        modifier = navModifier
                                    ) {
                                        navigationBuilder(
                                            navController = navController,
                                            scrollBehavior = topAppBarScrollBehavior,
                                            activity = this@MainActivity,
                                            snackbarHostState = snackbarHostState
                                        )
                                    }
                                    }
                                    }
                                    }
                                    // drawn over the pages, which slide out from under its edge as it folds
                                    if (sidebarFold != null && showsSidebar && !sidebarFold.over && lookWideBar != null) {
                                        com.mochyy.mochymusic.ui.component.LookSidebar(
                                            active = lookWideBar,
                                            fold = sidebarFold,
                                            navController = navController,
                                            navigationItems = navigationItems,
                                            onItemClick = { screen, again -> navController.onTabTapped(screen, again) { coroutineScope.launch { topAppBarScrollBehavior.state.resetHeightOffset() } } },
                                            onOpenRoute = navController::navigateToTab,
                                        )
                                    }
                                    }
                                    }
                                    }
                                }
                            }
                        }
                    }
                    }

                    // kept in its own scope so crossing progress 0.2 mid-spring never recomposes the root scaffold
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                        val playerOpen by remember { derivedStateOf { playerBottomSheetState.progress > 0.2f } }
                        val steerPillLift = androidx.compose.animation.core.animateDpAsState(
                            targetValue = 8.dp + when {
                                wideBar != null -> bottomInset + navRowHeight
                                playerBottomSheetState.isDismissed -> bottomInset + navPadding
                                else -> bottomInset + navPadding + phoneMiniHeight
                            },
                            label = "steerPillLift",
                        )
                        if (!playerOpen) {
                            Box(Modifier.fillMaxSize()) {
                                com.mochyy.mochymusic.ui.screens.devices.ControllingPill(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = miniPill.start.coerceAtLeast(0.dp))
                                        .offset { androidx.compose.ui.unit.IntOffset(0, -steerPillLift.value.roundToPx()) },
                                    navController = navController,
                                )
                            }
                        }
                    }

                    // rain, snow and the like, in front of the app and out of the way of anything that opens
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                        val inSetup = !setupCompleted || !onboardedHere || forceShowSetup || finishingSetup || showModulePackPrompt
                        com.mochyy.mochymusic.ui.overlay.OverlayHost(
                            sheet = playerBottomSheetState,
                            miniPill = miniPill,
                            width = rootMaxWidth,
                            height = rootMaxHeight,
                            chrome = chromeScrollCollapse.takeIf { wideBar == null },
                            topBarBottom = AppBarHeight + with(density) { windowsInsets.getTop(density).toDp() },
                            quiet = {
                                inSetup || choosingProfile || specialOffer.holds || popupStates.any { it.isVisible } ||
                                    (!launchIntro.done && !packOpening.showing)
                            },
                            launching = { !launchIntro.done },
                        )
                    }

                    // action feedback ("Added to Queue", "Undo"...) drops in over the sheets too
                    com.mochyy.mochymusic.ui.component.TopToastHost()

                    com.mochyy.mochymusic.ui.player.info.CacheFloatieHost()

                    // a module's site check (monochrome's) comes up here only when it wants a tap
                    com.mochyy.mochymusic.ui.component.WebCheckCardHost()

                    // "share song" from any menu opens here, over the app and the player
                    com.mochyy.mochymusic.ui.player.share.song.SongShareHost()

                    HomeUpdatePrompt(navController = navController)

                    // monochrome's ask for support, once on a day it played fifteen songs, never over the open player
                    com.mochyy.mochymusic.ui.screens.settings.modules.MonochromeSupportPrompt(playerOpen = { playerBottomSheetState.progress > 0.2f })

                    // holding the id card on the Mochy page opens this, the card flies into it
                    com.mochyy.mochymusic.ui.screens.profiles.ProfileSheetHost(profileSheet)

                    // tapping the top-bar profile icon expands this anchored popup out of the avatar
                    com.mochyy.mochymusic.ui.screens.profiles.ProfileQuickPopupHost(profileQuickPopup)

                    sharedSong?.let { song ->
                        playerConnection?.let {
                            Dialog(
                                onDismissRequest = { sharedSong = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                Surface(
                                    modifier = Modifier.padding(24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AlertDialogDefaults.containerColor,
                                    tonalElevation = AlertDialogDefaults.TonalElevation,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = { sharedSong = null },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    com.mochyy.mochymusic.ui.utils.OwnScope {
                        LaunchIntroOverlay(
                            state = launchIntro,
                            animationPreload = animationPreload,
                            essentialsReady = playerConnection != null && themeSettled && !choosingProfile && !specialOffer.holds,
                            hold = choosingProfile || specialOffer.holds,
                            scene = packOpening,
                            sceneDue = { specialOffer.fresh || com.mochyy.mochymusic.ui.launch.PackOpening.due(context) },
                        )
                    }

                    com.mochyy.mochymusic.ui.launch.KeepLookStartupArmed()
                    com.mochyy.mochymusic.ui.launch.LookStartupOverlay(plays = lookStartup, hold = choosingProfile || specialOffer.holds)
                    com.mochyy.mochymusic.ui.launch.KeepPackOpening()

                    // whoever is listening is picked first, then the offer comes up over the mark and it flies once it's answered
                    if (!choosingProfile) com.mochyy.mochymusic.ui.launch.SpecialOffer(specialOffer) { specialPacks.get() }

                    // over the intro's mark, which holds still until someone's picked and then flies as usual
                    if (choosingProfile) {
                        com.mochyy.mochymusic.ui.screens.profiles.WhosListening(onDone = { choosingProfile = false })
                    }

                    }
                    com.mochyy.mochymusic.ui.component.SongSelectionOverlay(selection)
                    }
                }
            }
        }
    }

    // fastest mode at the current screen size; android 15+ needs it too, left alone it kept lyrics and the turntable at 60hz on 120hz phones
    @Suppress("DEPRECATION")
    private fun highRefreshModeId(): Int {
        return try {
            val display = window.windowManager.defaultDisplay
            val current = display.mode
            display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?.modeId ?: 0
        } catch (e: Exception) {
            0
        }
    }

    // reads the sheet state here, so its flips don't recompose the whole app root
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun PlayerSystemBarsSync(state: BottomSheetState) {
        // the status bar goes too when customize's top bar is off, on every player style
        val (statusBarShown) = rememberPreference(com.mochyy.mochymusic.constants.PlayerStatusBarKey, defaultValue = com.mochyy.mochymusic.constants.PlayerStatusBarDefault)
        // the full video mode fills the screen sideways, a status bar down one side of it would cut into the picture
        val (playerStyle) = com.mochyy.mochymusic.utils.rememberEnumPreference(
            com.mochyy.mochymusic.constants.PlayerStyleKey,
            com.mochyy.mochymusic.constants.PlayerStyle.FLAGSHIP,
        )
        // and the bedside is a clock on the nightstand, a row of notifications over it would only glow in the dark
        val portrait = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        // on its side the phone has little height to spare, so every style gets the whole of it
        val styleHidesStatusBar = !statusBarShown || !portrait || playerStyle == com.mochyy.mochymusic.constants.PlayerStyle.VIDEO || playerStyle.isBedside
        // a module's live surface gone fullscreen takes both bars' room too, only while it's up
        val surfaceFullscreen = com.mochyy.mochymusic.ui.player.styles.SurfaceSession.fullscreen
        val hideStatusBar = styleHidesStatusBar || surfaceFullscreen
        // customize's bottom bar brings the navigation bar back, except where it would cut into the video or glow by the bed
        val (navBarShown) = rememberPreference(com.mochyy.mochymusic.constants.PlayerNavBarKey, defaultValue = com.mochyy.mochymusic.constants.PlayerNavBarDefault)
        val hideNavBar = !navBarShown || playerStyle == com.mochyy.mochymusic.constants.PlayerStyle.VIDEO || playerStyle.isBedside || surfaceFullscreen
        // back in the app from home, recents or a dialog it's hidden again, with gesture navigation a swipe from the bottom brings it back for good
        val windowFocused = LocalWindowInfo.current.isWindowFocused
        // the open player hides the navigation bar once the sheet sits at the top and brings it back as soon as it heads down, not whenever it stops exactly at the top which brought the bar back over the open player
        LaunchedEffect(state, windowFocused, hideNavBar) {
            if (!windowFocused) return@LaunchedEffect
            snapshotFlow {
                (if (state.isExpanded) 1 else 0) or (if (!state.isExpandedOrExpanding) 2 else 0)
            }.distinctUntilChanged().collect { flags ->
                val playerOpen = (flags and 1) != 0
                val playerHeadingDown = (flags and 2) != 0
                val controller = WindowCompat.getInsetsController(window, window.decorView.rootView)
                // one behaviour for both bars, set only here: the ipod used to set its own and broke the back swipe on gesture navigation
                if (playerOpen && hideNavBar) {
                    controller.systemBarsBehavior = window.playerNavBarBehavior()
                    controller.hide(WindowInsetsCompat.Type.navigationBars())
                } else if (playerHeadingDown || !hideNavBar) {
                    controller.show(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }
        // the status bar leaves during the last stretch of the open, so its slide runs with the player's instead of after it lands
        LaunchedEffect(state, hideStatusBar, windowFocused) {
            if (!windowFocused) return@LaunchedEffect
            snapshotFlow {
                state.isExpanded || (state.isExpandedOrExpanding && state.progress > StatusBarLeavesAt)
            }.distinctUntilChanged().collect { statusBarAway ->
                val controller = WindowCompat.getInsetsController(window, window.decorView.rootView)
                if (statusBarAway && hideStatusBar) {
                    controller.systemBarsBehavior = window.playerNavBarBehavior()
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
        }
        // set before the bar ever hides and left alone after so hiding it never moves the window off the camera strip, and a fullscreen surface coming and going doesn't count or the window would shift each time
        LaunchedEffect(styleHidesStatusBar, portrait) {
            window.drawUnderCutout(!portrait || styleHidesStatusBar)
        }
        // a bar a swipe brought back while the player stays open goes away again after a moment like the transient one does
        val navBarsShown = WindowInsets.areNavigationBarsVisible
        LaunchedEffect(state, navBarsShown, hideNavBar) {
            if (!navBarsShown || !hideNavBar) return@LaunchedEffect
            snapshotFlow { state.isExpanded }.distinctUntilChanged().collectLatest { playerOpen ->
                if (!playerOpen) return@collectLatest
                delay(2_500)
                WindowCompat.getInsetsController(window, window.decorView.rootView)
                    .hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        // same for a status bar pulled down over a player that hides it
        val statusBarsShown = WindowInsets.areStatusBarsVisible
        LaunchedEffect(state, statusBarsShown, hideStatusBar) {
            if (!statusBarsShown || !hideStatusBar) return@LaunchedEffect
            snapshotFlow { state.isExpanded }.distinctUntilChanged().collectLatest { playerOpen ->
                if (!playerOpen) return@collectLatest
                delay(2_500)
                WindowCompat.getInsetsController(window, window.decorView.rootView)
                    .hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // copies the animation, element blur and rounding settings where draw code and the animation scale read them, the moment they're saved
    private fun followLookSettings() {
        lifecycleScope.launch {
            dataStore.data
                .map { prefs ->
                    LookSettings(
                        animations = prefs[com.mochyy.mochymusic.constants.EnableElementBlurAnimatorKey] ?: true,
                        speed = prefs[com.mochyy.mochymusic.constants.AnimationSpeedKey] ?: 1f,
                        elementBlur = prefs[com.mochyy.mochymusic.constants.ElementBlurKey] ?: true,
                        coverRadius = prefs[com.mochyy.mochymusic.constants.ThumbnailCornerRadiusKey] ?: 25f,
                        rounding = prefs[com.mochyy.mochymusic.constants.AppRoundingKey]
                            ?: prefs[com.mochyy.mochymusic.constants.ThumbnailCornerRadiusKey] ?: 25f,
                        curves = prefs[com.mochyy.mochymusic.constants.MotionCurvesKey],
                        pageFollows = prefs[com.mochyy.mochymusic.constants.PageFollowsFingerKey] ?: true,
                        edgeBounce = prefs[com.mochyy.mochymusic.constants.EdgeBounceKey] ?: true,
                    )
                }
                .distinctUntilChanged()
                .collect { look ->
                    com.mochyy.mochymusic.ui.utils.AppMotion.enabled = look.animations
                    com.mochyy.mochymusic.ui.utils.AppMotion.speed = look.speed
                    com.mochyy.mochymusic.ui.utils.AppMotion.elementBlur = look.elementBlur
                    com.mochyy.mochymusic.ui.utils.AppMotion.pageFollows = look.pageFollows
                    com.mochyy.mochymusic.ui.utils.AppMotion.edgeBounce = look.edgeBounce
                    val r = look.coverRadius.coerceIn(0f, 45f)
                    com.mochyy.mochymusic.ui.component.HomeCardCornerRadius = r.dp
                    com.mochyy.mochymusic.constants.GridThumbnailCornerRadius = (r * 0.6f).coerceIn(0f, 28f).dp
                    com.mochyy.mochymusic.constants.ThumbnailCornerRadius = (r * 0.35f).coerceIn(0f, 16f).dp
                    com.mochyy.mochymusic.ui.theme.LookShapes.setRounding(look.rounding)
                    com.mochyy.mochymusic.ui.motion.MotionCurves.load(look.curves)
                }
        }
    }

    private data class LookSettings(
        val animations: Boolean,
        val speed: Float,
        val elementBlur: Boolean,
        val coverRadius: Float,
        val rounding: Float,
        val curves: String?,
        val pageFollows: Boolean,
        val edgeBounce: Boolean,
    )

    // people who had the old lyrics shader switch off land on the matching shaderless lyric style, once
    private fun moveOffOldLyricsShaderSwitch() {
        lifecycleScope.launch(Dispatchers.IO) {
            if (dataStore[com.mochyy.mochymusic.constants.LyricsWaveAnimationKey] != false) return@launch
            dataStore.edit { prefs ->
                if (prefs[com.mochyy.mochymusic.constants.LyricsWaveAnimationKey] != false) return@edit
                val stored = prefs[com.mochyy.mochymusic.constants.LyricsMotionStyleKey]
                val style = com.mochyy.mochymusic.constants.LyricsMotionStyle.entries.firstOrNull { it.name == stored }
                    ?: com.mochyy.mochymusic.constants.LyricsMotionStyle.MOTION
                prefs[com.mochyy.mochymusic.constants.LyricsMotionStyleKey] = style.withoutShader.name
                prefs.remove(com.mochyy.mochymusic.constants.LyricsWaveAnimationKey)
            }
        }
    }

    /** Audio files shared to Mochy from another app or a file manager are imported as local songs. */
    private fun importSharedAudio(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return false
        val uris = if (intent.action == Intent.ACTION_SEND) {
            listOfNotNull(androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java))
        } else {
            androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java).orEmpty()
        }
        if (uris.isEmpty()) return false
        // handled once: the activity being recreated would otherwise import them again
        intent.action = null
        intent.removeExtra(Intent.EXTRA_STREAM)
        lifecycle.coroutineScope.launch {
            var done = 0
            for (uri in uris) {
                try {
                    com.mochyy.mochymusic.importer.importSharedAudio(applicationContext, database, uri)
                    done++
                } catch (e: Exception) {
                    reportException(e)
                }
            }
            com.mochyy.mochymusic.ui.component.TopToaster.show(
                if (done == 0) {
                    getString(R.string.final_shared_audio_import_failed)
                } else {
                    resources.getQuantityString(R.plurals.final_shared_audio_imported, done, done)
                },
            )
        }
        return true
    }

    // a mochy.fun playlist link: with an invite it joins you as a collaborator, without one it keeps a copy that follows the original
    private fun openSharedPlaylist(remoteId: String, invite: String?, navController: NavHostController) {
        com.mochyy.mochymusic.ui.component.TopToaster.show(getString(R.string.playlist_opening), iconRes = R.drawable.queue_music)
        lifecycle.coroutineScope.launch(Dispatchers.IO) {
            val result = sharedPlaylists.get().open(remoteId, invite)
            withContext(Dispatchers.Main) {
                when (result) {
                    is com.mochyy.mochymusic.social.SharedResult.Ready -> navController.navigate("local_playlist/${result.playlistId}")
                    is com.mochyy.mochymusic.social.SharedResult.Refused -> com.mochyy.mochymusic.ui.component.TopToaster.error(
                        getString(
                            when (result.code) {
                                com.mochyy.mochymusic.social.OfficialApp.UnofficialCode -> R.string.socials_unofficial
                                "playlist_full" -> R.string.playlist_join_full
                                "invite_expired", "no_such_invite" -> R.string.playlist_join_expired
                                "signed_out" -> R.string.playlist_join_signed_out
                                else -> R.string.playlist_open_failed
                            },
                        ),
                    )
                    com.mochyy.mochymusic.social.SharedResult.Offline -> com.mochyy.mochymusic.ui.component.TopToaster.error(getString(R.string.socials_offline))
                }
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        // the device link's notification opens its sheet
        if (intent.action == com.mochyy.mochymusic.link.phone.PhoneLinkService.ActionOpenTvLink) {
            intent.action = null
            openDevicesRequests++
            return
        }
        if (importSharedAudio(intent)) return
        val uri = intent.data ?: intent.extras?.getString(Intent.EXTRA_TEXT)?.toUri() ?: return
        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        val coroutineScope = lifecycle.coroutineScope

        fun safeRouteId(raw: String?): String? =
            raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= 256 && !it.contains('/') && !it.contains("..") && !it.contains('?') && !it.contains('#') && !it.any(Char::isWhitespace) }

        // mochy.fun links are mochy's own pages, checked before the youtube paths below that share names like "playlist"
        if (uri.host.equals("mochy.fun", ignoreCase = true) || uri.host.equals("www.mochy.fun", ignoreCase = true)) {
            val id = safeRouteId(uri.pathSegments.getOrNull(1))
            when (uri.pathSegments.firstOrNull()) {
                "user" -> id?.let { navController.navigate(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.profile(it)) }
                "playlist" -> id?.let { openSharedPlaylist(it, safeRouteId(uri.getQueryParameter("invite")), navController) }
            }
            return
        }

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> safeRouteId(uri.getQueryParameter("list"))?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        CatalogBackend.albumSongs(playlistId).onSuccess { songs ->
                            safeRouteId(songs.firstOrNull()?.album?.id)?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/${android.net.Uri.encode(browseId)}")
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/${android.net.Uri.encode(playlistId)}")
                }
            }

            "browse" -> safeRouteId(uri.lastPathSegment)?.let { browseId ->
                navController.navigate("album/${android.net.Uri.encode(browseId)}")
            }

            "channel", "c" -> safeRouteId(uri.lastPathSegment)?.let { artistId ->
                navController.navigate("artist/${android.net.Uri.encode(artistId)}")
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    navController.navigate(searchRoute(it))
                }
            }

            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> uri.pathSegments.firstOrNull()
                    else -> null
                }

                val playlistId = uri.getQueryParameter("list")

                if (videoId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        CatalogBackend.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        CatalogBackend.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            window.navigationBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalPlayerConnection = androidx.compose.runtime.compositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }
val LocalGlassState = staticCompositionLocalOf<GlassState?> { null }

// true while the app's screens are entirely covered by the fully open player, endless animations wait it out instead of drawing frames nobody can see, only provided around the app's screens
val LocalAppContentObscured = staticCompositionLocalOf<androidx.compose.runtime.State<Boolean>> { AppContentNeverObscured }

private object AppContentNeverObscured : androidx.compose.runtime.State<Boolean> {
    override val value: Boolean get() = false
}

val LocalHideAppChrome = staticCompositionLocalOf { mutableStateOf(false) }

private const val UpdateSnoozeWindowMillis = 24L * 60L * 60L * 1000L

private fun isHiddenChromeRoute(route: String?): Boolean =
    route == "wrapped" ||
        route == "update" ||
        route?.startsWith(com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoute) == true

// keeps dynamic artwork colour reads out of the root activity scope so track changes don't recompose the whole app shell
@Composable
private fun ArtworkColorProvider(
    colorState: androidx.compose.runtime.State<Color>,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalArtworkColor provides colorState.value, content = content)
}

@Composable
private fun HomeUpdatePrompt(navController: NavHostController) {
    val context = LocalContext.current
    val autoCheckEnabled = remember(context) { getAutoUpdateCheckSetting(context) }
    if (!autoCheckEnabled) return
    val onHome by remember(navController) {
        navController.currentBackStackEntryFlow
            .map { it.destination.route == Screens.Home.route }
            .distinctUntilChanged()
    }.collectAsState(initial = true)
    if (!onHome) return
    val (noticeHidden) = rememberPreference(com.mochyy.mochymusic.constants.HideUpdateNoticeKey, defaultValue = false)
    if (noticeHidden) return

    val updateState by com.mochyy.mochymusic.ui.screens.update.rememberUpdateState(deferForLaunch = true)

    val (snoozedAt, setSnoozedAt) = rememberPreference(
        com.mochyy.mochymusic.constants.UpdatePromptSnoozedAtKey,
        defaultValue = 0L,
    )
    val (userName) = rememberPreference(com.mochyy.mochymusic.constants.UsernameKey, "")

    var dismissed by rememberSaveable { mutableStateOf(false) }

    val release = (updateState as? com.mochyy.mochymusic.core.updater.UpdateState.Available)?.release
    val snoozeExpired = System.currentTimeMillis() - snoozedAt > UpdateSnoozeWindowMillis

    if (release != null && snoozeExpired && !dismissed) {
        com.mochyy.mochymusic.ui.screens.update.UpdatePromptSheet(
            release = release,
            userName = userName,
            onSnooze = {
                setSnoozedAt(System.currentTimeMillis())
                dismissed = true
            },
            onDismiss = { dismissed = true },
        )
    }
}
val LocalPlayerAwareWindowInsets = androidx.compose.runtime.compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalCropAlbumArt = compositionLocalOf { false }
val LocalGridItemSize = compositionLocalOf { GridItemSize.BIG }
val LocalSwipeToSong = compositionLocalOf { false }
val LocalIsPlayerExpanded = compositionLocalOf { false }

// colour taken from the current track's artwork so the player's material 3 surfaces can be seeded from the music rather than the wallpaper
val LocalArtworkColor = androidx.compose.runtime.compositionLocalOf { DefaultThemeColor }

val LocalDetailAccentColor = staticCompositionLocalOf<androidx.compose.runtime.MutableState<Color?>> {
    androidx.compose.runtime.mutableStateOf(null)
}

// how far open the player is when its status bar starts sliding away
private const val StatusBarLeavesAt = 0.82f

// with the status bar hidden android 9 to 14 paints a notched phone's camera strip black unless the window may draw there; android 15+ enforces ALWAYS for edge-to-edge and rejects SHORT_EDGES/DEFAULT
private fun android.view.Window.drawUnderCutout(on: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val mode = if (on) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    }
    if (attributes.layoutInDisplayCutoutMode == mode) return
    attributes = attributes.apply { layoutInDisplayCutoutMode = mode }
}

// how the navigation bar hidden under the open player comes back, gesture navigation gets the default mode because the transient one turns the back gesture off and the player looked impossible to close, buttons keep the transient mode
private fun android.view.Window.playerNavBarBehavior(): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val tappable = androidx.core.view.ViewCompat.getRootWindowInsets(decorView)
            ?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.tappableElement())
        if (tappable != null && tappable.left == 0 && tappable.right == 0 && tappable.bottom == 0) {
            return WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
    }
    return WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
}
