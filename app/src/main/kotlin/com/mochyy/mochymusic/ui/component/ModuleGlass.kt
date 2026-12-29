// a look module's own glass for the nav bar, the wide bar and the mini player: what's under the bar, blurred, then the module's agsl over it (docs/notes/module-glass.md)

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.modules.skin.ActiveGlass
import kotlin.math.abs
import kotlin.math.ceil

// compiled shaders kept per surface so sheet pill remounts never recompile agsl on the ui thread
internal object ModuleGlassShaderCache {
    private val UniformPattern = Regex("""\buniform\s+\w+\s+(\w+)\b""")
    private val shaders = HashMap<Pair<String, ChromeSurface>, Any>()
    private val uniformsBySource = HashMap<String, Set<String>>()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun shaderFor(glass: ActiveGlass, surface: ChromeSurface): Any? {
        val src = glass.shaderSource ?: return glass.shader
        val key = src to surface
        return synchronized(shaders) {
            shaders[key] ?: createAgslShader(src).also {
                if (shaders.size >= 12) shaders.clear()
                shaders[key] = it
            }
        }
    }

    fun declaredUniforms(glass: ActiveGlass): Set<String>? {
        val src = glass.shaderSource ?: return null
        return synchronized(uniformsBySource) {
            uniformsBySource[src] ?: UniformPattern.findAll(src).map { it.groupValues[1] }.toHashSet().also {
                if (uniformsBySource.size >= 8) uniformsBySource.clear()
                uniformsBySource[src] = it
            }
        }
    }

    fun clear() {
        synchronized(shaders) { shaders.clear() }
        synchronized(uniformsBySource) { uniformsBySource.clear() }
    }
}

/** the effect a bar last built from a glass, kept while nothing it depends on changes */
private class GlassEffectCache {
    var glass: ActiveGlass? = null
    var width = -1f
    var height = -1f
    var margin = -1
    var low = false
    var chrome = 0
    var accent = 0
    var pillRect: androidx.compose.ui.geometry.Rect? = null
    var pillShown = 0f
    var pillLift = 0f
    var kind = -1f
    var density = -1f
    var blur = -1f
    var corner = -1f
    var press = 0f
    var pull = Offset.Zero
    var morph = 0f
    var effect: RenderEffect? = null
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun ModuleChromeGlass(
    state: GlassState,
    glass: ActiveGlass,
    pureBlack: Boolean,
    accentWash: (() -> Color)?,
    surface: ChromeSurface,
    modifier: Modifier = Modifier,
    pill: ((Size) -> ChromePill?)? = null,
    obscured: (() -> Boolean)? = null,
    // the corner of a panel or a card; left out, both ends are round like a bar's
    corner: (() -> Float)? = null,
    // a finger on it, for a glass that swells and leans towards it
    touch: LiquidTouch? = null,
    // more blur than the look's own, so a menu's words stay readable over a busy page
    blurDp: Float = glass.blurDp,
    // in between two surfaces' numbers while one turns into the other, a button into its menu
    kind: (() -> Float)? = null,
    // how much of its blur it has yet, 0 to 1
    blurShare: (() -> Float)? = null,
    // how far it is from holding still, 0 to 1, for a glass that bends light harder while it changes shape
    morph: (() -> Float)? = null,
) {
    val density = LocalDensity.current
    val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary.toArgb()
    val low = LocalBlurQuality.current == BlurQuality.LOW
    // low quality blurs a little less, the shader hears the quality and can skip its own extras
    val blurPx = with(density) { blurDp.dp.toPx() } * (if (low) 0.7f else 1f)
    // the shader may read this far past the bar, and the blur needs room past that so the edge isn't made up
    val margin = ceil(with(density) { glass.marginDp.dp.toPx() } + blurPx * 2f + 2f).toInt()
    val chrome = (if (pureBlack) Color.Black else GlassChromeColor).toArgb()
    var relPosition by remember(state) { mutableStateOf(Offset.Zero) }
    val ownCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentObscured by rememberUpdatedState(obscured)
    DisposableEffect(state) {
        val refresh = {
            val coords = ownCoords[0]
            if (coords != null && coords.isAttached && currentObscured?.invoke() != true) {
                val rel = state.relativeOffsetOf(coords)
                if (abs(rel.x - relPosition.x) > 0.5f || abs(rel.y - relPosition.y) > 0.5f) {
                    relPosition = rel
                }
            }
        }
        state.addPositionListener(refresh)
        onDispose { state.removePositionListener(refresh) }
    }
    val cache = remember { GlassEffectCache() }
    // each surface owns a cached RuntimeShader so nav and mini never overwrite each other or recompile on remount
    val shader = remember(glass, surface) { ModuleGlassShaderCache.shaderFor(glass, surface) }
    val declared = remember(glass) { ModuleGlassShaderCache.declaredUniforms(glass) }

    Box(
        modifier = modifier
            .bleed { margin }
            .onGloballyPositioned { coords ->
                ownCoords[0] = coords
                if (currentObscured?.invoke() == true) return@onGloballyPositioned
                val rel = state.relativeOffsetOf(coords)
                if (abs(rel.x - relPosition.x) > 0.5f || abs(rel.y - relPosition.y) > 0.5f) {
                    relPosition = rel
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .damageBoundary()
                .graphicsLayer {
                    if (currentObscured?.invoke() == true) return@graphicsLayer
                    clip = true
                    // read here, so the pill's slide and lift only rebuild the effect while they move and never recompose
                    val lit = if (glass.drawsPill) pill?.invoke(Size(size.width - margin * 2f, size.height - margin * 2f)) else null
                    val round = corner?.invoke() ?: -1f
                    val press = touch?.press ?: 0f
                    val pull = touch?.pull ?: Offset.Zero
                    val kindNow = kind?.invoke() ?: surface.kind
                    val blurNow = blurPx * (blurShare?.invoke() ?: 1f)
                    val morphNow = morph?.invoke() ?: 0f
                    if (cache.effect == null || cache.corner != round || cache.press != press || cache.pull != pull || cache.glass !== glass || cache.width != size.width || cache.height != size.height ||
                        cache.margin != margin || cache.low != low || cache.chrome != chrome || cache.accent != accent ||
                        cache.pillRect != lit?.rect || cache.pillShown != (lit?.shown ?: 0f) || cache.pillLift != (lit?.lift ?: 0f) || cache.kind != kindNow || cache.morph != morphNow || cache.density != density.density || cache.blur != blurNow
                    ) {
                        cache.effect = glassEffect(glass, shader, declared, size, margin.toFloat(), density.density, low, chrome, accent, kindNow, blurNow, lit, round, press, pull, morphNow)
                        cache.morph = morphNow
                        cache.corner = round
                        cache.press = press
                        cache.pull = pull
                        cache.pillRect = lit?.rect
                        cache.pillShown = lit?.shown ?: 0f
                        cache.pillLift = lit?.lift ?: 0f
                        cache.glass = glass
                        cache.width = size.width
                        cache.height = size.height
                        cache.margin = margin
                        cache.low = low
                        cache.chrome = chrome
                        cache.accent = accent
                        cache.kind = kindNow
                        cache.density = density.density
                        cache.blur = blurNow
                    }
                    renderEffect = cache.effect
                },
        ) {
            if (currentObscured?.invoke() == true) return@Canvas
            // reading resetGeneration redraws after a discard without churning every normal frame
            state.resetGeneration
            val node = state.renderNode
            if (node == null || !glassNodeHasContent(node)) {
                drawRect(Color(chrome).copy(alpha = 0.78f))
                return@Canvas
            }
            translate(left = -relPosition.x, top = -relPosition.y) {
                drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
            }
            // a coloured page's wash goes in under the shader, so the glass bends it like everything else
            val wash = accentWash?.invoke()
            if (wash != null && wash.alpha > 0f) drawRect(wash.copy(alpha = wash.alpha * 0.6f))
        }
    }
}

/** puts the tabs through the look's own glass while its pill is lifted, so the lens bends and lights the icons under it; [pill] and [lit] are the bar's */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun Modifier.throughGlass(glass: ActiveGlass, pill: (Size) -> ChromePill?, lit: Color): Modifier {
    val low = LocalBlurQuality.current == BlurQuality.LOW
    val shader = remember(glass) { ModuleGlassShaderCache.shaderFor(glass, ChromeSurface.Tabs) }
    val declared = remember(glass) { ModuleGlassShaderCache.declaredUniforms(glass) }
    val chrome = GlassChromeColor.toArgb()
    val accent = lit.toArgb()
    return graphicsLayer {
        val lens = pill(size)
        renderEffect = if (lens == null || lens.lift < 0.004f) null else {
            glassEffect(glass, shader, declared, size, 0f, density, low, chrome, accent, ChromeSurface.Tabs.kind, 0f, lens, -1f, 0f, Offset.Zero)
        }
    }
}

// mochy's uniforms first, then the module's own; a name the shader doesn't declare is skipped without throwing exceptions per frame
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun glassEffect(
    glass: ActiveGlass,
    surfaceShader: Any?,
    declared: Set<String>?,
    size: Size,
    margin: Float,
    density: Float,
    low: Boolean,
    chrome: Int,
    accent: Int,
    kind: Float,
    blur: Float,
    pill: ChromePill?,
    corner: Float,
    press: Float,
    pull: Offset,
    morph: Float = 0f,
): RenderEffect {
    val shader = surfaceShader ?: return android.graphics.RenderEffect.createOffsetEffect(0f, 0f).asComposeRenderEffect()
    fun set(name: String, block: () -> Unit) {
        if (declared == null || name in declared) runCatching(block)
    }
    set("size") { shader.setAgslUniform("size", size.width, size.height) }
    set("margin") { shader.setAgslUniform("margin", margin) }
    val roundest = (size.minDimension / 2f - margin).coerceAtLeast(1f)
    set("radius") { shader.setAgslUniform("radius", if (corner >= 0f) corner.coerceIn(0f, roundest) else (size.height / 2f - margin).coerceAtLeast(1f)) }
    set("density") { shader.setAgslUniform("density", density) }
    set("quality") { shader.setAgslUniform("quality", if (low) 0f else 1f) }
    set("chrome") { shader.setAgslColorUniform("chrome", chrome) }
    set("accent") { shader.setAgslColorUniform("accent", accent) }
    set("kind") { shader.setAgslUniform("kind", kind) }
    // the lit tab's pill in the picture's pixels, all zero on a bar without one so another bar's pill never shows through the shared shader
    val rect = pill?.rect?.translate(margin, margin)
    set("pill") { shader.setAgslUniform("pill", rect?.left ?: 0f, rect?.top ?: 0f, rect?.right ?: 0f, rect?.bottom ?: 0f) }
    set("pillShown") { shader.setAgslUniform("pillShown", pill?.shown ?: 0f) }
    set("pillLift") { shader.setAgslUniform("pillLift", pill?.lift ?: 0f) }
    set("tabRow") { shader.setAgslUniform("tabRow", (pill?.firstTab ?: 0f) + margin, pill?.tabStep ?: 0f) }
    set("tabCount") { shader.setAgslUniform("tabCount", (pill?.tabs ?: 0).toFloat()) }
    set("press") { shader.setAgslUniform("press", press) }
    set("pull") { shader.setAgslUniform("pull", pull.x, pull.y) }
    set("morph") { shader.setAgslUniform("morph", morph) }
    glass.uniforms.forEach { (name, value) -> set(name) { shader.setAgslUniform(name, value) } }
    val lens = agslRenderEffect(shader, "content")
    // the blur goes first, then the shader works on the blurred picture
    val effect = if (blur > 0.5f) {
        android.graphics.RenderEffect.createChainEffect(
            lens,
            android.graphics.RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.DECAL),
        )
    } else lens
    return effect.asComposeRenderEffect()
}
