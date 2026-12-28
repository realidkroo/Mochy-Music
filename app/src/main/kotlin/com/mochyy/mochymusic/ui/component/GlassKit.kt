package com.mochyy.mochymusic.ui.component

import android.graphics.RenderNode
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.abs
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.link.isTelevision
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.utils.rememberPreference

@Stable
class GlassState {
    // the backdrop render node typed as any on purpose, naming the api 29 class in a property type crashed android 8 and 9 with a missing class error all over the app
    var renderNode by mutableStateOf<Any?>(null)
    var rootPosition by mutableStateOf(Offset.Zero)
    // plain coordinates for relative offset math so a root and its glass sliding together don't invalidate draw
    internal var rootCoords: LayoutCoordinates? = null
    internal var rawRootPosition: Offset = Offset.Zero
    // bumped only when fallback gl readers need a frame, so api 31+ draws don't churn every frame
    internal var drawGeneration by mutableLongStateOf(0L)
    // bumped on discard or when fresh content lands after a discard so module glass redraws cleanly
    internal var resetGeneration by mutableLongStateOf(0L)
    // tracks whether the recorded backdrop node currently holds a valid display list without recomposing on every frame
    internal var hasBackdropContent by mutableStateOf(false)
    // count of active fallback glass readers; api 29-30 skips recording when zero
    internal val fallbackReaders = mutableIntStateOf(0)
    // notified whenever glassRoot records a fresh frame so api 29-32 fallback glass updates live instead of freezing on mount
    private val fallbackListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val positionListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    init {
        register(this)
    }

    internal fun addPositionListener(listener: () -> Unit) {
        positionListeners.add(listener)
    }

    internal fun removePositionListener(listener: () -> Unit) {
        positionListeners.remove(listener)
    }

    internal fun notifyPositionChanged() {
        val count = positionListeners.size
        if (count == 0) return
        for (i in 0 until count) {
            runCatching { positionListeners[i].invoke() }
        }
    }

    // offset of a glass surface inside this root's own coordinates, cancelling out shared sheet translations
    internal fun relativeOffsetOf(coords: LayoutCoordinates): Offset {
        val root = rootCoords
        if (root != null && root.isAttached && coords.isAttached) {
            return runCatching { root.localPositionOf(coords, Offset.Zero) }
                .getOrElse { coords.positionInWindow() - rawRootPosition }
        }
        return coords.positionInWindow() - rawRootPosition
    }

    internal fun addFallbackReader(onDraw: (() -> Unit)? = null) {
        if (onDraw != null) fallbackListeners.add(onDraw)
        fallbackReaders.intValue++
    }

    internal fun removeFallbackReader(onDraw: (() -> Unit)? = null) {
        if (onDraw != null) fallbackListeners.remove(onDraw)
        fallbackReaders.intValue = (fallbackReaders.intValue - 1).coerceAtLeast(0)
    }

    internal fun notifyFallbackReaders() {
        val count = fallbackListeners.size
        if (count == 0) return
        for (i in 0 until count) {
            runCatching { fallbackListeners[i].invoke() }
        }
    }

    // drops the recorded screen display list when the window hides so gpu textures can be reclaimed
    fun discard() {
        if (hasBackdropContent) hasBackdropContent = false
        val node = renderNode ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) glassNodeDiscard(node)
        drawGeneration++
        resetGeneration++
    }

    companion object {
        // weak registry so hiding the window discards every screen's backdrop node, not only the root one
        private val live = java.util.Collections.newSetFromMap(java.util.WeakHashMap<GlassState, Boolean>())

        private fun register(state: GlassState) {
            synchronized(live) { live.add(state) }
        }

        fun discardAll() {
            val snapshot = synchronized(live) { live.toList() }
            snapshot.forEach { runCatching { it.discard() } }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun glassNodeDiscard(node: Any) {
    (node as RenderNode).discardDisplayList()
}

// render node helpers, each is only entered above the api level that defines the class so older devices never reach the reference

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeFor(existing: Any?, width: Int, height: Int): Any =
    (existing as? RenderNode ?: RenderNode("GlassRoot")).apply { setPosition(0, 0, width, height) }

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeHasContent(node: Any): Boolean = (node as RenderNode).hasDisplayList()

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeBeginRecording(node: Any): android.graphics.Canvas = (node as RenderNode).beginRecording()

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeEndRecording(node: Any) {
    (node as RenderNode).endRecording()
}

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeWidth(node: Any): Int = (node as RenderNode).width

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeHeight(node: Any): Int = (node as RenderNode).height

@RequiresApi(Build.VERSION_CODES.Q)
internal fun android.graphics.Canvas.drawGlassNode(node: Any) {
    drawRenderNode(node as RenderNode)
}

@RequiresApi(Build.VERSION_CODES.Q)
internal fun damageNode(width: Int, height: Int): Any =
    RenderNode("DamageBoundary").apply {
        setPosition(0, 0, width, height)
        // the renderer only bounds a change by a node's size when the node clips to it, compose's own layers clip by outline so any change in them counted as the whole screen
        setClipToBounds(true)
    }

@RequiresApi(Build.VERSION_CODES.Q)
private fun damageNodeBeginRecording(node: Any): android.graphics.Canvas = (node as RenderNode).beginRecording()

@RequiresApi(Build.VERSION_CODES.Q)
private fun damageNodeEndRecording(node: Any) {
    (node as RenderNode).endRecording()
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun android.graphics.Canvas.drawDamageNode(node: Any) {
    drawRenderNode(node as RenderNode)
}

// keeps whatever moves inside as a layer (place, scale, fade) from counting as a change to the rest of the screen, so only use it where nothing draws outside; something drawn anew every frame needs loopPaint, compose repaints the window for that whatever is around it
fun Modifier.damageBoundary(): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        this
    } else {
        this.drawWithCache {
            val width = size.width.toInt()
            val height = size.height.toInt()
            val node = if (width > 0 && height > 0) damageNode(width, height) else null
            onDrawWithContent {
                val target = drawContext.canvas
                if (node == null || !target.nativeCanvas.isHardwareAccelerated) {
                    drawContent()
                    return@onDrawWithContent
                }
                drawContext.canvas = Canvas(damageNodeBeginRecording(node))
                try {
                    drawContent()
                } finally {
                    drawContext.canvas = target
                    damageNodeEndRecording(node)
                }
                target.nativeCanvas.drawDamageNode(node)
            }
        }
            // a plain layer inside, so content that draws itself repaints only this rectangle
            .graphicsLayer()
    }

fun Modifier.glassRoot(state: GlassState, isActive: () -> Boolean = { true }): Modifier = this
    .onGloballyPositioned { coords ->
        state.rootCoords = coords
        val pos = coords.positionInWindow()
        val moved = abs(pos.x - state.rawRootPosition.x) > 0.5f || abs(pos.y - state.rawRootPosition.y) > 0.5f
        if (moved) {
            state.rawRootPosition = pos
            if (isActive()) {
                state.rootPosition = pos
                state.notifyPositionChanged()
            }
        }
    }
    .drawWithCache {
        val width = size.width.toInt()
        val height = size.height.toInt()

        val node: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && width > 0 && height > 0) {
            glassNodeFor(state.renderNode, width, height)
        } else null

        state.renderNode = node
        var wasRecording = false

        onDrawWithContent {
            val drawContextCanvas = drawContext.canvas
            val recordForApi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && state.fallbackReaders.intValue > 0)

            if (node != null && recordForApi && isActive() && drawContextCanvas.nativeCanvas.isHardwareAccelerated) {
                val nativeCanvas = glassNodeBeginRecording(node)
                val composeCanvas = Canvas(nativeCanvas)

                drawContext.canvas = composeCanvas
                try {
                    drawContent()
                } finally {
                    drawContext.canvas = drawContextCanvas
                    glassNodeEndRecording(node)
                }
                val ready = glassNodeHasContent(node)
                if (state.hasBackdropContent != ready) {
                    state.hasBackdropContent = ready
                    if (ready) state.resetGeneration++
                } else if (!wasRecording && ready) {
                    // kick module glass once when recording resumes after a transition or sheet freeze
                    state.resetGeneration++
                }
                wasRecording = true
                if (state.fallbackReaders.intValue > 0) {
                    state.drawGeneration++
                    state.notifyFallbackReaders()
                }

                if (ready) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            } else {
                wasRecording = false
                if (node == null && state.hasBackdropContent) state.hasBackdropContent = false
                drawContent()
            }
        }
    }

// backdrop colour for the floating glass chrome, a fixed dark tone from the figma because the material you colour washes these surfaces out under white icons and a white hairline
val GlassChromeColor = Color(0xFF131313)

/** Backdrop blur for that chrome, heavier than the 24f default so it reads as properly frosted. */
const val GlassChromeBlurRadius = 48f

/** how strongly a coloured page's accent washes over the chrome glass, over its usual dark tint */
private const val ChromeAccentWash = 0.55f

// the open page's accent as a wash for the nav pill and mini player, blended from active nav entries at draw time so transitions and predictive back never recompose chrome
@Composable
fun rememberChromeAccentWash(): () -> Color {
    val detailAccent = com.mochyy.mochymusic.ui.theme.LocalDetailAccentState.current
    return remember(detailAccent) { { detailAccent.chromeWashColor(ChromeAccentWash) } }
}

// how far below full resolution a glass surface draws what's under it before blurring, a wide blur hides the lost detail so half or quarter size gives the same glass for less work, small radii keep full resolution
internal fun glassDownscale(effectiveRadius: Float, low: Boolean = false): Int = when {
    effectiveRadius >= 64f -> 4
    // low quality drops a step sooner: a little softer, a quarter of the pixels to draw and blur
    low && effectiveRadius >= 32f -> 4
    effectiveRadius >= 16f -> 2
    // the faint first steps of a low progressive bar are its biggest, and drawn at full size they cost the most for a blur you can hardly see
    low && effectiveRadius >= 2f -> 2
    else -> 1
}

/** The blur quality chosen in Appearance, for every glass surface under it. */
val LocalBlurQuality = androidx.compose.runtime.staticCompositionLocalOf { DefaultBlurQuality }

// flagship chips that don't always declare a performance class; anything else waits for one
private val StrongGlassChips = listOf(
    "sm8350", "sm8450", "sm8475", "sm8550", "sm8635", "sm8650", "sm8750", // snapdragon 888 up to 8 elite
    "mt6983", "mt6985", "mt6989", "mt6991", // dimensity 9000 up to 9400
)

/** the quality a phone starts on until someone picks one in Customisation */
val DefaultBlurQuality: com.mochyy.mochymusic.constants.BlurQuality by lazy {
    val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.lowercase(java.util.Locale.ROOT) else ""
    // high's glass took 11 to 15 ms of gpu per scroll frame on a mid-range 120 hz phone, more than a frame has
    val strong = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        (Build.VERSION.MEDIA_PERFORMANCE_CLASS >= Build.VERSION_CODES.S || StrongGlassChips.any { soc.startsWith(it) })
    if (strong) com.mochyy.mochymusic.constants.BlurQuality.HIGH else com.mochyy.mochymusic.constants.BlurQuality.LOW
}

/** Lays its content out [margin] px bigger on every side, centred over the space it takes. */
internal fun Modifier.bleed(margin: () -> Int): Modifier = layout { measurable, constraints ->
    val m = margin().coerceAtLeast(0)
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
    val placeable = measurable.measure(Constraints.fixed(width + m * 2, height + m * 2))
    layout(width, height) { placeable.place(-m, -m) }
}

/** The size a downscaled layout was given, before it was divided down. */
private class FullSize {
    var width = 0
    var height = 0
}

/** Lays its content out at 1/[downscale] of the space it takes, from the top left. */
private fun Modifier.downscaledLayout(downscale: () -> Int, full: FullSize): Modifier = layout { measurable, constraints ->
    val k = downscale().coerceAtLeast(1)
    val fullWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val fullHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    full.width = fullWidth
    full.height = fullHeight
    val placeable = measurable.measure(
        Constraints.fixed((fullWidth + k - 1) / k, (fullHeight + k - 1) / k)
    )
    layout(fullWidth, fullHeight) { placeable.place(0, 0) }
}

// only the page behind a moving card is filtered, leaving the shared overlay sharp
@Composable
internal fun RecedingPage(progress: State<Float>?, content: @Composable () -> Unit) {
    val enabled = progress != null && rememberGlassBlurAvailable()
    val radius = if (enabled) with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() } else 0f
    val fallback = if (enabled && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) remember { GlassState() } else null
    val page = when {
        fallback != null -> Modifier.glassRoot(fallback)
        enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            Modifier.recedingBlur(radius, progress)
        else -> Modifier
    }
    Box(Modifier.fillMaxSize().then(page)) { content() }
    if (fallback != null && progress != null) {
        GlassPillBackground(
            state = fallback,
            blurRadius = { radius * progress.value.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// keep the page at its real layout size and apply the animated radius to a smaller layer
@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.recedingBlur(radius: Float, progress: State<Float>): Modifier {
    val (strength) = rememberPreference(com.mochyy.mochymusic.constants.BlurStrengthPxKey, defaultValue = 25f)
    val peak = radius * (strength / 25f)
    if (peak <= 0.5f) return this
    val low = LocalBlurQuality.current == com.mochyy.mochymusic.constants.BlurQuality.LOW
    val k = glassDownscale(peak, low)
    val full = remember { FullSize() }
    return clipToBounds()
        .downscaledLayout({ k }, full)
        .graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = k.toFloat()
            scaleY = k.toFloat()
            clip = true
            renderEffect = BlurEffectCache.get(peak * progress.value.coerceIn(0f, 1f) / k)
        }
        .layout { measurable, constraints ->
            val page = measurable.measure(Constraints.fixed(full.width, full.height))
            layout(constraints.maxWidth, constraints.maxHeight) {
                page.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f / k
                    scaleY = 1f / k
                }
            }
        }
}

/** The last masked glass effect, reused while its radius, size and mask stay the same. */
private class MaskedEffectCache {
    var radius = -1f
    var width = -1f
    var height = -1f
    var tileOrdinal = -1
    var mask: Brush? = null
    var effect: RenderEffect? = null
}

// the blur and the mask in one effect, the blurred content kept only wher the mask is opaque, which saves the extra offscreen layer
@RequiresApi(Build.VERSION_CODES.S)
private fun maskedBlurEffect(radius: Float, tileMode: android.graphics.Shader.TileMode, mask: android.graphics.Shader): RenderEffect {
    val content = if (radius > 0.5f) {
        android.graphics.RenderEffect.createBlurEffect(radius, radius, tileMode)
    } else {
        android.graphics.RenderEffect.createOffsetEffect(0f, 0f)
    }
    return android.graphics.RenderEffect.createBlendModeEffect(
        content,
        android.graphics.RenderEffect.createShaderEffect(mask),
        android.graphics.BlendMode.DST_IN,
    ).asComposeRenderEffect()
}

// whatever draw draws blurred by the radius and optionally faded by the mask, drawn at the downscaled resolution for that radius and scaled back up, draw works in full size coordinates
@Composable
internal fun DownscaledBlur(
    radius: () -> Float,
    tileMode: android.graphics.Shader.TileMode?,
    mask: Brush?,
    modifier: Modifier = Modifier,
    /** Draw into a buffer of its own even without a blur, for a [draw] that erases with blend modes. */
    offscreen: (() -> Boolean)? = null,
    // set to grow the blur from sharp to radius across the height (true: strongest at the bottom), android 13+ only
    growDown: Boolean? = null,
    // grows across the width instead (growDown true: strongest at the right), full strength ramp of the way along
    growAcross: Boolean = false,
    growRamp: Float = 1f,
    // skip the progressive offscreen copy at zero blur when there is no tint or foundation to draw
    skipZeroBlur: Boolean = false,
    // skip drawing and re-blurring while covered by the open player
    obscured: (() -> Boolean)? = null,
    draw: DrawScope.(fullSize: Size) -> Unit,
) {
    if (growDown != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ProgressiveBlurBands(radius, mask, modifier, offscreen, growDown, growAcross, growRamp, skipZeroBlur, obscured, draw)
        return
    }
    val currentRadius by rememberUpdatedState(radius)
    val currentOffscreen by rememberUpdatedState(offscreen)
    val currentObscured by rememberUpdatedState(obscured)
    // A radius that animates only re-lays this out when it crosses into another resolution step.
    val low = LocalBlurQuality.current == com.mochyy.mochymusic.constants.BlurQuality.LOW
    val downscale by remember(low) { derivedStateOf { glassDownscale(currentRadius(), low) } }
    val maskCache = remember { MaskedEffectCache() }
    val full = remember { FullSize() }

    Box(
        modifier = modifier
            .clipToBounds()
            .then(
                // Without RenderEffect (below API 31) the mask is applied the old way.
                if (mask != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = mask, blendMode = BlendMode.DstIn)
                        }
                } else Modifier
            )
            // without its own bounds a blur that follows something small repaints the whole window along with itself
            .damageBoundary()
    ) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .downscaledLayout({ downscale }, full)
                .graphicsLayer {
                    if (currentObscured?.invoke() == true) {
                        renderEffect = null
                        return@graphicsLayer
                    }
                    val k = downscale.toFloat()
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0f, 0f)
                    val r = currentRadius() / k
                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val mode = tileMode ?: android.graphics.Shader.TileMode.DECAL
                        if (mask is ShaderBrush) {
                            if (size.minDimension <= 0f) {
                                null
                            } else {
                                val quantized = if (r > 0.5f) BlurEffectCache.quantize(r) else 0f
                                val cache = maskCache
                                if (cache.effect == null || cache.radius != quantized || cache.width != size.width ||
                                    cache.height != size.height || cache.tileOrdinal != mode.ordinal || cache.mask != mask
                                ) {
                                    cache.effect = maskedBlurEffect(quantized, mode, mask.createShader(size))
                                    cache.radius = quantized
                                    cache.width = size.width
                                    cache.height = size.height
                                    cache.tileOrdinal = mode.ordinal
                                    cache.mask = mask
                                }
                                cache.effect
                            }
                        } else {
                            BlurEffectCache.get(r, mode)
                        }
                    } else {
                        null
                    }
                    compositingStrategy = if (currentOffscreen?.invoke() == true) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    clip = true
                }
        ) {
            if (currentObscured?.invoke() == true) return@Canvas
            val k = downscale.toFloat()
            val fullSize = Size(full.width.toFloat(), full.height.toFloat())
            scale(1f / k, 1f / k, pivot = Offset.Zero) { draw(fullSize) }
        }
    }
}

@Composable
fun GlassPillBackground(
    state: GlassState,
    blurRadius: () -> Float = { 24f },
    tint: Color = Color.Transparent,
    foundationColor: Color? = null,
    shape: Shape? = null,

    // null means decal and is resolved inside the api 31 guard, naming decal as a default argument made every caller evaluate it and threw nosuchfielderror on android 8 through 11
    tileMode: android.graphics.Shader.TileMode? = null,
    // fades the finished glass by this brush's alpha like a dstin would, on api 31+ the mask runs inside the blur's own effect and needs no offscreen layer
    mask: Brush? = null,
    /** a colour laid over [tint], read only while drawing so it can animate without recomposing */
    accentWash: (() -> Color)? = null,
    // also blur a margin of the backdrop as wide as the blur around the surface so the edges are blurred from what's really past them, drawn outside the bounds so the parent has to clip
    bleed: Boolean = false,
    // grows the blur from sharp at the start to blurRadius at the far end, in one pass (android 13+)
    progressive: BlurDirection? = null,
    // how far along the progressive blur reaches its full radius (1 is the far end), holding it from there on
    progressiveRamp: Float = 1f,
    // live gpu dual-kawase blur on android 10-11 (api 29-30) when blur is enabled
    fallbackBlur: Boolean = true,
    // optional mask kind for the android 10-11 fallback blur (0 none, 1 top fade, 2 bottom fade, 3 radial)
    fallbackMaskMode: Int = 0,
    fallbackMaskParam: Float = 0.72f,
    // lets bars outside LocalAppContentObscured pause fallback captures while the player covers them
    obscured: (() -> Boolean)? = null,
    modifier: Modifier = Modifier
) {
    if (LookTheme.noBlur) {
        val flat = LookTheme.cardFill(foundationColor ?: Color.Black)
        val flatMod = if (shape != null) modifier.clip(shape).background(flat) else modifier.background(flat)
        Box(modifier = flatMod)
        return
    }
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    if (disableBlur && progressive == null) {
        val clipped = if (shape != null) modifier.clip(shape) else modifier.clipToBounds()
        Spacer(
            modifier = clipped
                .then(
                    if (mask != null) {
                        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    } else {
                        Modifier
                    }
                )
                .drawBehind {
                    if (foundationColor != null) drawRect(color = foundationColor)
                    if (tint != Color.Transparent) drawRect(color = tint)
                    val wash = accentWash?.invoke()
                    if (wash != null && wash.alpha > 0f) drawRect(color = wash)
                    if (mask != null) drawRect(brush = mask, blendMode = BlendMode.DstIn)
                }
        )
        return
    }
    val (blurStrengthPx) = rememberPreference(com.mochyy.mochymusic.constants.BlurStrengthPxKey, defaultValue = 25f)

    val currentBlurRadius by rememberUpdatedState(blurRadius)

    // The blur actually applied, clamped the way BlurEffectCache clamps it.
    val radius = {
        if (disableBlur) 0f
        else BlurEffectCache.effectiveRadius(currentBlurRadius() * (blurStrengthPx / 25f))
    }

    if (fallbackBlur && !disableBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        FallbackGlassBlur(
            state = state,
            radius = radius,
            tint = tint,
            foundationColor = foundationColor,
            accentWash = accentWash,
            progressive = progressive,
            progressiveRamp = progressiveRamp,
            maskMode = fallbackMaskMode,
            maskParam = fallbackMaskParam,
            obscuredOverride = obscured,
            modifier = modifier.then(if (shape != null) Modifier.clip(shape) else Modifier),
        )
        return
    }

    var relPosition by remember(state) { mutableStateOf<Offset?>(null) }
    val ownCoords = remember(state) { arrayOfNulls<LayoutCoordinates>(1) }
    val currentObscured by rememberUpdatedState(obscured)
    val refresh = remember(state) {
        {
            val coords = ownCoords[0]
            if (currentObscured?.invoke() == true) {
                // the bar can move while hidden, so the old offset is no longer safe on the first frame back
                if (relPosition != null) relPosition = null
            } else if (coords != null && coords.isAttached) {
                val rel = state.relativeOffsetOf(coords)
                val last = relPosition
                if (last == null || abs(rel.x - last.x) > 0.5f || abs(rel.y - last.y) > 0.5f) relPosition = rel
            }
            Unit
        }
    }
    DisposableEffect(state) {
        state.addPositionListener(refresh)
        onDispose { state.removePositionListener(refresh) }
    }

    // draw uniform accent wash outside the blur when unmasked so animated detail tints never re-blur frozen chrome
    val overlayWash = mask == null && accentWash != null
    val skipZeroBlur = foundationColor == null && tint == Color.Transparent && (overlayWash || accentWash == null)
    DownscaledBlur(
        radius = radius,
        tileMode = tileMode,
        mask = mask,
        growDown = progressive?.let { it == BlurDirection.TopToBottom },
        growRamp = progressiveRamp,
        skipZeroBlur = skipZeroBlur,
        obscured = obscured,
        modifier = modifier
            .then(if (shape != null) Modifier.clip(shape) else Modifier)
            .then(
                if (overlayWash) {
                    Modifier.drawWithContent {
                        drawContent()
                        val wash = accentWash.invoke()
                        if (wash.alpha > 0f) drawRect(color = wash)
                    }
                } else Modifier
            )
            .then(
                // no blur below android 12 so nothing to read past the edges, low quality keeps to the bar itself, and snapping the margin to 16px steps stops animating radii from creating dozens of scratch render targets
                if (bleed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    LocalBlurQuality.current == com.mochyy.mochymusic.constants.BlurQuality.HIGH
                ) {
                    Modifier.bleed {
                        val raw = kotlin.math.ceil(radius()).toInt()
                        if (raw <= 0) 0 else ((raw + 15) / 16) * 16
                    }
                } else Modifier
            )
            .onGloballyPositioned { coords ->
                ownCoords[0] = coords
                refresh()
            },
    ) { fullSize ->
        if (foundationColor != null) {
            drawRect(color = foundationColor, size = fullSize)
        }
        if (!disableBlur && radius() > 0.5f) {
            val node = state.renderNode
            if (node != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && state.hasBackdropContent && glassNodeHasContent(node)) {
                val offset = relPosition ?: ownCoords[0]?.takeIf { it.isAttached }?.let(state::relativeOffsetOf) ?: Offset.Zero
                translate(left = -offset.x, top = -offset.y) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            }
        }
        if (tint != Color.Transparent) {
            drawRect(color = tint, size = fullSize)
        }
        if (!overlayWash) {
            val wash = accentWash?.invoke()
            if (wash != null && wash.alpha > 0f) {
                drawRect(color = wash, size = fullSize)
            }
        }
    }
}

enum class BlurDirection { TopToBottom, BottomToTop }

// the hairline where a flat bar's blur stops, when progressive blur is off
private val FlatBarEdgeColor = Color.White.copy(alpha = 0.16f)
private val FlatBarEdgeWidth = 1.dp

// how dark the one even tint is that replaces a bar's fading scrim while progressive blur is off
const val FlatBarScrimAlpha = 0.45f

// whether bars blur progressively; off, they're flat with a hairline, and their own fading scrims turn into one tint
@Composable
fun rememberProgressiveBlur(): Boolean {
    if (LookTheme.noBlur) return false
    val context = androidx.compose.ui.platform.LocalContext.current
    // tvs default to flat blur to avoid multi-pass gpu cost on entry-level boxes unless the user turns it on
    val defaultEnabled = remember(context) { !context.isTelevision() }
    val (enabled) = rememberPreference(com.mochyy.mochymusic.constants.EnableProgressiveBlurKey, defaultValue = defaultEnabled)
    return enabled
}

@Composable
fun ProgressiveGlassBackground(
    state: GlassState,
    maxBlurRadius: () -> Float = { 24f },
    tint: Color = Color.Transparent,
    foundationColor: Color? = null,
    direction: BlurDirection = BlurDirection.TopToBottom,
    modifier: Modifier = Modifier,
    steps: Int = 5,
    fallbackBlur: Boolean = true,
    obscured: () -> Boolean = { false },
    // how much of the sharp end the one-pass blur fades in over
    sharpEnd: Float = 1f / steps.coerceAtLeast(1),
) {
    if (LookTheme.noBlur) {
        val flat = LookTheme.cardFill(foundationColor ?: Color.Black)
        val lineColor = LookTheme.line
        val strokeW = LookTheme.outline
        Box(
            modifier = modifier
                .background(flat)
                .drawWithContent {
                    drawContent()
                    if (lineColor != null && strokeW > 0.dp) {
                        val h = strokeW.toPx()
                        val y = if (direction == BlurDirection.TopToBottom) 0f else size.height - h
                        drawRect(lineColor, topLeft = Offset(0f, y), size = Size(size.width, h))
                    }
                },
        )
        return
    }
    // off, the bar is one even blur that stops at a hard edge with a hairline, a classic frosted bar instead of a fade
    if (!rememberProgressiveBlur()) {
        Box(
            modifier = modifier
                .clipToBounds()
                .drawWithContent {
                    drawContent()
                    val line = FlatBarEdgeWidth.toPx()
                    val y = if (direction == BlurDirection.TopToBottom) 0f else size.height - line
                    drawRect(FlatBarEdgeColor, topLeft = Offset(0f, y), size = Size(size.width, line))
                },
        ) {
            GlassPillBackground(
                state = state,
                blurRadius = maxBlurRadius,
                tint = tint,
                foundationColor = foundationColor,
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                // blurred from what's really past the edge, so the hard edge doesn't smear into a glow
                bleed = true,
                fallbackBlur = fallbackBlur,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    // android 10-11 opt-in module progressive blur runs in one kawase + ramp pass instead of stacking 5 layers
    if (fallbackBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val fade = 1f / steps.coerceAtLeast(1)
        Box(modifier = modifier) {
            GlassPillBackground(
                state = state,
                blurRadius = maxBlurRadius,
                tint = tint,
                foundationColor = foundationColor,
                progressive = direction,
                fallbackBlur = true,
                fallbackMaskMode = if (direction == BlurDirection.TopToBottom) 1 else 2,
                fallbackMaskParam = fade,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    // low quality too: its stacked steps each drew and blurred the list again, three to five times per scroll frame
    val smooth = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (smooth) {
        // one pass whose radius grows row by row, faded in where the first step used to fade in (low draws it in one band, see BandPlan)
        val mask = remember(direction, sharpEnd) {
            if (direction == BlurDirection.TopToBottom) {
                Brush.verticalGradient(0f to Color.Transparent, sharpEnd to Color.Black, 1f to Color.Black)
            } else {
                Brush.verticalGradient(0f to Color.Black, (1f - sharpEnd) to Color.Black, 1f to Color.Transparent)
            }
        }
        Box(modifier = modifier) {
            GlassPillBackground(
                state = state,
                blurRadius = maxBlurRadius,
                tint = tint,
                foundationColor = foundationColor,
                mask = mask,
                progressive = direction,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    val effectiveSteps = if (LocalBlurQuality.current == com.mochyy.mochymusic.constants.BlurQuality.LOW) {
        steps.coerceAtMost(3)
    } else {
        steps
    }
    Box(modifier = modifier) {
        for (i in 1..effectiveSteps) {
            val fraction = i.toFloat() / effectiveSteps

            val radiusProvider = { maxBlurRadius() * (fraction * fraction) }

            val fadeStart = (i - 1).toFloat() / effectiveSteps
            val heightFraction = 1f - fadeStart

            if (heightFraction > 0f) {
                val internalFadeDistance = (1f / effectiveSteps) / heightFraction
                // each step fades in over its first slice, the mask runs inside the step's blur instead of a full width offscreen buffer per step every frame
                val mask = remember(direction, internalFadeDistance) {
                    if (direction == BlurDirection.TopToBottom) {
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            internalFadeDistance to Color.Black,
                            1f to Color.Black
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.Black,
                            (1f - internalFadeDistance) to Color.Black,
                            1f to Color.Transparent
                        )
                    }
                }

                GlassPillBackground(
                    state = state,
                    blurRadius = radiusProvider,
                    tint = tint,
                    foundationColor = foundationColor,
                    mask = mask,
                    obscured = obscured,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(heightFraction)
                        .align(if (direction == BlurDirection.TopToBottom) androidx.compose.ui.Alignment.BottomCenter else androidx.compose.ui.Alignment.TopCenter)
                )
            }
        }
    }
}
