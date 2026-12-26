// brings a look's overlay into the app: loads its pictures, lays the see-through layer over the window and tells it where the bars are

package com.mochyy.mochymusic.ui.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.view.ViewGroup
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ActiveOverlay
import com.mochyy.mochymusic.ui.component.BottomSheetState
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.MiniPillFrame
import com.mochyy.mochymusic.ui.utils.AppMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OverlayHost(
    sheet: BottomSheetState,
    miniPill: MiniPillFrame,
    /** the whole window, and where the tabs' pill sits in it; no height means there is none of its own */
    width: Dp,
    height: Dp,
    navTop: Dp,
    navHeight: Dp,
    topBarBottom: Dp,
    /** something else is in front: a sheet or setup */
    quiet: () -> Boolean,
    /** the launch is still playing, so there are no bars to lie on yet */
    launching: () -> Boolean,
) {
    val active = ActiveSkin.overlay
    if (active == null || active.amount <= 0f || !AppMotion.enabled) {
        // nothing left behind once the pack is off
        DisposableEffect(Unit) {
            Overlay.stage = null
            onDispose { }
        }
        return
    }
    val art by produceState<OverlayArt?>(null, active.skin, active.overlay) {
        value = null
        value = withContext(Dispatchers.IO) { loadOverlayArt(active.skin, active.overlay) }
    }
    art?.let { RunningOverlay(active, it, sheet, miniPill, width, height, navTop, navHeight, topBarBottom, quiet, launching) }
}

@Composable
private fun RunningOverlay(
    active: ActiveOverlay,
    art: OverlayArt,
    sheet: BottomSheetState,
    miniPill: MiniPillFrame,
    width: Dp,
    height: Dp,
    navTop: Dp,
    navHeight: Dp,
    topBarBottom: Dp,
    quiet: () -> Boolean,
    launching: () -> Boolean,
) {
    val density = LocalDensity.current.density
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = LocalMochyHaptics.current
    val saving by rememberBatterySaver()
    val currentQuiet by rememberUpdatedState(quiet)
    val currentLaunching by rememberUpdatedState(launching)
    val overPlayer by rememberUpdatedState(active.overPlayer)
    // a canvas on its own surface needs android 8, older phones only get the piles
    val falls = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null
    val stage = remember(active.skin, active.overlay, art, active.amount, active.hands, density) {
        OverlayStage(active.overlay, art, density, active.amount, hands = active.hands && falls)
    }
    val surface = remember(stage) { if (falls && activity != null) OverlaySurface(activity, stage) else null }

    DisposableEffect(stage, surface) {
        Overlay.stage = stage
        val content = activity?.findViewById<ViewGroup>(android.R.id.content)
        if (surface != null) content?.addView(surface, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        stage.onStuck = { main.post { haptics.play(HapticCue.TICK) } }
        stage.onFell = { main.post { haptics.play(HapticCue.SKIP) } }
        StackHands.haptics = haptics::play
        StackHands.wake = { surface?.wake() }
        onDispose {
            StackHands.drop()
            StackHands.free = false
            if (Overlay.stage === stage) Overlay.stage = null
            if (surface != null) content?.removeView(surface)
        }
    }

    // where the bars are: only told when the player's sheet really moves
    LaunchedEffect(stage, miniPill, width, height, navTop, navHeight) {
        launch {
            snapshotFlow { Triple(sheet.value, sheet.progress > PillGoneAt, sheet.isDismissed || currentLaunching()) }.collect { (value, opening, gone) ->
                val top = (height - value).value
                stage.placePill(
                    left = miniPill.start.value,
                    top = top,
                    right = (width - miniPill.end).value,
                    bottom = top + miniPill.height.value,
                    solid = !opening && !gone,
                )
                surface?.wake()
            }
        }
        // the wide bar is one pill, so there's nothing under the mini player for a ball to drop onto
        if (navHeight > 0.dp) stage.placeNav(24f, navTop.value, (width - 24.dp).value, (navTop + navHeight).value)
    }

    LaunchedEffect(stage, topBarBottom, width, height) {
        snapshotFlow { sheet.progress <= PillGoneAt && !currentQuiet() && !currentLaunching() }.collect { free ->
            val lowest = height - sheet.collapsedBound.coerceAtLeast(navHeight)
            StackHands.reach.set(0, (topBarBottom.value * density).toInt(), (width.value * density).toInt(), (lowest.value * density).toInt())
            StackHands.free = free
            if (!free) StackHands.drop()
        }
    }

    LaunchedEffect(stage) {
        // stops with the app out of sight, and battery saver keeps the piles but stops what falls on them
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                snapshotFlow { currentQuiet() }.collect {
                    stage.hidden = it
                    surface?.wake()
                }
            }
            launch {
                snapshotFlow {
                    when {
                        saving || currentQuiet() -> 0f
                        sheet.progress > PillGoneAt -> if (overPlayer) OverPlayerAlpha else 0f
                        else -> 1f
                    }
                }.collect {
                    stage.wantedAlpha = it
                    surface?.wake()
                }
            }
            val screen = Rect()
            // nobody sees a pile lag behind a scroll, but a splash next to a cover it should have hit does look wrong
            val every = if (stage.gathers) SettleMillis else SplashMillis
            while (true) {
                delay(every)
                if (!stage.overlay.lands || saving || currentQuiet() || currentLaunching()) continue
                screen.set(0, 0, (width.value * density).toInt(), (height.value * density).toInt())
                stage.settleCovers(every / 1_000f, playerOpen = sheet.progress > 0.5f, screen)
            }
        }
    }
}

@Composable
private fun rememberBatterySaver(): androidx.compose.runtime.State<Boolean> {
    val context = LocalContext.current
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    val state = remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.value = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

// past this much of an open the pill is on its way up and nothing can stay standing on it
private const val PillGoneAt = 0.02f
private const val OverPlayerAlpha = 0.5f
private const val SettleMillis = 420L
private const val SplashMillis = 90L
