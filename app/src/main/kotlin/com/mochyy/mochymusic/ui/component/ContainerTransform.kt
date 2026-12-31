// ContainerTransform.kt

package com.mochyy.mochymusic.ui.component

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LocalDetailAccentEntry
import com.mochyy.mochymusic.ui.theme.LocalDetailAccentState
import kotlin.math.abs
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry

/** every Home cover card is drawn with this radius, so the open transition starts from it */
var HomeCardCornerRadius by mutableStateOf(25.dp)

/** the soft spring a screen grows out of its card on (~0.6s), interruptible like iOS opening an app */
const val ContainerOpenDamping = 0.88f
const val ContainerOpenStiffness = 150f

// the way back is a fixed length ease with zero landing slope so closing glides into the resting card without a sudden jump at the end
const val ContainerCloseMillis = 600
val ContainerCloseEasing = CubicBezierEasing(0.26f, 0.04f, 0.0f, 1.0f)

internal val CardOpenSpec by curved(MotionGroup.PAGES) {
    MotionGroup.PAGES.spring(ContainerOpenDamping, ContainerOpenStiffness, Rect.VisibilityThreshold)
}

// the card and the home behind it both close on this one, so they can't drift apart after the pages curve is changed
internal val PageCloseTween by curved(MotionGroup.PAGES) {
    MotionGroup.PAGES.tween<Float>(ContainerCloseMillis, easing = ContainerCloseEasing)
}

// both sides follow the same spring or the same closing curve
@OptIn(ExperimentalSharedTransitionApi::class)
private val ContainerBoundsTransform = BoundsTransform { initial, target ->
    if (target.width < initial.width || target.height < initial.height) CardCloseSpec else CardOpenSpec
}

// what each tapped card looked like by its screen's key plus the width and height an opened screen settles at, so both sides of the transition clip to the same outline, only touched on the main thread
private object ContainerTransformRegistry {
    val sourceWidths = HashMap<String, Float>()
    val sourceHeights = HashMap<String, Float>()
    val sourceRadii = HashMap<String, Dp>()
    val sourceCovers = HashMap<String, String>()
    // which screens are showing a card for each key right now, so a page can tell where it was opened from
    val hosts = HashMap<String, MutableList<String>>()
    // every card showing each screen key, in the order they appeared
    val scopedOwners = HashMap<String, MutableList<TransformOwner>>()
    // per-key refcount of open target pages so pop transitions know when a morph target exists
    val activeTargets = HashMap<String, Int>()
    // remembers which duplicate card index was tapped so closing returns to the exact same slot
    val preferredOwnerIndex = HashMap<String, Int>()
    // pins each opening destination entry to the exact source screen entry that launched it
    val pendingTargetHosts = HashMap<String, String>()
    var targetWidth = 0f
    var targetHeight = 0f

    fun registerTarget(scoped: String) {
        activeTargets[scoped] = (activeTargets[scoped] ?: 0) + 1
    }

    // keep the source while its page is open, even when navigation drops the list behind it
    fun forgetIfUnused(key: String, scoped: String) {
        if (scoped in scopedOwners || scoped in activeTargets) return
        sourceWidths.remove(scoped)
        sourceHeights.remove(scoped)
        sourceRadii.remove(scoped)
        preferredOwnerIndex.remove(scoped)
        if (key !in hosts && activeTargets.keys.none { it.startsWith("$key@") }) sourceCovers.remove(key)
    }

    fun unregisterTarget(key: String, scoped: String) {
        val next = (activeTargets[scoped] ?: 0) - 1
        if (next <= 0) {
            activeTargets.remove(scoped)
            preferredOwnerIndex.remove(scoped)
            forgetIfUnused(key, scoped)
        } else {
            activeTargets[scoped] = next
        }
    }
}

// the nav entry this is composed in, "" outside a nav host
@Composable
private fun currentScreenId(): String = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.id.orEmpty()

// cards only pair with a page inside one screen's key, so Home's and Library's Liked cards never morph into each other on a tab switch
private const val NO_HOST_SENTINEL = "\u0000"
private fun screenKey(key: String, screenId: String?) = "$key@$screenId"

// the cover the tapped card was showing, the opened screen draws it from its first frame insted of growing an empty canvas while its own data loads
fun containerTransformCover(key: String?): String? =
    key?.let { ContainerTransformRegistry.sourceCovers[it] }

// checks if the departing screen hosts this card and pins it as the opening page's host so rapid tab switches never cross-pair
internal fun prepareContainerTransformEnter(
    key: String?,
    fromEntryId: String?,
    toEntryId: String?,
): Boolean {
    if (key == null || fromEntryId == null || toEntryId == null) return false
    val hasHost = ContainerTransformRegistry.hosts[key]?.contains(fromEntryId) == true
    if (ContainerTransformRegistry.pendingTargetHosts.size > 16) {
        ContainerTransformRegistry.pendingTargetHosts.clear()
    }
    ContainerTransformRegistry.pendingTargetHosts[toEntryId] = if (hasHost) fromEntryId else NO_HOST_SENTINEL
    return hasHost
}

// true when an open cover target was launched from the given returning nav entry, even if that entry was disposed while covered
internal fun hasContainerTransformTarget(key: String?, hostEntryId: String?): Boolean =
    key != null && hostEntryId != null && (ContainerTransformRegistry.activeTargets[screenKey(key, hostEntryId)] ?: 0) > 0

// kept for callers that arm a card ahead of programmatic navigation; primary cards now stay armed automatically
fun armContainerTransformKey(key: String?) {
    if (key == null) return
    ContainerTransformRegistry.scopedOwners.forEach { (scoped, list) ->
        if (scoped.startsWith("$key@") && list.isNotEmpty() && list.none { it.isPrimary }) {
            list.first().isPrimary = true
        }
    }
}

// the corner radius is worked out from the live bounds instead of its own animation clock so it never drifts from the size spring and a predictive back drag scrubs both at once
@OptIn(ExperimentalSharedTransitionApi::class)
private class MorphingCornerClip(
    private val key: String,
    private val startRadius: Dp,
    private val endRadiusPx: () -> Float,
    private val onBounds: ((Rect, Float) -> Unit)? = null,
) : SharedTransitionScope.OverlayClip {
    private var clipPath: Path? = null

    // how open a page of this size is, 0 as big as its card and 1 all the way up, null when there's no card to compare it with
    fun openness(bounds: Rect): Float? {
        val fromW = ContainerTransformRegistry.sourceWidths[key]
        val toW = ContainerTransformRegistry.targetWidth
        val fromH = ContainerTransformRegistry.sourceHeights[key]
        val toH = ContainerTransformRegistry.targetHeight
        val dw = if (fromW != null) toW - fromW else 0f
        val dh = if (fromH != null) toH - fromH else 0f
        // use whichever axis travels farther so full-width cards (small width delta, large height delta) morph their corners smoothly too
        return when {
            dh > dw && dh > 1f && fromH != null -> ((bounds.height - fromH) / dh).coerceIn(0f, 1f)
            dw > 1f && fromW != null -> ((bounds.width - fromW) / dw).coerceIn(0f, 1f)
            else -> null
        }
    }

    fun radiusAt(openness: Float, density: Density): Float {
        val start = ContainerTransformRegistry.sourceRadii[key] ?: startRadius
        return lerp(with(density) { start.toPx() }, endRadiusPx(), openness)
    }

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val t = openness(bounds) ?: 1f
        onBounds?.invoke(bounds, t)
        val radius = radiusAt(t, density)
        val path = clipPath ?: Path().also { clipPath = it }
        path.rewind()
        path.addRoundRect(RoundRect(bounds, CornerRadius(radius)))
        return path
    }
}

@Composable
private fun rememberMorphingCornerClip(
    key: String,
    startRadius: Dp,
    onBounds: ((Rect, Float) -> Unit)? = null,
): MorphingCornerClip {
    val view = LocalView.current
    val endRadius = remember(view) { screenCornerRadiusPx(view) }
    return remember(key, startRadius, endRadius, onBounds) {
        MorphingCornerClip(key, startRadius, { endRadius }, onBounds)
    }
}

private fun screenCornerRadiusPx(view: View): Float =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) roundedCornerRadiusPx(view) else 0f

@RequiresApi(Build.VERSION_CODES.S)
private fun roundedCornerRadiusPx(view: View): Float =
    view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f

// home or library can show liked songs in two spots at once, so one primary owner holds the shared bounds per screen and tapping a duplicate hands it over without recomposing any other card
private class TransformOwner(
    val key: String,
    val screenId: String,
    val scoped: String,
) : RememberObserver {
    private val owners = ContainerTransformRegistry.scopedOwners.getOrPut(scoped) { mutableListOf() }.also { it += this }
    private val hostList = ContainerTransformRegistry.hosts.getOrPut(key) { mutableListOf() }.also { it += screenId }
    var coordinates: LayoutCoordinates? = null
    private var lastSize = IntSize.Zero
    private var lastRadius = Dp.Unspecified
    private var lastCover: String? = null

    fun place(at: LayoutCoordinates, radius: Dp, cover: String?) {
        coordinates = at
        // sliding the page changes placement but the card dimensions usually stay the same
        if (at.size == lastSize && radius == lastRadius && cover == lastCover) return
        lastSize = at.size
        lastRadius = radius
        lastCover = cover
        if (isPrimary) publish()
    }

    private fun publish() {
        if (lastSize == IntSize.Zero) return
        ContainerTransformRegistry.sourceWidths[scoped] = lastSize.width.toFloat()
        ContainerTransformRegistry.sourceHeights[scoped] = lastSize.height.toFloat()
        ContainerTransformRegistry.sourceRadii[scoped] = lastRadius
        lastCover?.let { ContainerTransformRegistry.sourceCovers[key] = it }
    }

    // per-owner flag so claiming a duplicate card only recomposes the two affected owners
    var isPrimary by mutableStateOf(owners.size == 1)

    init {
        if ((ContainerTransformRegistry.activeTargets[scoped] ?: 0) > 0) {
            val preferred = ContainerTransformRegistry.preferredOwnerIndex[scoped]
            if (preferred != null && preferred == owners.lastIndex && !isPrimary) {
                owners.forEach { it.isPrimary = (it === this) }
            }
        }
    }

    fun claim() {
        val index = owners.indexOf(this)
        if (index >= 0) ContainerTransformRegistry.preferredOwnerIndex[scoped] = index
        if (owners.size > 1 && !isPrimary) {
            owners.forEach { it.isPrimary = (it === this) }
            publish()
        }
    }

    fun contains(point: Offset): Boolean =
        coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.contains(point) == true

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()

    private fun release() {
        val wasPrimary = isPrimary
        owners.remove(this)
        if (owners.isEmpty()) {
            ContainerTransformRegistry.scopedOwners.remove(scoped)
        } else if (wasPrimary) {
            // the card left (scrolled away, say), so the one still showing takes over instead of nobody
            owners.first().apply {
                isPrimary = true
                publish()
            }
        }
        hostList.remove(screenId)
        if (hostList.isEmpty()) ContainerTransformRegistry.hosts.remove(key)
        ContainerTransformRegistry.forgetIfUnused(key, scoped)
    }
}

// tracks an open destination page in the registry from its first frame until it leaves composition
private class TargetRegistration(private val key: String, private val scoped: String) : RememberObserver {
    init {
        ContainerTransformRegistry.registerTarget(scoped)
    }

    override fun onRemembered() = Unit
    override fun onForgotten() = ContainerTransformRegistry.unregisterTarget(key, scoped)
    override fun onAbandoned() = ContainerTransformRegistry.unregisterTarget(key, scoped)
}

// a finger went down at point in window pixels so any duplicate card under it takes primary before the tap lands
fun claimContainerTransformAt(point: Offset) {
    for (owners in ContainerTransformRegistry.scopedOwners.values) {
        // only duplicates need a hit test, the sole card is already the primary
        if (owners.size < 2) continue
        for (i in 0 until owners.size) {
            val owner = owners[i]
            if (owner.contains(point)) {
                owner.claim()
                break
            }
        }
    }
}

/** the tapped side: a cover card on Home (or anywhere a playlist can be opened from) */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.containerTransformSource(
    key: String?,
    cornerRadius: Dp = HomeCardCornerRadius,
    coverUrl: String? = null,
): Modifier {
    if (key == null) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val visibilityScope = LocalNavAnimatedContentScope.current ?: return this
    val screenId = currentScreenId()
    val scoped = remember(key, screenId) { screenKey(key, screenId) }
    val owner = remember(scoped) { TransformOwner(key, screenId, scoped) }

    val placed = this
        .onPlaced {
            owner.place(it, cornerRadius, coverUrl)
        }
        // on a tv the remote picks a card by focusing it
        .onFocusChanged { if (it.hasFocus) owner.claim() }

    if (!owner.isPrimary) return placed

    val cardOpacity = remember(scoped) { mutableFloatStateOf(0f) }
    val onBounds = remember(scoped, visibilityScope) {
        { _: Rect, remaining: Float ->
            // only the returning card blends over the page, from 83% to 96% of the way home
            if (visibilityScope.transition.targetState == EnterExitState.Visible) {
                val t = ((0.17f - remaining) / 0.13f).coerceIn(0f, 1f)
                cardOpacity.floatValue = t * t * (3f - 2f * t)
            }
        }
    }
    val clip = rememberMorphingCornerClip(scoped, cornerRadius, onBounds)
    return with(sharedScope) {
        val state = rememberSharedContentState(scoped)
        placed.sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = visibilityScope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = ContainerBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillBounds),
            zIndexInOverlay = 2f,
            clipInOverlayDuringTransition = clip,
        ).drawWithCache {
            var paint: Paint? = null
            val bounds = Rect(Offset.Zero, size)
            onDrawWithContent {
                if (!state.isMatchFound || !sharedScope.isTransitionActive) {
                    drawContent()
                } else if (visibilityScope.transition.targetState == EnterExitState.Visible) {
                    val opacity = cardOpacity.floatValue
                    if (opacity >= 1f) {
                        drawContent()
                    } else if (opacity > 0f) {
                        // group only the small card during the handoff so the page never needs a full size alpha layer
                        val blend = paint ?: Paint().also { paint = it }
                        blend.alpha = opacity
                        drawContext.canvas.withSaveLayer(bounds, blend) { drawContent() }
                    }
                }
            }
        }
    }
}

/** the opened side: the root of the screen that grows out of the card */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.containerTransformTarget(
    key: String?,
    sourceCornerRadius: Dp = HomeCardCornerRadius,
    requireSource: Boolean = false,
): Modifier {
    if (key == null) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val visibilityScope = LocalNavAnimatedContentScope.current ?: return this
    // prefer the exact host pinned by nav enterTransition, falling back to the last live host screen
    val own = currentScreenId()
    val savedHost = rememberSaveable(key) {
        ContainerTransformRegistry.pendingTargetHosts.remove(own)
            ?: ContainerTransformRegistry.hosts[key]?.lastOrNull { it != own }
            ?: NO_HOST_SENTINEL
    }
    val hostId = savedHost.takeUnless { it == NO_HOST_SENTINEL }
    if (requireSource && hostId == null) return this
    val scoped = remember(key, hostId) { screenKey(key, hostId) }
    remember(scoped) { TargetRegistration(key, scoped) }
    val detailAccent = LocalDetailAccentState.current
    val accentEntry = LocalDetailAccentEntry.current
    val morphCoverage = remember(scoped) { mutableFloatStateOf(Float.NaN) }
    // kept out of snapshot state so getClipPath never subscribes SharedTransitionLayout's own draw scope to morphCoverage
    val lastCoverage = remember(scoped) { FloatArray(1) { Float.NaN } }
    val onBounds: ((Rect, Float) -> Unit)? = remember(detailAccent, accentEntry, morphCoverage, lastCoverage) {
        if (accentEntry == null) {
            null
        } else {
            { bounds, axisProgress ->
                val toH = ContainerTransformRegistry.targetHeight
                val scrimH = detailAccent.scrimHeightPx
                val bottomCover = if (toH > 1f && scrimH > 1f) {
                    ((bounds.bottom - (toH - scrimH)) / scrimH).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val coverage = (axisProgress * bottomCover).coerceIn(0f, 1f)
                val prev = lastCoverage[0]
                if (prev.isNaN() || abs(prev - coverage) > 0.0005f) {
                    lastCoverage[0] = coverage
                    morphCoverage.floatValue = coverage
                }
            }
        }
    }
    val page = rememberPageFollow(sharedScope, visibilityScope)
    val bridge = LocalNavBackBridge.current
    val direction = LocalLayoutDirection.current
    // while a finger carries the page its real place comes from there, the transition still has it at full size
    val clipBounds: ((Rect, Float) -> Unit)? = remember(page, onBounds) {
        if (page == null || onBounds == null) onBounds else { bounds, open -> if (!page.isCarried) onBounds(bounds, open) }
    }
    val clip = rememberMorphingCornerClip(scoped, sourceCornerRadius, clipBounds)
    // a page with no card to go back to rounds its corners as if it had a small one
    val opennessOf: (Rect) -> Float = remember(clip) {
        { rect ->
            clip.openness(rect) ?: ContainerTransformRegistry.targetWidth.let { full ->
                if (full <= 0f) 1f else ((rect.width / full - SmallestCarriedPage) / (1f - SmallestCarriedPage)).coerceIn(0f, 1f)
            }
        }
    }
    if (page != null) SideEffect { page.onMoved = onBounds?.let { told -> { rect -> told(rect, opennessOf(rect)) } } }

    return with(sharedScope) {
        val sharedContentState = rememberSharedContentState(scoped)
        if (accentEntry != null) {
            DisposableEffect(accentEntry, sharedScope, sharedContentState, morphCoverage) {
                accentEntry.bindMorph(
                    active = { sharedScope.isTransitionActive && sharedContentState.isMatchFound },
                    coverage = morphCoverage,
                )
                onDispose { accentEntry.unbindMorph(morphCoverage) }
            }
            LaunchedEffect(sharedScope, morphCoverage, lastCoverage) {
                snapshotFlow { sharedScope.isTransitionActive }.collect { active ->
                    if (!active) {
                        lastCoverage[0] = Float.NaN
                        morphCoverage.floatValue = Float.NaN
                    }
                }
            }
        }
        this@containerTransformTarget
            .sharedBounds(
                sharedContentState = sharedContentState,
                animatedVisibilityScope = visibilityScope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = ContainerBoundsTransform,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop, Alignment.TopCenter),
                zIndexInOverlay = 1f,
                clipInOverlayDuringTransition = clip,
            )
            .onSizeChanged {
                ContainerTransformRegistry.targetWidth = it.width.toFloat()
                ContainerTransformRegistry.targetHeight = it.height.toFloat()
            }
            .then(
                if (page == null || bridge == null) {
                    Modifier
                } else {
                    Modifier.followsFinger(
                        page = page,
                        bridge = bridge,
                        direction = direction,
                        leaving = { visibilityScope.transition.targetState == EnterExitState.PostExit },
                        radius = { rect -> clip.radiusAt(opennessOf(rect), this) },
                    )
                },
            )
    }
}
