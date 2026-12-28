// a bleeding cover carried on past its foot: the same picture flipped under itself, blurred more the further down it goes, easing into the background that moves behind it

package com.mochyy.mochymusic.ui.player.styles

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.modules.skin.SkinMirror
import com.mochyy.mochymusic.ui.component.DownscaledBlur
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.player.flagship.AmbientColors
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.flagship.ToneGrid
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors
import com.mochyy.mochymusic.ui.player.rememberReflectionPicture
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.utils.rememberPreference

/** the cover's own recording and where it is on the player, handed from the cover to the background that draws it again */
@Stable
internal class CoverMirror {
    var look: SkinMirror? by mutableStateOf(null)
        private set
    var layer: GraphicsLayer? by mutableStateOf(null)
        private set

    /** the cover's box in the background's own pixels, read while laying out and drawing */
    var place: Rect by mutableStateOf(Rect.Zero)
        private set

    /** the cover's size before any zoom; the background draws first, when the recording doesn't know its own yet */
    var own: Size by mutableStateOf(Size.Zero)
        private set

    /** the cover's colours, for how bright it is where words sit on it */
    internal var colors: AmbientColors? by mutableStateOf(null)

    private var ground: LayoutCoordinates? = null
    private var cover: LayoutCoordinates? = null

    fun shows(layer: GraphicsLayer, look: SkinMirror) {
        this.layer = layer
        this.look = look
    }

    // only the cover that's showing takes it down, a new one may already have moved in
    fun leaves(layer: GraphicsLayer) {
        if (this.layer !== layer) return
        this.layer = null
        look = null
        cover = null
        place = Rect.Zero
    }

    fun coverAt(coords: LayoutCoordinates) {
        cover = coords
        own = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
        follow()
    }

    fun groundAt(coords: LayoutCoordinates) {
        ground = coords
        follow()
    }

    private fun follow() {
        val under = ground?.takeIf { it.isAttached } ?: return
        val over = cover?.takeIf { it.isAttached } ?: return
        place = under.localBoundingBoxOf(over, clipBounds = false)
    }

    /** where the background's copy starts */
    fun top(from: Float): Float = place.top + place.height * from
}

/** true where the blur can grow in one pass from the live cover; everywhere else a small copy blurred once stands in */
@Composable
internal fun rememberLiveMirror(preview: Boolean): Boolean {
    val (blurOff) = rememberPreference(DisableBlurKey, defaultValue = false)
    return !preview && !blurOff && !LookTheme.noBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        LocalBlurQuality.current == BlurQuality.HIGH
}

/** how the sharp cover ends over its mirror: at once where the copy under it is still sharp too, over a long stretch where the copy is blurred all over */
internal fun mirrorFoot(from: Float, live: Boolean): Brush =
    Brush.verticalGradient(from to Color.Black, (from + if (live) 0.06f else 0.32f).coerceAtMost(1f) to Color.Transparent)

/** the mirror itself, drawn with the background so the player's glass buttons see it too */
@Composable
internal fun CoverMirrorBackdrop(mirror: CoverMirror, context: SkinContext) {
    val look = mirror.look ?: return
    val layer = mirror.layer ?: return
    val live = rememberLiveMirror(context.preview)
    val morph = LocalPlayerMorph.current.takeIf { !context.preview }
    val pages = LocalPlayerPages.current.takeIf { !context.preview }
    val colors = rememberAmbientColors()
    FollowPicture(colors, context.track.artwork)
    DisposableEffect(mirror, colors) {
        mirror.colors = colors
        onDispose { if (mirror.colors === colors) mirror.colors = null }
    }
    val mask = remember(look.fade) { mirrorMask(look.fade) }
    // where it really was laid out, so a frame that draws before the next layout still lines up with the cover
    val laid = remember { mutableIntStateOf(0) }
    val region = Modifier.under(laid) { mirror.top(look.from) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { mirror.groundAt(it) }
            // the cover is still on its way up from the mini player until then, a whole picture with nothing under it
            .graphicsLayer {
                val risen = morph?.let { smooth((it.progress() - 0.6f) / 0.4f) } ?: 1f
                // a cover that lifts off into a page takes its reflection along, or its top edge would stand there as a line
                val left = pages?.let { smooth(it.flown() / 0.3f) } ?: 0f
                alpha = risen * (1f - left)
                clip = true
            },
    ) {
        if (live) {
            val blurPx = with(LocalDensity.current) { look.blurFor(context.values).dp.toPx() }
            DownscaledBlur(
                radius = { blurPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = mask,
                growDown = true,
                growRamp = look.ramp,
                modifier = region.damageBoundary(),
            ) { full ->
                mirrored(mirror.place, laid.intValue, full, mirror.own) { drawLayer(layer) }
            }
        } else {
            val picture = rememberReflectionPicture(context.track.artwork)
            val image = remember(picture) { picture?.asImageBitmap() }
            Spacer(
                region
                    .damageBoundary()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawBehind {
                        val still = image ?: return@drawBehind
                        mirrored(mirror.place, laid.intValue, size, Size(still.width.toFloat(), still.height.toFloat())) { drawImage(still) }
                        drawRect(brush = mask, blendMode = BlendMode.DstIn)
                    },
            )
        }
        // a white cover would swallow the white words over it, so it's shaded by how bright the picture is down there
        val shade = remember { Brush.verticalGradient(0f to Color.Transparent, 0.31f to Color.Black, 1f to Color.Black) }
        Spacer(
            region
                .drawBehind { drawRect(brush = shade, alpha = (look.shade * (0.5f + 0.5f * colors.glare())).coerceIn(0f, 1f)) },
        )
    }
}

/** shade along the cover's top edge for the words up there, only as much as the picture under them is bright */
@Composable
internal fun CoverTopShade(mirror: CoverMirror, modifier: Modifier) {
    val morph = LocalPlayerMorph.current
    Spacer(
        modifier.drawBehind {
            val look = mirror.look ?: return@drawBehind
            val colors = mirror.colors ?: return@drawBehind
            val shown = morph?.let { smooth((it.progress() - 0.6f) / 0.4f) } ?: 1f
            drawRect(brush = TopShade, alpha = (look.shade * (0.15f + 0.7f * colors.topLight()) * shown).coerceIn(0f, 1f))
        },
    )
}

private val TopShade = Brush.verticalGradient(
    0f to Color.Black,
    0.14f to Color.Black.copy(alpha = 0.86f),
    0.24f to Color.Black.copy(alpha = 0.3f),
    0.34f to Color.Transparent,
)

// 0 for a dark or mid picture up there, 1 for a white one; the grid keeps its colours darker than the picture, so this undoes that first
private fun AmbientColors.topLight(): Float {
    var light = 0f
    for (cell in 1..2) {
        val c = tone(ToneGrid + cell)
        light += (maxOf(c.red, c.green, c.blue) + minOf(c.red, c.green, c.blue)) / 4f
    }
    return (((light - 0.1f) / 0.42f - 0.5f) / 0.4f).coerceIn(0f, 1f)
}

// the picture where the cover is, then flipped under it, then the right way up again on a screen that's taller than both
private fun DrawScope.mirrored(place: Rect, top: Int, full: Size, own: Size, picture: DrawScope.() -> Unit) {
    if (place.isEmpty || own.isEmpty()) return
    val sx = place.width / own.width
    val sy = place.height / own.height
    for (copy in 0..2) {
        val upright = copy != 1
        // each one starts a pixel into the one above, or their two soft edges leave a hairline between them
        val start = place.top - top + (place.height - 1f) * copy
        if (start >= full.height) return
        withTransform({
            translate(place.left, if (upright) start else start + place.height)
            scale(sx, if (upright) sy else -sy, Offset.Zero)
        }) { picture() }
    }
}

// all of it down to where the words start, then thinner and thinner so the moving colours come through, never quite gone
private fun mirrorMask(fade: Float): Brush = Brush.verticalGradient(
    0f to Color.Black,
    0.27f to Color.Black,
    0.43f to Color.Black.copy(alpha = 1f - 0.22f * fade),
    0.62f to Color.Black.copy(alpha = 1f - 0.62f * fade),
    0.86f to Color.Black.copy(alpha = 1f - fade),
)

// always the same height and only moved along with the cover, so nothing in the blur is made again at another size or jumps while the player opens; what runs off the bottom is cut away
private fun Modifier.under(laid: MutableIntState, top: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, (constraints.maxHeight * RegionHeight).toInt()))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val from = top().toInt().coerceIn(0, constraints.maxHeight)
        laid.intValue = from
        placeable.place(0, from)
    }
}

// a share of the player's height, enough to still reach the bottom when the cover has only just begun to grow
private const val RegionHeight = 0.8f
