// NavBackBridge.kt

package com.mochyy.mochymusic.ui.component

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

// how much of a page's closing animation a back swipe may play before the finger lets go, the rest is what's left to watch after it
private const val SwipePeek = 0.22f

// set on pages that open from a cover, those are the ones a finger can carry
internal val LocalNavBackBridge = staticCompositionLocalOf<NavBackBridge?> { null }

// sits between the phone's back swipe and the nav host: a cover page rides on the finger, every other page only peeks, since the host plays just the time the swipe left over and a long swipe made the page snap away
internal class NavBackBridge(val phone: NavigationEventDispatcherOwner) : NavigationEventDispatcherOwner {
    override val navigationEventDispatcher = NavigationEventDispatcher()

    private val pages = mutableListOf<PageFollow>()
    private var held: PageFollow? = null
    private var asking: Pair<PageFollow, Offset>? = null
    private var releaseSpeed: Offset? = null
    private val edgeSpeed = VelocityTracker()

    /** a finger is on a back swipe right now, as opposed to a back button */
    var swiping = false
        private set
    private var edgeAt = Offset.Zero

    // swipes that start on the page go through the phone's own line, so a selection or a search in front still closes first
    private val swipe = DirectNavigationEventInput()
    private val fromPhone = PhoneBack()
    private val toHost = HostBack()

    fun attach() {
        phone.navigationEventDispatcher.addHandler(fromPhone)
        phone.navigationEventDispatcher.addInput(swipe)
        navigationEventDispatcher.addInput(toHost)
    }

    fun detach() {
        navigationEventDispatcher.removeInput(toHost)
        phone.navigationEventDispatcher.removeInput(swipe)
        fromPhone.remove()
    }

    fun add(page: PageFollow) {
        pages += page
    }

    fun forget(page: PageFollow) {
        pages -= page
        if (held === page) {
            held = null
            toHost.cancel()
        }
    }

    /** a finger moving sideways on [page] asks for it, false when something in front of it wants the back first */
    fun pickUp(page: PageFollow, at: Offset): Boolean {
        if (held === page) {
            page.regrab()
            return true
        }
        asking = page to at
        swipe.backStarted(NavigationEvent(touchX = at.x.coerceAtLeast(0f), touchY = at.y.coerceAtLeast(0f)))
        asking = null
        if (held === page) return true
        swipe.backCancelled()
        return false
    }

    fun release(page: PageFollow, speed: Offset) {
        if (held !== page) return
        releaseSpeed = speed
        if (page.shouldClose(speed)) swipe.backCompleted() else swipe.backCancelled()
        releaseSpeed = null
    }

    fun putBack(page: PageFollow) {
        if (held === page) swipe.backCancelled()
    }

    // what an edge swipe takes: the settled cover page on top, a button press has no finger to follow
    private fun carriedFromEdge(event: NavigationEvent): Pair<PageFollow, Offset>? {
        if (event.swipeEdge == NavigationEvent.EDGE_NONE || !event.touchX.isFinite() || !event.touchY.isFinite()) return null
        val page = pages.lastOrNull { it.canBeTaken() } ?: return null
        return page to page.toLocal(Offset(event.touchX, event.touchY))
    }

    private fun NavigationEvent.at(progress: Float) =
        NavigationEvent(swipeEdge = swipeEdge, progress = progress, touchX = touchX, touchY = touchY, frameTimeMillis = frameTimeMillis)

    private inner class PhoneBack : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, isBackEnabled = false) {
        override fun onBackStarted(event: NavigationEvent) {
            swiping = asking != null || event.swipeEdge != NavigationEvent.EDGE_NONE
            edgeSpeed.resetTracking()
            edgeAt = Offset(event.touchX, event.touchY)
            val onItsWayHome = held
            if (onItsWayHome != null) {
                onItsWayHome.regrab()
                return
            }
            val wanted = asking ?: carriedFromEdge(event)
            if (wanted == null) {
                toHost.start(event.at(event.progress * SwipePeek))
                return
            }
            val (page, at) = wanted
            held = page
            page.take(at)
            // held at the very start of its close, the host only puts the page behind in place
            toHost.start(event.at(0f))
            toHost.progress(event.at(0f))
        }

        override fun onBackProgressed(event: NavigationEvent) {
            val page = held
            if (page == null) {
                toHost.progress(event.at(event.progress * SwipePeek))
                return
            }
            val now = Offset(event.touchX, event.touchY)
            if (!now.x.isFinite() || !now.y.isFinite()) return
            edgeSpeed.addPosition(SystemClock.uptimeMillis(), now)
            page.moveBy(now - edgeAt)
            edgeAt = now
        }

        override fun onBackCompleted() {
            val page = held
            held = null
            page?.letGo(speed())
            toHost.complete()
            swiping = false
        }

        override fun onBackCancelled() {
            swiping = false
            val page = held
            if (page == null) {
                toHost.cancel()
                return
            }
            page.returnHome(speed()) {
                if (held === page) held = null
                toHost.cancel()
            }
        }

        private fun speed(): Offset = releaseSpeed ?: edgeSpeed.calculateVelocity().let { Offset(it.x, it.y) }
    }

    private inner class HostBack : NavigationEventInput() {
        fun start(event: NavigationEvent) = dispatchOnBackStarted(event)
        fun progress(event: NavigationEvent) = dispatchOnBackProgressed(event)
        fun complete() = dispatchOnBackCompleted()
        fun cancel() = dispatchOnBackCancelled()

        // the phone's back is only ours while the host has a page to go back to
        override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
            fromPhone.isBackEnabled = hasEnabledHandlers
        }
    }
}

// wraps the nav host, whose own back handler then listens to the bridge instead of the phone
@Composable
internal fun BridgedBack(content: @Composable () -> Unit) {
    val phone = LocalNavigationEventDispatcherOwner.current
    if (phone == null) {
        content()
        return
    }
    val bridge = remember(phone) { NavBackBridge(phone) }
    DisposableEffect(bridge) {
        bridge.attach()
        onDispose { bridge.detach() }
    }
    CompositionLocalProvider(
        LocalNavigationEventDispatcherOwner provides bridge,
        LocalNavBackBridge provides bridge,
        content = content,
    )
}

// a page's own back handlers talk to the phone again, only the host itself goes through the bridge
@Composable
internal fun PageBackScope(carried: Boolean, content: @Composable () -> Unit) {
    val bridge = LocalNavBackBridge.current
    if (bridge == null) {
        content()
        return
    }
    CompositionLocalProvider(
        LocalNavigationEventDispatcherOwner provides bridge.phone,
        LocalNavBackBridge provides if (carried) bridge else null,
        content = content,
    )
}
