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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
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
private val ContainerCloseFadeOutEasing = CubicBezierEasing(0.22f, 0f, 0.08f, 1f)
private val ContainerCloseFadeInEasing = CubicBezierEasing(0.2f, 0f, 0.08f, 1f)

// both sides of a match animate their own bounds so they must pick the same spec, shrinking means closing
@OptIn(ExperimentalSharedTransitionApi::class)
private val ContainerBoundsTransform = BoundsTransform { initial, target ->
    if (target.width < initial.width || target.height < initial.height) {
        tween(ContainerCloseMillis, easing = ContainerCloseEasing)
    } else {
        spring(
            dampingRatio = ContainerOpenDamping,
            stiffness = ContainerOpenStiffness,
            visibilityThreshold = Rect.VisibilityThreshold,
        )
    }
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
    // per-key refcount of open target pages so returning cards stay armed without a global snapshot map
    val activeTargets = HashMap<String, Int>()
    // the card currently under a finger or tv focus, updated directly on the two affected owners only
    var touchedOwner: TransformOwner? = null
    // key armed programmatically (like a settings grid tap without touch coordinates)
    var armedKey: String? = null
    var targetWidth = 0f
    var targetHeight = 0f

    fun setTouched(owner: TransformOwner?) {
        val prev = touchedOwner
        if (prev === owner) return
        prev?.touched = false
        touchedOwner = owner
        owner?.touched = true
    }

    fun armUnscopedKey(key: String) {
        val prevKey = armedKey
        if (prevKey != null && prevKey != key) {
            scopedOwners.forEach { (scoped, list) ->
                if (scoped.startsWith("$prevKey@")) list.forEach { it.keyArmed = false }
            }
        }
        armedKey = key
        scopedOwners.forEach { (scoped, list) ->
            if (scoped.startsWith("$key@")) list.forEach { it.keyArmed = true }
        }
    }

    fun registerTarget(scoped: String) {
        val count = (activeTargets[scoped] ?: 0) + 1
        activeTargets[scoped] = count
        if (count == 1) {
            scopedOwners[scoped]?.forEach { it.hasActiveTarget = true }
        }
    }

    fun unregisterTarget(scoped: String) {
        val next = (activeTargets[scoped] ?: 0) - 1
        if (next <= 0) {
            activeTargets.remove(scoped)
            scopedOwners[scoped]?.forEach { it.hasActiveTarget = false }
            val key = scoped.substringBefore('@')
            if (armedKey == key) {
                armedKey = null
                scopedOwners[scoped]?.forEach { it.keyArmed = false }
            }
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

// true when the given nav entry currently hosts a card matching this shared key
internal fun hasContainerTransformHost(key: String?, hostEntryId: String?): Boolean =
    key != null && hostEntryId != null && ContainerTransformRegistry.hosts[key]?.contains(hostEntryId) == true

// true when an open cover target was launched from the given returning nav entry, even if that entry was disposed while covered
internal fun hasContainerTransformTarget(key: String?, hostEntryId: String?): Boolean =
    key != null && hostEntryId != null && (ContainerTransformRegistry.activeTargets[screenKey(key, hostEntryId)] ?: 0) > 0

/** arms a card key before programmatic navigation so its shared bounds attach in time */
fun armContainerTransformKey(key: String?) {
    if (key != null) ContainerTransformRegistry.armUnscopedKey(key)
}

// the corner radius is worked out from the live bounds instead of its own animation clock so it never drifts from the size spring and a predictive back drag scrubs both at once
@OptIn(ExperimentalSharedTransitionApi::class)
private class MorphingCornerClip(
    private val key: String,
    private val startRadius: Dp,
    private val endRadiusPx: () -> Float,
    private val onBounds: ((Rect, Float) -> Unit)? = null,
) : SharedTransitionScope.OverlayClip {
    private val path = Path()

    override fun getClipPath(
        state: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val fromW = ContainerTransformRegistry.sourceWidths[key]
        val toW = ContainerTransformRegistry.targetWidth
        val fromH = ContainerTransformRegistry.sourceHeights[key]
        val toH = ContainerTransformRegistry.targetHeight
        val dw = if (fromW != null) toW - fromW else 0f
        val dh = if (fromH != null) toH - fromH else 0f
        // use whichever axis travels farther so full-width cards (small width delta, large height delta) morph their corners smoothly too
        val t = when {
            dh > dw && dh > 1f && fromH != null -> ((bounds.height - fromH) / dh).coerceIn(0f, 1f)
            dw > 1f && fromW != null -> ((bounds.width - fromW) / dw).coerceIn(0f, 1f)
            else -> 1f
        }
        onBounds?.invoke(bounds, t)
        val start = ContainerTransformRegistry.sourceRadii[key] ?: startRadius
        val radius = lerp(with(density) { start.toPx() }, endRadiusPx(), t)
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

// home can show liked songs in two or three rows at once; only the touched or returning card attaches sharedBounds so scrolling dozens of cards pays zero lookahead cost
private class TransformOwner(
    val key: String,
    val screenId: String,
    val scoped: String,
) : RememberObserver {
    private val owners = ContainerTransformRegistry.scopedOwners.getOrPut(scoped) { mutableListOf() }.also { it += this }
    private val hostList = ContainerTransformRegistry.hosts.getOrPut(key) { mutableListOf() }.also { it += screenId }
    var coordinates: LayoutCoordinates? = null

    // per-owner flags so arming one card never recomposes any other card on screen
    var isPrimary by mutableStateOf(owners.size == 1)
    var touched by mutableStateOf(false)
    var hasActiveTarget by mutableStateOf((ContainerTransformRegistry.activeTargets[scoped] ?: 0) > 0)
    var keyArmed by mutableStateOf(ContainerTransformRegistry.armedKey == key)

    val isArmed: Boolean
        get() = isPrimary && (touched || hasActiveTarget || keyArmed)

    fun claim() {
        if (owners.size > 1 && !isPrimary) {
            owners.forEach { it.isPrimary = (it === this) }
        }
        ContainerTransformRegistry.setTouched(this)
    }

    fun contains(point: Offset): Boolean =
        coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.contains(point) == true

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()

    private fun release() {
        if (ContainerTransformRegistry.touchedOwner === this) {
            ContainerTransformRegistry.touchedOwner = null
        }
        val wasPrimary = isPrimary
        owners.remove(this)
        if (owners.isEmpty()) {
            ContainerTransformRegistry.scopedOwners.remove(scoped)
        } else if (wasPrimary) {
            // the card left (scrolled away, say), so the one still showing takes over instead of nobody
            owners.first().isPrimary = true
        }
        hostList.remove(screenId)
        if (hostList.isEmpty()) ContainerTransformRegistry.hosts.remove(key)
    }
}

// tracks an open destination page in the registry from its first frame until it leaves composition
private class TargetRegistration(private val scoped: String) : RememberObserver {
    init {
        ContainerTransformRegistry.registerTarget(scoped)
    }

    override fun onRemembered() = Unit
    override fun onForgotten() = ContainerTransformRegistry.unregisterTarget(scoped)
    override fun onAbandoned() = ContainerTransformRegistry.unregisterTarget(scoped)
}

/** a finger went down at [point] (window pixels): the card under it claims and arms the page's grow animation before the click fires */
fun claimContainerTransformAt(point: Offset) {
    for (owners in ContainerTransformRegistry.scopedOwners.values) {
        for (i in 0 until owners.size) {
            val owner = owners[i]
            if (owner.contains(point)) {
                owner.claim()
                return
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
            owner.coordinates = it
            ContainerTransformRegistry.sourceWidths[scoped] = it.size.width.toFloat()
            ContainerTransformRegistry.sourceHeights[scoped] = it.size.height.toFloat()
            ContainerTransformRegistry.sourceRadii[scoped] = cornerRadius
            if (coverUrl != null) ContainerTransformRegistry.sourceCovers[key] = coverUrl
        }
        // on a tv the remote picks a card by focusing it
        .onFocusChanged { if (it.hasFocus) owner.claim() }

    if (!owner.isArmed) return placed

    val clip = rememberMorphingCornerClip(scoped, cornerRadius)
    return with(sharedScope) {
        placed.sharedBounds(
            sharedContentState = rememberSharedContentState(scoped),
            animatedVisibilityScope = visibilityScope,
            // the opened screen is drawn above the card so the card fades back in smoothly underneath while the page settles home
            enter = fadeIn(tween(280, delayMillis = 110, easing = ContainerCloseFadeInEasing)),
            exit = fadeOut(tween(220, delayMillis = 40)),
            boundsTransform = ContainerBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = clip,
        )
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
    // the screen still showing this card as the page comes in is the one it opened from, saved so a tab coming back can't re-pick it
    val own = currentScreenId()
    val savedHost = rememberSaveable(key) { ContainerTransformRegistry.hosts[key]?.lastOrNull { it != own } ?: NO_HOST_SENTINEL }
    val hostId = savedHost.takeUnless { it == NO_HOST_SENTINEL }
    if (requireSource && hostId == null) return this
    val scoped = remember(key, hostId) { screenKey(key, hostId) }
    remember(scoped) { TargetRegistration(scoped) }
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
    val clip = rememberMorphingCornerClip(scoped, sourceCornerRadius, onBounds)

    val morphAlpha = visibilityScope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(280)
            } else {
                tween(300, delayMillis = 140, easing = ContainerCloseFadeOutEasing)
            }
        },
        label = "containerTargetFade",
    ) { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }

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
        // modulate alpha instead of fadein inside scaleToBounds so android 13 never allocates a new full-screen render target every frame
        this@containerTransformTarget
            .onSizeChanged {
                ContainerTransformRegistry.targetWidth = it.width.toFloat()
                ContainerTransformRegistry.targetHeight = it.height.toFloat()
            }
            .sharedBounds(
                sharedContentState = sharedContentState,
                animatedVisibilityScope = visibilityScope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = ContainerBoundsTransform,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
                zIndexInOverlay = 1f,
                clipInOverlayDuringTransition = clip,
            )
            .graphicsLayer {
                if (sharedScope.isTransitionActive && sharedContentState.isMatchFound) {
                    val a = morphAlpha.value
                    if (a < 0.999f) {
                        alpha = a
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                }
            }
    }
}
