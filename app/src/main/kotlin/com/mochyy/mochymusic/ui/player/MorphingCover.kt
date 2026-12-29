// MorphingCover.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.graphics.withClip
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Size as CoilSize
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.ThumbnailCornerRadius
import com.mochyy.mochymusic.extensions.togglePlayPause
import com.mochyy.mochymusic.ui.component.litBy
import com.mochyy.mochymusic.ui.component.lookCover
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.utils.pointerInputSharedWithSiblings
import com.mochyy.mochymusic.ui.utils.resize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.DownscaledBlur
import com.mochyy.mochymusic.ui.component.rememberCoverBlurAvailable
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import com.mochyy.mochymusic.ui.player.flagship.AnimatedPlayGlyph
import com.mochyy.mochymusic.ui.player.flagship.AnimatedSkipGlyph
import com.mochyy.mochymusic.ui.player.flagship.MiniButtons
import com.mochyy.mochymusic.ui.player.flagship.SkipCycleState
import com.mochyy.mochymusic.ui.player.flagship.TransportFlight
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import com.mochyy.mochymusic.module.catalog.CanvasArtwork
import com.mochyy.mochymusic.LocalGlassState
import com.mochyy.mochymusic.constants.CanvasThumbnailAnimationKey
import com.mochyy.mochymusic.constants.CanvasWifiOnlyKey
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.ForceYtBackdropBlur1500Key
import com.mochyy.mochymusic.constants.PlayVideoBackgroundKey
import com.mochyy.mochymusic.constants.DisableVideoAutoplayKey
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.ui.player.customize.DiscCoverStack
import com.mochyy.mochymusic.ui.player.customize.PlayerBackgroundContent
import com.mochyy.mochymusic.ui.player.customize.CoverGradientBackdrop
import com.mochyy.mochymusic.ui.player.flagship.AmbientBackdrop
import com.mochyy.mochymusic.ui.player.flagship.AmbientColors
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.flagship.rememberBlurredCoverRequest
import com.mochyy.mochymusic.ui.player.flagship.CoverMelt
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.customize.coverArtBox
import com.mochyy.mochymusic.ui.player.customize.coverArtBoxF
import com.mochyy.mochymusic.ui.player.customize.coverCardF
import com.mochyy.mochymusic.ui.player.customize.stageInset
import com.mochyy.mochymusic.ui.player.customize.usesBoxedStage
import com.mochyy.mochymusic.ui.player.customize.isDisc
import com.mochyy.mochymusic.ui.component.ChromeHighlightColor
import com.mochyy.mochymusic.ui.component.FrostedChromeGlass
import com.mochyy.mochymusic.ui.component.agslRenderEffect
import com.mochyy.mochymusic.ui.player.customize.rememberWarpShader
import com.mochyy.mochymusic.ui.component.setAgslUniform
import com.mochyy.mochymusic.ui.component.drawGlassNode
import com.mochyy.mochymusic.ui.component.glassNodeHasContent
import com.mochyy.mochymusic.ui.component.glassNodeHeight
import com.mochyy.mochymusic.ui.component.glassNodeWidth
import com.mochyy.mochymusic.ui.component.RoundedHighlight
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.ui.utils.stableStatusBars

@Stable
private class MorphEndpoints(
    val miniArtHeight: Dp,
    val miniArtX: Dp,
    val miniArtY: Dp,
    val miniPlayX: Dp,
    val miniPlayY: Dp,
    val miniSkipX: Dp,
    val miniSkipY: Dp,
    // the wide mini player's previous button, left of play; worked out on the phone too but never drawn there
    val miniPrevX: Dp,
    val firstButtonX: Dp,
    val lyricsArtSize: Dp,
    val lyricsArtX: Dp,
    val lyricsArtY: Dp,
    val fullTextX: Dp,
    val fullTextY: Dp,
    val fullTextWidth: Dp,
    val fullWidth: Dp,

    val fullArtWidth: Dp,
    val fullArtHeight: Dp,
    val fullArtX: Dp,
    val fullArtY: Dp,
    val fullPlayX: Dp,
    val fullPlayY: Dp,
    val miniHeight: Dp,
    val fullHeight: Dp,
)

@Stable
private class MorphEndpointsPx(
    val miniArtWidthProvider: () -> Float,
    val miniArtHeightPx: Float,
    val miniArtXPx: Float,
    val miniArtYPx: Float,
    val miniPlayXPx: Float,
    val miniPlayYPx: Float,
    val miniSkipXPx: Float,
    val miniSkipYPx: Float,
    val miniPrevXPx: Float,
    val firstButtonXPx: Float,
    val lyricsArtSizePx: Float,
    val lyricsArtXPx: Float,
    val lyricsArtYPx: Float,
    val fullTextXPx: Float,
    val fullTextYPx: Float,
    val fullTextWidthPx: Float,
    val fullWidthPx: Float,
    val fullArtWidthPx: Float,
    val fullArtHeightPx: Float,
    val fullArtXPx: Float,
    val fullArtYPx: Float,
    val fullPlayXPx: Float,
    val fullPlayYPx: Float,
    val miniHeightPx: Float,
    val fullHeightPx: Float,
    val boxedStage: Boolean,
    // what a boxed cover keeps clear at each side, dp
    val stageInset: Float,
    val growLate: Boolean,
    val statusTopPx: Float,
    val dpPx: Float,
    val coverOffset: () -> Float,
    val targetArt: () -> FloatArray? = { null },
    // how full the edge to edge cover is right now, 0 the square card and 1 all of it
    val fullness: () -> Float = { 1f },
) {
    private val card = FloatArray(4)
    private var cardAt = Float.NaN

    // the square card the full cover is for a song that doesn't move, worked out again only when the controls under it did
    fun cardArt(): FloatArray {
        val offset = coverOffset()
        if (offset != cardAt) {
            val box = coverCardF(fullWidthPx, fullHeightPx, statusTopPx, dpPx, offset)
            card[0] = box.x
            card[1] = box.y
            card[2] = box.width
            card[3] = box.height
            cardAt = offset
        }
        return card
    }

    fun miniTextXPx(): Float = miniArtXPx + miniArtWidthProvider() + 12f * dpPx

    fun miniTextWidthPx(): Float = (firstButtonXPx - 10f * dpPx - miniTextXPx()).coerceAtLeast(0f)

    // writes the full size cover box into an existing array so frame loops allocate nothing
    fun fillFullArt(out: FloatArray) {
        val target = targetArt()
        if (target != null) {
            out[0] = target[0]
            out[1] = target[1]
            out[2] = target[2]
            out[3] = target[3]
            return
        }
        val offset = coverOffset()
        if (offset == 0f) {
            out[0] = fullArtXPx
            out[1] = fullArtYPx
            out[2] = fullArtWidthPx
            out[3] = fullArtHeightPx
            return
        }
        val box = coverArtBoxF(boxedStage, fullWidthPx, fullHeightPx, statusTopPx, dpPx, offset, inset = stageInset)
        out[0] = box.x
        out[1] = box.y
        out[2] = box.width
        out[3] = box.height
    }

    fun fullArt(): FloatArray = FloatArray(4).also { fillFullArt(it) }
}

// immutable crop and corner clip shape with structural equality so Compose always refreshes the RenderNode outline when morph bounds or corners change
@androidx.compose.runtime.Immutable
internal data class MorphArtShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val l = if (right > left) left else 0f
        val t = if (bottom > top) top else 0f
        val r = if (right > left) right else size.width
        val b = if (bottom > top) bottom else size.height
        val cr = radiusPx.coerceIn(0f, minOf(r - l, b - t) * 0.5f)
        if (cr <= 0.001f) {
            return androidx.compose.ui.graphics.Outline.Rectangle(androidx.compose.ui.geometry.Rect(l, t, r, b))
        }
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(l, t, r, b, androidx.compose.ui.geometry.CornerRadius(cr, cr))
        )
    }
}

private class ArtShapeCache {
    private var cached = MorphArtShape(0f, 0f, 0f, 0f, 0f)

    fun get(left: Float, top: Float, right: Float, bottom: Float, radiusPx: Float): MorphArtShape {
        val cur = cached
        if (kotlin.math.abs(cur.left - left) < 0.01f &&
            kotlin.math.abs(cur.top - top) < 0.01f &&
            kotlin.math.abs(cur.right - right) < 0.01f &&
            kotlin.math.abs(cur.bottom - bottom) < 0.01f &&
            kotlin.math.abs(cur.radiusPx - radiusPx) < 0.01f
        ) {
            return cur
        }
        return MorphArtShape(left, top, right, bottom, radiusPx).also { cached = it }
    }
}

private enum class MorphElement { ART, PLAY, SKIP, PREVIOUS, TEXT, BACKDROP }

private const val PILL_FADE_END = 0.15f

private val LyricsHeaderCornerRadius = 12.dp

// where the cover lands in lyrics mode, the header must place its hitbox and menu button against these exact values or taps land above the artwork
internal val LyricsHeaderArtSize = 60.dp
internal val LyricsHeaderArtX = 36.dp
internal val LyricsHeaderArtTopFromStatusBar = 28.dp

private val SquaredCoverCornerRadius = 22.dp

// room between two squared cards while they swipe, so one card leaves whole before the next arrives
private val SquaredCardGap = 20.dp

// the full cover grows this much while it plays, and a card shrinks this much while paused
private const val FullPlayingScale = 1.05f
private const val CardPausedScale = 0.94f

private val TurntableDim = Color.Black.copy(alpha = 0.58f)

private fun lerpF(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

// a late-growing cover starts growing once the sheet is this far open
private const val LateGrowFrom = 0.7f

// how far the cover has grown at sheet progress p; a late one keeps its mini size until it's nearly in place
private fun coverGrowth(p: Float, growLate: Boolean): Float =
    if (growLate) smoothstep((p - LateGrowFrom) / (1f - LateGrowFrom)) else p

// how far the cover's middle has travelled; a late one eases out, so it's almost there by the time it grows
private fun coverTravel(p: Float, growLate: Boolean): Float =
    if (growLate) 1f - (1f - p) * (1f - p) else p

private fun discWeight(
    progressProvider: () -> Float,
    lyricsProgressProvider: () -> Float,
): Float {
    // a record is never edge-to-edge, so it shows as its cover grows rather than while the thumbnail is still travelling
    val expanded = ((coverGrowth(progressProvider(), growLate = true) - 0.55f) / 0.30f).coerceIn(0f, 1f)
    val lyrics = ((lyricsProgressProvider() - 0.10f) / 0.40f).coerceIn(0f, 1f)
    return expanded * (1f - lyrics)
}

// writes the cover box at sheet progress p and lyrics progress lp into an existing array
private fun MorphEndpointsPx.fillArtRect(p: Float, hOffset: Float, lp: Float, out: FloatArray, fullness: Float = fullness()) {
    fillFullArt(out)
    val ownArt = targetArt() == null
    if (ownArt && fullness < 1f) {
        val card = cardArt()
        for (i in 0..3) out[i] = lerpF(card[i], out[i], fullness)
    }
    val fullX = out[0]
    val fullY = out[1]
    val fullW = out[2]
    val fullH = out[3]
    val miniW = miniArtWidthProvider()
    // flying into a module's cover it zooms the whole way, the way the sheet rises, instead of growing only at the end
    val late = growLate && ownArt
    // the square card opens like the squared cover does, late, and the shapes between open in between
    val grow = if (late || fullness >= 1f) coverGrowth(p, late) else lerpF(coverGrowth(p, true), p, fullness)
    val travel = if (late || fullness >= 1f) coverTravel(p, late) else lerpF(coverTravel(p, true), p, fullness)
    val artW = lerpF(miniW, fullW, grow)
    val artH = lerpF(miniArtHeightPx, fullH, grow)
    // the middle travels and the size grows round it; with both on p that's the same straight line edge-to-edge always had
    val artX = lerpF(miniArtXPx + miniW / 2f, fullX + fullW / 2f, travel) - artW / 2f + hOffset
    val artY = lerpF(miniArtYPx + miniArtHeightPx / 2f, fullY + fullH / 2f, travel) - artH / 2f
    if (lp <= 0f) {
        out[0] = artX
        out[1] = artY
        out[2] = artW
        out[3] = artH
        return
    }
    val lyricsX = lerpF(miniArtXPx, lyricsArtXPx, p) + hOffset
    val lyricsY = lerpF(miniArtYPx, lyricsArtYPx, p)
    val lyricsW = lerpF(miniW, lyricsArtSizePx, p)
    val lyricsH = lerpF(miniArtHeightPx, lyricsArtSizePx, p)
    out[0] = lerpF(artX, lyricsX, lp)
    out[1] = lerpF(artY, lyricsY, lp)
    out[2] = lerpF(artW, lyricsW, lp)
    out[3] = lerpF(artH, lyricsH, lp)
}

// sizes the mirror once at full height and transforms it on the gpu so cover veil and reflection never relayout mid morph
private fun Modifier.reflectionMorph(
    progressProvider: () -> Float,
    horizontalOffsetProvider: () -> Float,
    endpointsPx: MorphEndpointsPx,
    lyricsProgressProvider: () -> Float,
    magnify: () -> Float,
    baseBox: FloatArray,
    fullBuf: FloatArray,
    artBuf: FloatArray,
): Modifier = this
    .layout { measurable, constraints ->
        endpointsPx.fillFullArt(fullBuf)
        val fullX = fullBuf[0]
        val fullY = fullBuf[1]
        val fullW = fullBuf[2].coerceAtLeast(1f)
        val fullH = fullBuf[3].coerceAtLeast(1f)
        val belowRatio = ((endpointsPx.fullHeightPx - (fullY + fullH)) / fullH).coerceAtLeast(0f)
        val tuck = 2f
        val baseTop = fullY + fullH * 1.025f - tuck
        val baseH = (fullH * (belowRatio - 0.025f) + tuck).coerceAtLeast(1f)
        val placedX = fullX.roundToInt()
        val placedY = baseTop.roundToInt()
        val fixedW = fullW.roundToInt().coerceAtLeast(1)
        val fixedH = baseH.roundToInt().coerceAtLeast(1)
        baseBox[0] = placedX.toFloat()
        baseBox[1] = placedY.toFloat()
        baseBox[2] = fixedW.toFloat()
        baseBox[3] = fixedH.toFloat()
        val placeable = measurable.measure(Constraints.fixed(fixedW, fixedH))
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(placedX, placedY) }
    }
    .graphicsLayer {
        val p = progressProvider()
        val lp = lyricsProgressProvider()
        if (reflectionFade(p, lp) <= 0.001f) {
            alpha = 0f
            return@graphicsLayer
        }
        alpha = 1f
        endpointsPx.fillFullArt(fullBuf)
        val belowRatio = ((endpointsPx.fullHeightPx - (fullBuf[1] + fullBuf[3])) / fullBuf[3].coerceAtLeast(1f)).coerceAtLeast(0f)
        // BottomSheet already translates the sheet horizontally by state.horizontalOffset, and the mirror is always as wide as the full cover's or its sides showed while the cover zoomed out
        endpointsPx.fillArtRect(p, 0f, lp, artBuf, 1f)
        val x = artBuf[0]
        val w = artBuf[2]
        val end = artBuf[1] + artBuf[3] * (1f + belowRatio)
        if (endpointsPx.fullness() < 1f) endpointsPx.fillArtRect(p, 0f, lp, artBuf)
        val s = magnify()
        val tuck = 2f
        val top = artBuf[1] + artBuf[3] * (1f + s) / 2f - tuck
        val height = (end - top).coerceAtLeast(1f)
        transformOrigin = TransformOrigin(0f, 0f)
        translationX = x - baseBox[0]
        translationY = top - baseBox[1]
        scaleX = (w / baseBox[2].coerceAtLeast(1f)).coerceAtLeast(0.001f)
        scaleY = (height / baseBox[3].coerceAtLeast(1f)).coerceAtLeast(0.001f)
    }

// the cover's own box in the middle of the square layer round it: a record is placed by its box's width, and in a square as tall as the cover's region the turntable grew, slid down and took its tablet layout
private fun Modifier.coverBoxSized(fullArt: FloatArray): Modifier = layout { measurable, constraints ->
    val rawW = fullArt[2].roundToInt()
    val rawH = fullArt[3].roundToInt()
    val width = (if (rawW > 0) rawW else constraints.maxWidth).coerceIn(1, constraints.maxWidth.coerceAtLeast(1))
    val height = (if (rawH > 0) rawH else constraints.maxHeight).coerceIn(1, constraints.maxHeight.coerceAtLeast(1))
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((constraints.maxWidth - width) / 2, (constraints.maxHeight - height) / 2)
    }
}

// the mirror under the cover fades in over the last part of an open and out at the start of a close, and leaves quickly as the cover shrinks into a page header
private fun reflectionFade(p: Float, lp: Float): Float =
    smoothstep((p - 0.45f) / 0.5f) * (1f - smoothstep(lp / 0.45f))

@Composable
fun MorphingCover(
    progressProvider: () -> Float,
    horizontalOffsetProvider: () -> Float,
    trackInfo: TrackInfo,
    isPlaying: Boolean,
    playbackState: Int,
    maxWidth: Dp,
    maxHeight: Dp,
    collapsedBound: Dp,
    pureBlack: Boolean,
    glassState: GlassState,
    modifier: Modifier = Modifier,

    lyricsProgressProvider: () -> Float = { 0f },

    forceVideoBackground: Boolean = false,

    coverStyle: PlayerCoverStyle = PlayerCoverStyle.EDGE_TO_EDGE,

    backgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.COVER_GRADIENT,

    editMode: Boolean = false,

    onLongPressCover: (() -> Unit)? = null,

    /** Double tap on the full-size cover, with where it landed in root coordinates (the like heart starts there). */
    onDoubleTapCover: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null,

    // a single tap on the full-size cover: the same sheet a tap on the song's title opens
    onTapCover: (() -> Unit)? = null,

    onArtBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,

    /** The player studio's hold on the art: where it's measured, and the layer that moves it into the editor. */
    studioArtModifier: Modifier = Modifier,
    /** The editor's top bar frosts the cover, so the glass keeps capturing while it's up. */
    glassActiveInEdit: () -> Boolean = { false },
    // another style draws the whole open plyer itself, so only the mini player's thumbnail stays and the flagship's backdrop, canvas, video and clocks don't run
    alternateStyle: Boolean = false,
    // the full video mode: its video keeps playing in the mini player, as the flagship's does
    miniVideo: Boolean = false,
    // how far the controls under the cover were moved in px, its region ends where they start so the cover zooms with them, read while laying out only
    coverOffsetProvider: () -> Float = { 0f },
    // told when a youtube video starts or stops showing on the cover, so the chevron can offer the full video mode
    onVideoShowingChange: (Boolean) -> Unit = {},
    // the new flagship's moving colours, fed from the picture, the video or the animated cover, and the backdrop when it's set to ambient
    ambient: AmbientColors? = null,
    // the new flagship's cover frosts into the backdrop by itself, so nothing is mirrored under it
    frostedCover: Boolean = false,
    // a module player draws its own cover, and the mini player's flies into it once that cover was seen in an open player
    moduleCover: Boolean = false,
    // set when that module's own cover does the flying, this one is then only the closed mini player's
    morph: com.mochyy.mochymusic.ui.player.styles.PlayerMorph? = null,
    // the flagship's play and skips travel out of the mini player's, which hide while they're on their way
    buttonFlight: TransportFlight? = null,
    // whether the edge to edge cover is the full one or a square card right now, null keeps it full
    coverStage: CoverStage? = null,
    // set when a song only gets the full cover while its animated cover plays
    adaptiveCover: Boolean = false,
    // how far the full cover's top was pulled down in the editor
    coverDrop: CoverDrop? = null,
    // skips off-screen mini-player glass blur while the sheet is dismissed below the viewport
    isDismissedProvider: () -> Boolean = { false },
) {
    val playerConnection = LocalPlayerConnection.current
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()

    val isDiscStyle = coverStyle.isDisc && !alternateStyle

    // without blur the seam can't soften the edge to edge cover's bottom, so the cover fades its own bottom edge out instead
    val coverBlur = rememberCoverBlurAvailable()
    // cover frost runs on android 10-11 via fallback gl blur, so gate glassRoot recording on glass blur availability rather than api 31 coverBlur
    val glassBlur = com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable()
    // the new flagship's sharp cover fades out at its bottom into a blurred copy of itself behind it
    val fadeCoverEdge = (!coverBlur || frostedCover) && coverStyle == PlayerCoverStyle.EDGE_TO_EDGE

    // data saver turns video backgrounds and auto-playing videos off; the full video mode still plays when asked for
    val dataSaving = com.mochyy.mochymusic.utils.rememberDataSaverActive()
    val playVideoPref = rememberPreference(PlayVideoBackgroundKey, defaultValue = false).value && !dataSaving
    val disableVideoAutoplay = rememberPreference(DisableVideoAutoplayKey, defaultValue = false).value || dataSaving
    val currentMetadata by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    // a track that is a video itself plays that video here on its own, sogns only get one when the video background setting asks
    val songIsVideo = currentMetadata?.id == trackInfo.mediaId && currentMetadata?.isVideoSong == true
    val trackIsVideo = !disableVideoAutoplay && songIsVideo
    val playVideoBackground = if (alternateStyle) miniVideo else forceVideoBackground || playVideoPref || trackIsVideo
    // a video track's audio is that very video so it lines up with no search, and the full video mode plays its own even with autoplay off
    val videoInfo = rememberSongVideo(
        mediaId = trackInfo.mediaId,
        title = trackInfo.title,
        artist = trackInfo.artist,
        isVideoSong = if (miniVideo || forceVideoBackground) songIsVideo else trackIsVideo,
        enabled = playVideoBackground,
    )
    // keep mount state as a state object so crossing 2 percent never recomposes morphing cover
    val videoCoverMountedState = remember(alternateStyle) {
        derivedStateOf { !alternateStyle && progressProvider() > 0.02f }
    }

    val isVideoActive = !isDiscStyle && playVideoBackground && videoInfo != null
    val ambientBackdrop = ambient != null && !alternateStyle && backgroundStyle == PlayerBackgroundStyle.AMBIENT
    val mirrorsOff = ambientBackdrop && !frostedCover
    val feedsAmbient = ambient != null && !alternateStyle
    if (feedsAmbient && ambient != null) {
        FollowPicture(ambient, trackInfo.thumbnailUrl, animateWhenVisible = { progressProvider() > 0.001f })
        LaunchedEffect(isVideoActive) { if (!isVideoActive) ambient.endLive() }
    }
    val currentOnVideoShowing by androidx.compose.runtime.rememberUpdatedState(onVideoShowingChange)
    LaunchedEffect(isVideoActive) { currentOnVideoShowing(isVideoActive) }
    // where the pill sits across the screen: the phone's full width, or the wide bar's left part
    val pillFrame = com.mochyy.mochymusic.ui.component.LocalMiniPillFrame.current
    // the wide bar's pill shrinks on a short screen, and the mini player's cover and buttons with it
    val miniScale = pillFrame.height / com.mochyy.mochymusic.constants.MiniPlayerHeight

    val endpoints = remember(maxWidth, maxHeight, statusBarTop, coverStyle, pillFrame) {
        val miniHeight = pillFrame.height
        val miniArtHeight = 48.dp * miniScale
        // 8dp in from the pill's edge like its top and bottom, so the cover lines up with the nav bar's frist tab highlight
        val miniArtX = pillFrame.start + pillFrame.lead + 8.dp
        val miniArtY = (miniHeight - miniArtHeight) / 2

        val miniPlaySize = 36.dp * miniScale
        val miniSkipSize = 36.dp * miniScale
        val miniSkipX = maxWidth - pillFrame.end - 12.dp - miniSkipSize
        val miniSkipY = (miniHeight - miniSkipSize) / 2
        val miniPlayX = miniSkipX - 8.dp - miniPlaySize
        val miniPlayY = (miniHeight - miniPlaySize) / 2
        val miniPrevX = miniPlayX - 8.dp - miniSkipSize
        val firstButtonX = if (pillFrame.withPrevious) miniPrevX else miniPlayX

        val artBox = coverArtBox(coverStyle, maxWidth, maxHeight, statusBarTop)

        MorphEndpoints(
            miniArtHeight = miniArtHeight,
            miniArtX = miniArtX,
            miniArtY = miniArtY,
            miniPlayX = miniPlayX,
            miniPlayY = miniPlayY,
            miniSkipX = miniSkipX,
            miniSkipY = miniSkipY,
            miniPrevX = miniPrevX,
            firstButtonX = firstButtonX,

            lyricsArtSize = LyricsHeaderArtSize,
            lyricsArtX = LyricsHeaderArtX,
            lyricsArtY = statusBarTop + LyricsHeaderArtTopFromStatusBar,
            fullTextX = 24.dp,
            fullTextY = maxHeight * 0.63f + 24.dp,
            fullTextWidth = (maxWidth - 48.dp).coerceAtLeast(0.dp),
            fullWidth = maxWidth,
            fullArtWidth = artBox.width,
            fullArtHeight = artBox.height,
            fullArtX = artBox.x,
            fullArtY = artBox.y,
            fullPlayX = (maxWidth / 2) - 18.dp,
            fullPlayY = maxHeight - 200.dp,
            miniHeight = miniHeight,
            fullHeight = maxHeight,
        )
    }

    val carousel = LocalSongCarousel.current
    // only the edge to edge cover changes shape, every other one is always all there
    val stage = coverStage?.takeIf { coverStyle == PlayerCoverStyle.EDGE_TO_EDGE && !alternateStyle }
    val fullness: () -> Float = remember(stage, carousel) { if (stage == null) ({ 1f }) else ({ stage.fullness(carousel) }) }
    // the share of the full cover's soft edge, mirror and melt that shows at that shape
    val edges: () -> Float = remember(stage, fullness) { if (stage == null) ({ 1f }) else ({ stage.edges(fullness()) }) }
    val foot: () -> Float = remember(stage, fullness) { if (stage == null) ({ 1f }) else ({ stage.foot(fullness()) }) }

    val currentCoverOffset by androidx.compose.runtime.rememberUpdatedState(coverOffsetProvider)
    val endpointsPx = remember(endpoints, density, moduleCover, fullness) {
        with(density) {
            MorphEndpointsPx(
                // the collapsed mini player doesn't play the video any more, so a video song keeps the same square squircle cover as any other
                miniArtWidthProvider = endpoints.miniArtHeight.toPx().let { side -> { side } },
                miniArtHeightPx = endpoints.miniArtHeight.toPx(),
                miniArtXPx = endpoints.miniArtX.toPx(),
                miniArtYPx = endpoints.miniArtY.toPx(),
                miniPlayXPx = endpoints.miniPlayX.toPx(),
                miniPlayYPx = endpoints.miniPlayY.toPx(),
                miniSkipXPx = endpoints.miniSkipX.toPx(),
                miniSkipYPx = endpoints.miniSkipY.toPx(),
                miniPrevXPx = endpoints.miniPrevX.toPx(),
                firstButtonXPx = endpoints.firstButtonX.toPx(),
                lyricsArtSizePx = endpoints.lyricsArtSize.toPx(),
                lyricsArtXPx = endpoints.lyricsArtX.toPx(),
                lyricsArtYPx = endpoints.lyricsArtY.toPx(),
                fullTextXPx = endpoints.fullTextX.toPx(),
                fullTextYPx = endpoints.fullTextY.toPx(),
                fullTextWidthPx = endpoints.fullTextWidth.toPx(),
                fullWidthPx = endpoints.fullWidth.toPx(),
                fullArtWidthPx = endpoints.fullArtWidth.toPx(),
                fullArtHeightPx = endpoints.fullArtHeight.toPx(),
                fullArtXPx = endpoints.fullArtX.toPx(),
                fullArtYPx = endpoints.fullArtY.toPx(),
                fullPlayXPx = endpoints.fullPlayX.toPx(),
                fullPlayYPx = endpoints.fullPlayY.toPx(),
                miniHeightPx = endpoints.miniHeight.toPx(),
                fullHeightPx = endpoints.fullHeight.toPx(),
                boxedStage = coverStyle.usesBoxedStage,
                stageInset = coverStyle.stageInset,
                growLate = coverStyle != PlayerCoverStyle.EDGE_TO_EDGE,
                statusTopPx = statusBarTop.toPx(),
                dpPx = density.density,
                coverOffset = { currentCoverOffset() },
                targetArt = if (moduleCover) ({ com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.rect }) else ({ null }),
                fullness = fullness,
            )
        }
    }
    val pull = coverDrop?.takeIf { stage != null }
    // the pull as the cover has it on the sheet: it comes with the last part of an open, and the mini player's and a page's thumbnail have none
    val dropOnSheet: () -> Float = remember(pull, progressProvider, lyricsProgressProvider, fullness) {
        if (pull == null) ({ 0f }) else ({
            val drop = pull.now()
            if (drop <= 0f) 0f else {
                val open = ((progressProvider() - 0.5f) / 0.45f).coerceIn(0f, 1f)
                drop * open * (1f - lyricsProgressProvider()).coerceIn(0f, 1f) * fullness()
            }
        })
    }
    if (morph != null) {
        val miniCorner = with(density) { ThumbnailCornerRadius.toPx() }
        androidx.compose.runtime.SideEffect {
            morph.coverLeavesFrom(endpointsPx.miniArtXPx, endpointsPx.miniArtYPx, endpointsPx.miniArtWidthProvider(), endpointsPx.miniArtHeightPx, miniCorner)
        }
    }

    val miniPlaySize = 36.dp * miniScale

    // hold threshold states without delegating at root so mid-spring crossings never recompose morphing cover
    val longPressEnabledState = remember {
        derivedStateOf { progressProvider() > 0.9f && lyricsProgressProvider() < 0.1f }
    }
    val currentOnLongPress by androidx.compose.runtime.rememberUpdatedState(onLongPressCover)
    val currentOnDoubleTap by androidx.compose.runtime.rememberUpdatedState(onDoubleTapCover)
    val currentOnTap by androidx.compose.runtime.rememberUpdatedState(onTapCover)
    val artCoordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }

    val discSpinActiveState = remember(editMode) {
        derivedStateOf { !editMode && progressProvider() > 0.9f && lyricsProgressProvider() < 0.6f }
    }

    val currentCarousel by androidx.compose.runtime.rememberUpdatedState(carousel)
    val coverSwipeEnabledState = remember(editMode) {
        derivedStateOf { !editMode && progressProvider() > 0.98f && lyricsProgressProvider() < 0.02f }
    }
    val currentPlayerConnection by androidx.compose.runtime.rememberUpdatedState(playerConnection)
    val swipesDisc by androidx.compose.runtime.rememberUpdatedState(isDiscStyle)
    val currentStage by androidx.compose.runtime.rememberUpdatedState(stage)
    val currentCoverStyle by androidx.compose.runtime.rememberUpdatedState(coverStyle)

    // the backdrop draws its own shared warp, this only tells it whether the warp can run here
    val warpShader = rememberWarpShader()

    val warpTimeState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // started and stopped from a flow, read as derived state in composition its flip recomposed all of this in the frist frames of every open, and the new flagship hides the backdrop under its cover
    val backdropHidden = frostedCover && coverBlur && coverStyle == PlayerCoverStyle.EDGE_TO_EDGE
    val appObscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    LaunchedEffect(editMode, alternateStyle, backdropHidden, fullness) {
        snapshotFlow {
            !alternateStyle && !editMode && !appObscured.value && progressProvider() > 0.02f && lyricsProgressProvider() < 0.6f &&
                !(backdropHidden && progressProvider() >= 0.999f && lyricsProgressProvider() <= 0.001f && fullness() >= 1f)
        }
            .collectLatest { active ->
                if (!active) return@collectLatest
                // it carries on from where it stopped, so pausing it never makes the backdrop jump when it shows again
                var last = 0L
                // paced to the backdrops' 30 hz step so 120 hz displays aren't woken four times per actual draw
                while (true) {
                    androidx.compose.animation.core.withInfiniteAnimationFrameNanos { frameTimeNanos ->
                        if (last != 0L) {
                            val seconds = (frameTimeNanos - last) / 1_000_000_000f
                            warpTimeState.floatValue = (warpTimeState.floatValue + seconds.coerceAtMost(0.1f)).mod(100f)
                        }
                        last = frameTimeNanos
                    }
                    kotlinx.coroutines.delay(30L)
                }
            }
    }


    val videoGlassState = remember(trackInfo.mediaId) { GlassState() }

    // the playing song's video or animated cover is up over its picture; once it has faded in the picture under it stops drawing
    var liveVideoShown by remember(trackInfo.mediaId) { mutableStateOf(false) }
    var liveCanvasShown by remember(trackInfo.mediaId) { mutableStateOf(false) }
    // each song's own, or the next song counted as covered for the frame before it was asked again
    var liveCovered by remember(trackInfo.mediaId) { mutableStateOf(false) }
    LaunchedEffect(trackInfo.mediaId, liveVideoShown || liveCanvasShown) {
        val shown = liveVideoShown || liveCanvasShown
        if (shown) kotlinx.coroutines.delay(LiveCoverFadeInMs)
        liveCovered = shown
    }
    if (stage != null) {
        CoverStageDriver(
            stage = stage,
            carousel = carousel,
            mediaId = trackInfo.mediaId,
            alwaysFull = !adaptiveCover,
            live = liveCovered,
            expected = isVideoActive,
            open = { progressProvider() > 0.9f },
        )
    }
    // a youtube video fills the cover whatever the pull, and an older phone's clip can't be drawn twice
    val pullCovered = liveVideoShown || (liveCanvasShown && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S)
    if (pull != null) LaunchedEffect(pull, pullCovered) { pull.covered = pullCovered }
    val currentThumbnail by androidx.compose.runtime.rememberUpdatedState(trackInfo.thumbnailUrl)
    // read while drawing: the moment the player starts closing, a page opens or the row moves, the picture is back
    val pictureHidden = { url: String? ->
        liveCovered && url == currentThumbnail && !editMode && progressProvider() >= 0.999f &&
            lyricsProgressProvider() <= 0.001f && kotlin.math.abs(carousel?.playingOffset ?: 0f) < 0.001f
    }
    // the row put back on its song whenever the player comes to rest open or minimized (and any stuck drag cancelled mid-flight), so a moving cover never sits a sliver aside
    LaunchedEffect(carousel) {
        snapshotFlow {
            val p = progressProvider()
            val dragging = carousel?.dragging == true
            Triple(coverSwipeEnabledState.value || p <= 0.001f, p in 0.02f..0.98f, dragging)
        }.collect { (atRest, midFlight, dragging) ->
            when {
                midFlight && dragging -> carousel?.cancelDrag()
                atRest && !dragging -> carousel?.ensureSettled()
            }
        }
    }

    // the playing canvas mirrored into the backdrop under the edge-to-edge cover, like the youtube video is
    val canvasMirror = remember { CanvasMirror() }
    LaunchedEffect(trackInfo.mediaId) { canvasMirror.ready = false }
    val canvasMirrorWanted = coverBlur && coverStyle == PlayerCoverStyle.EDGE_TO_EDGE && !alternateStyle && !mirrorsOff
    val canvasMirrorOn = animateFloatAsState(
        targetValue = if (canvasMirrorWanted && canvasMirror.ready && !isVideoActive) 1f else 0f,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "canvasMirror",
    )
    // it leaves with the canvas as the sheet closes, so the picture and its own mirror take over together
    val canvasMirrorAlpha = remember(canvasMirrorOn, edges) { { canvasMirrorOn.value * canvasSheetFade(progressProvider()) * foot() } }

    // a change in capture visibility matters here, the sheet's changing position does not
    val captureActive = androidx.compose.runtime.rememberUpdatedState {
        !alternateStyle && !appObscured.value && progressProvider() > 0.001f && (
            (editMode && glassActiveInEdit()) ||
                (!editMode && coverStyle == PlayerCoverStyle.EDGE_TO_EDGE && glassBlur && lyricsProgressProvider() < 1f && edges() > 0f)
            )
    }
    val captureVisible = remember { derivedStateOf { captureActive.value() } }
    Box(
        modifier = modifier.glassRoot(glassState, isActive = { captureVisible.value })
    ) {

        SheetPillGlass(
            progressProvider = progressProvider,
            endpointsPx = endpointsPx,
            pureBlack = pureBlack,
            glassBlur = glassBlur,
            isDismissedProvider = isDismissedProvider,
        )
        com.mochyy.mochymusic.ui.component.LocalPillLamp.current?.let { Spacer(Modifier.fillMaxWidth().height(pillFrame.height).litBy(it)) }

        // a look's own mini player draws in the pill in place of mochy's words and buttons; the cover stays mochy's, so it still grows into the player
        val moduleMini = com.mochyy.mochymusic.modules.skin.ActiveSkin.mini?.takeIf { !pillFrame.merged }?.on(pillFrame.place)
        if (moduleMini != null) {
            val miniTextStartDp = with(density) { endpointsPx.miniTextXPx().toDp() }
            com.mochyy.mochymusic.ui.player.styles.ModuleMiniPlayer(
                mini = moduleMini,
                carousel = carousel,
                progress = progressProvider,
                space = com.mochyy.mochymusic.ui.player.styles.MiniPillSpace(pillFrame.start, pillFrame.end, pillFrame.height, miniTextStartDp, pillFrame.lead),
            )
        }

        val isEdgeToEdge = coverStyle == PlayerCoverStyle.EDGE_TO_EDGE
        // a record player stays put when paused: the record stops, the arm says where it is
        val targetPauseScale = when {
            coverStyle == PlayerCoverStyle.TURNTABLE -> 1.0f
            isPlaying -> if (isEdgeToEdge) FullPlayingScale else 1.0f
            else -> if (isEdgeToEdge) 1.0f else CardPausedScale
        }
        // hold as state objects so toggling play or pause never recomposes the morphing cover tree
        val animatedPauseScaleState = animateFloatAsState(
            targetValue = targetPauseScale,
            animationSpec = tween(400, easing = FastOutSlowInEasing),
            label = "pauseScale"
        )
        // the moving cover's blurred copy and mirror are drawn behind it zoomed the same, so they meet the sharp one exactly
        val coverMagnify: () -> Float = remember(animatedPauseScaleState, fullness) {
            {
                val now = animatedPauseScaleState.value
                val full = fullness()
                // a square card shrinks a little when paused where the full cover grows a little when playing
                if (full >= 1f) now else lerpF(CardPausedScale + (now - 1f) / (FullPlayingScale - 1f) * (1f - CardPausedScale), now, full)
            }
        }
        val backdropRectScratch = remember { FloatArray(4) }

        SheetBackdrop(
            progressProvider = progressProvider,
            endpointsPx = endpointsPx,
            trackInfo = trackInfo,
            alternateStyle = alternateStyle,
            backgroundStyle = backgroundStyle,
            coverStyle = coverStyle,
            pureBlack = pureBlack,
            // the video's backdrop is its reflection under a full width video, so only the edge to edge cover has one, the others faded the colours out for a bare grey surface
            playVideoBackground = playVideoBackground && !alternateStyle && coverStyle == PlayerCoverStyle.EDGE_TO_EDGE && !mirrorsOff,
            ambient = if (ambientBackdrop) ambient else null,
            // the new flagship's cover fades into its moving cover's blurred copy, drawn here with its mirror in one pass
            uprightCopy = frostedCover && isEdgeToEdge && coverBlur,
            magnify = coverMagnify,
            coverRect = {
                endpointsPx.fillArtRect(progressProvider(), 0f, lyricsProgressProvider(), backdropRectScratch)
                backdropRectScratch
            },
            drop = dropOnSheet,
            edges = foot,
            videoInfo = videoInfo,
            videoGlassState = videoGlassState,
            canvasGlassState = canvasMirror.glass,
            canvasMirrorAlpha = canvasMirrorAlpha,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            warpShader = warpShader,
            warpTimeState = warpTimeState,
            lyricsProgressProvider = lyricsProgressProvider,
        )

        // single-slot cache returns the same immutable shape at rest and a fresh instance whenever bounds or corners change
        val shapeCache = remember { ArtShapeCache() }
        val shapeScratch = remember { FloatArray(4) }
        val artShapeFor: (Float) -> MorphArtShape = remember(
            endpointsPx,
            coverStyle,
            moduleCover,
            density,
            progressProvider,
            lyricsProgressProvider,
            fullness,
        ) {
            { rawSide ->
                val side = rawSide.coerceAtLeast(1f)
                val p = progressProvider()
                val lp = lyricsProgressProvider()
                endpointsPx.fillArtRect(p, 0f, lp, shapeScratch)
                val artW = shapeScratch[2]
                val artH = shapeScratch[3]
                val uScale = maxOf(artW / side, artH / side).coerceAtLeast(0.001f)
                val intoModule = moduleCover && com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.rect != null
                val expandedRadius = when {
                    intoModule -> com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.corner
                    coverStyle == PlayerCoverStyle.SQUARED -> SquaredCoverCornerRadius
                    else -> 0.dp
                }
                val grown = coverGrowth(p, endpointsPx.growLate && !intoModule)
                // a cover that ends up square loses its corners early, while its edges are still melted away, or they and the sheet's own corners get cut out on the cpu every frame
                val base = lerp(ThumbnailCornerRadius, expandedRadius, if (expandedRadius == 0.dp) (grown / SquareCornersBy).coerceAtMost(1f) else grown)
                val full = fullness()
                val corner = if (full >= 1f) base else lerp(lerp(ThumbnailCornerRadius, SquaredCoverCornerRadius, coverGrowth(p, true)), base, full)
                val radiusPx = with(density) { lerp(corner, LyricsHeaderCornerRadius, lp).toPx() }
                val localW = (artW / uScale).coerceAtMost(side)
                val localH = (artH / uScale).coerceAtMost(side)
                val left = (side - localW) * 0.5f
                val top = (side - localH) * 0.5f
                shapeCache.get(left, top, left + localW, top + localH, radiusPx / uScale)
            }
        }
        val dynamicPageWidth: (Float) -> Float = remember(artShapeFor) {
            { side ->
                val s = artShapeFor(side)
                (s.right - s.left).takeIf { it > 0f } ?: side
            }
        }
        // how much the cover's fixed square layer is scaled to be the size it is now
        val layerScale: (Float) -> Float = remember(endpointsPx, progressProvider, lyricsProgressProvider) {
            val rect = FloatArray(4)
            val scale: (Float) -> Float = { side ->
                endpointsPx.fillArtRect(progressProvider(), 0f, lyricsProgressProvider(), rect)
                (maxOf(rect[2], rect[3]) / side.coerceAtLeast(1f)).coerceAtLeast(0.001f)
            }
            scale
        }
        // the room between two songs' cards in that layer's px, none left once they're full covers
        val cardGap: (Float) -> Float = remember(coverStyle, stage, layerScale, density) {
            val gapPx = with(density) { SquaredCardGap.toPx() }
            when {
                stage != null -> ({ side -> gapPx * (1f - fullness()) / layerScale(side) })
                coverStyle == PlayerCoverStyle.SQUARED && !alternateStyle -> ({ _ -> gapPx })
                else -> ({ _ -> 0f })
            }
        }
        val dropInLayer: (Float) -> Float = remember(dropOnSheet, layerScale) {
            { side ->
                val drop = dropOnSheet()
                if (drop <= 0f) 0f else drop / layerScale(side)
            }
        }
        val currentEndpointsPx by androidx.compose.runtime.rememberUpdatedState(endpointsPx)
        val currentLayerScale by androidx.compose.runtime.rememberUpdatedState(layerScale)
        val currentCardGap by androidx.compose.runtime.rememberUpdatedState(cardGap)
        val currentPageWidth by androidx.compose.runtime.rememberUpdatedState(dynamicPageWidth)
        val currentMagnify by androidx.compose.runtime.rememberUpdatedState(coverMagnify)
        val pauseFilter = remember { SaturationFilterCache() }
        val targetPauseSaturation = if (isPlaying) 1.0f else 0.80f
        val animatedPauseSaturationState = animateFloatAsState(
            targetValue = targetPauseSaturation,
            animationSpec = tween(400, easing = FastOutSlowInEasing),
            label = "pauseSaturation"
        )
        // the squared cover swipes as whole cards: each song's picture and canvas is a rounded card that slides out frame and all
        val squaredCards = coverStyle == PlayerCoverStyle.SQUARED && !alternateStyle
        // a full cover on its way to or from a square card is a card too, it leaves the frame whole when swiped
        val isCard: () -> Boolean = remember(squaredCards, fullness) { { squaredCards || fullness() < 1f } }
        val greysItself = squaredCards || stage != null
        val cardGreyFilter = remember(pauseFilter, animatedPauseSaturationState, isCard) {
            Modifier.graphicsLayer {
                val sat = animatedPauseSaturationState.value
                colorFilter = if (sat < 0.999f && isCard()) pauseFilter.forSaturation(sat) else null
            }
        }
        // how far past the frame the cards still show while the row moves, so the soft bottom edge doesn't cut them off at it
        val cardSpread: (Float) -> Float = remember(stage, carousel, isCard, dynamicPageWidth, cardGap) {
            { side -> if (stage != null && isCard() && (carousel?.away ?: 0f) > 0.0005f) dynamicPageWidth(side) + cardGap(side) else 0f }
        }
        val melting: () -> Boolean = remember(stage, fullness, progressProvider, lyricsProgressProvider) {
            { coverInFlight(progressProvider(), lyricsProgressProvider()) || fullness() < 1f }
        }

        // the cover mirrored under itself, blurred and fading into the moving backdrop, and without blur the cover fades its own bottom so a mirror right under it left a hard line
        if (isEdgeToEdge && coverBlur && !alternateStyle && trackInfo.thumbnailUrl != null) {
            // a video plays over the cover with a reflection of its own, and the editor lifts the cover away
            val reflectionKept = animateFloatAsState(
                targetValue = if (isVideoActive || editMode) 0f else 1f,
                animationSpec = tween(650, easing = FastOutSlowInEasing),
                label = "reflectionKept",
            )
            val reflBase = remember { FloatArray(4) }
            val reflFull = remember { FloatArray(4) }
            val reflArt = remember { FloatArray(4) }
            val reflCoverFull = remember { FloatArray(4) }
            Box(
                modifier = Modifier.reflectionMorph(
                    progressProvider = progressProvider,
                    horizontalOffsetProvider = horizontalOffsetProvider,
                    endpointsPx = endpointsPx,
                    lyricsProgressProvider = lyricsProgressProvider,
                    magnify = coverMagnify,
                    baseBox = reflBase,
                    fullBuf = reflFull,
                    artBuf = reflArt,
                )
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = trackInfo.thumbnailUrl,
                    modifier = Modifier.fillMaxSize(),
                ) { url, pictureModifier ->
                    CoverReflection(
                        url = url,
                        coverHeight = {
                            endpointsPx.fillFullArt(reflCoverFull)
                            reflCoverFull[3]
                        },
                        magnify = coverMagnify,
                        // a playing canvas has its own moving mirror in the backdrop, the still picture's would sit on top of it
                        alpha = { reflectionFade(progressProvider(), lyricsProgressProvider()) * reflectionKept.value * foot() * (1f - canvasMirrorAlpha()) },
                        steady = frostedCover,
                        drop = dropOnSheet,
                        modifier = pictureModifier,
                    )
                }
            }
        }

        // behind another style the cover is only the mini player's thumbnail faded out by 40% open, kept composed above that at alpha 0 because building it at 42% was a heavy frame mid close
        if (trackInfo.thumbnailUrl != null || isDiscStyle) {
            val fullArtBuf = remember { FloatArray(4) }
            val artRectBuf = remember { FloatArray(4) }
            val placedCenter = remember { FloatArray(2) }
            val rowCoordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
            // outer anchor stays at the expanded cover frame so studio measurements never fire during open or close
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        endpointsPx.fillFullArt(fullArtBuf)
                        val px = fullArtBuf[0].roundToInt()
                        val py = fullArtBuf[1].roundToInt()
                        val pw = fullArtBuf[2].roundToInt().coerceAtLeast(1)
                        val ph = fullArtBuf[3].roundToInt().coerceAtLeast(1)
                        val side = maxOf(pw, ph)
                        // compute center here so moving (px, py) at constant (pw, ph) never leaves placedCenter stale
                        placedCenter[0] = px + (pw - side) / 2 + side * 0.5f
                        placedCenter[1] = py + (ph - side) / 2 + side * 0.5f
                        val placeable = measurable.measure(Constraints.fixed(pw, ph))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(px, py)
                        }
                    }
                    .then(studioArtModifier)
                    .then(
                        if (onArtBoundsChanged != null) {
                            Modifier.onGloballyPositioned { onArtBoundsChanged(it.boundsInRoot()) }
                        } else Modifier
                    )
            ) {
            // fixed square layer morphed smoothly on the gpu so zero relayout or pixel snapping jitter happens mid spring
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val side = maxOf(constraints.maxWidth, constraints.maxHeight).coerceAtLeast(1)
                        val offX = (constraints.maxWidth - side) / 2
                        val offY = (constraints.maxHeight - side) / 2
                        val placeable = measurable.measure(Constraints.fixed(side, side))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(offX, offY)
                        }
                    }
                    .graphicsLayer {
                        val p = progressProvider()
                        val lp = lyricsProgressProvider()
                        // BottomSheet already translates the sheet horizontally by state.horizontalOffset
                        endpointsPx.fillArtRect(p, 0f, lp, artRectBuf)
                        val artX = artRectBuf[0]
                        val artY = artRectBuf[1]
                        val artW = artRectBuf[2]
                        val artH = artRectBuf[3]

                        // flying into a module's own cover it stays whole until that cover takes over, otherwise it fades out by 40% open
                        val intoModule = moduleCover && com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.rect != null
                        if (alternateStyle) {
                            alpha = if (morph?.takes(com.mochyy.mochymusic.ui.player.styles.PlayerMorph.CoverKey) == true) 0f else if (intoModule) 1f - com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.handoff(p) else (1f - p / 0.4f).coerceIn(0f, 1f)
                        }

                        val side = size.width.coerceAtLeast(1f)
                        val uScale = maxOf(artW / side, artH / side).coerceAtLeast(0.001f)
                        val pauseScale = if (intoModule) 1f else coverMagnify()
                        val totalScale = uScale * pauseScale

                        transformOrigin = TransformOrigin.Center
                        translationX = (artX + artW * 0.5f) - placedCenter[0]
                        translationY = (artY + artH * 0.5f) - placedCenter[1]
                        scaleX = totalScale
                        scaleY = totalScale

                        // the moving fade mask already applies the pause filter on both the sheet and lyrics flights
                        val settled = !coverInFlight(p, lp)
                        val clipped = !isDiscStyle ||
                            discWeight(progressProvider, lyricsProgressProvider) < 0.5f
                        val sat = animatedPauseSaturationState.value
                        // squared cards clip and grey themselves, a clip or filter here would cut them off at the frame mid-swipe
                        colorFilter = if (settled && clipped && !isCard() && sat < 0.999f) {
                            pauseFilter.forSaturation(sat)
                        } else {
                            null
                        }

                        // a squared card only leaves its frame on the full-size cover, as the mini player's or the lyrics header's thumbnail it stays inside
                        val cardsLeaveFrame = p > 0.98f && lp < 0.02f && isCard()
                        clip = clipped && !cardsLeaveFrame
                        shape = artShapeFor(side)
                    }
                    .onPlaced { rowCoordinates[0] = it }
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        // A flick faster than this skips however short it was.
                        val flingPx = 500.dp.toPx()
                        val slop = viewConfiguration.touchSlop

                        // read on the way down so a sideways swipe is the cover's before the sheet can take a slanted one, up and down is left to the sheet, and the mini player's swipe belongs to the sheet too
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (!coverSwipeEnabledState.value || currentCoverStyle == PlayerCoverStyle.TURNTABLE) return@awaitEachGesture
                            val row = currentCarousel ?: return@awaitEachGesture
                            // a gliding row stops under the finger, like any scrolling picture
                            row.hold()
                            velocityTracker.resetTracking()
                            velocityTracker.addPointerInputChange(down)

                            val player = currentPlayerConnection?.player
                            var total = Offset.Zero
                            var swiping = false
                            var lifted = false
                            var travelled = 0f
                            var spacing = 1f
                            // a cover changing shape scales the layer under the finger, so its travel is measured on the screen
                            val onScreen = currentStage != null
                            var scale = 1f
                            fun across(change: androidx.compose.ui.input.pointer.PointerInputChange): Float =
                                rowCoordinates[0]?.takeIf { onScreen && it.isAttached }?.localToRoot(change.position)?.x ?: change.position.x
                            var lastX = across(down)
                            var hasPrevious = false
                            var hasNext = false
                            try {
                                while (true) {
                                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                        .firstOrNull { it.id == down.id } ?: break
                                    if (change.changedToUpIgnoreConsumed()) {
                                        if (swiping) velocityTracker.addPointerInputChange(change)
                                        lifted = true
                                        break
                                    }
                                    if (!swiping) {
                                        if (change.isConsumed) break
                                        total += change.positionChange()
                                        val distance = total.getDistance()
                                        if (distance < slop) continue
                                        if (kotlin.math.abs(total.x) <= kotlin.math.abs(total.y)) break
                                        swiping = true
                                        // how far the finger goes for one sogn, a record's spacing in the row or the cover's own width
                                        spacing = if (swipesDisc) {
                                            // the record is laid out in the cover's own box, not the square layer round it
                                            com.mochyy.mochymusic.ui.player.customize.discSpacingPx(
                                                currentCoverStyle,
                                                androidx.compose.ui.geometry.Size(fullArtBuf[2], fullArtBuf[3]),
                                            )
                                        } else if (currentCoverStyle == PlayerCoverStyle.SQUARED) {
                                            // a card travels its width plus the gap, so the finger has to too to stay 1:1
                                            size.width.toFloat() + SquaredCardGap.toPx()
                                        } else if (onScreen) {
                                            val side = size.width.toFloat()
                                            scale = currentLayerScale(side) * currentMagnify()
                                            ((currentPageWidth(side) + currentCardGap(side)) * scale).coerceAtLeast(1f)
                                        } else {
                                            currentEndpointsPx.fullArtWidthPx.coerceAtLeast(1f)
                                        }
                                        hasPrevious = player?.hasPreviousMediaItem() == true
                                        hasNext = player?.hasNextMediaItem() == true
                                        row.startDrag()
                                        // only the travel past the slop moves the row, so it starts where it was instead of hopping
                                        travelled = total.x * (1f - slop / distance) * scale
                                    } else {
                                        travelled += across(change) - lastX
                                    }
                                    lastX = across(change)
                                    velocityTracker.addPointerInputChange(change)
                                    row.dragTo(travelled, spacing, hasPrevious, hasNext)
                                    change.consume()
                                }
                            } finally {
                                when {
                                    swiping && lifted -> row.release(travelled, velocityTracker.calculateVelocity().x * scale, spacing, flingPx, player)
                                    swiping -> row.cancelDrag()
                                    // a touch that never became a swipe: anything it caught settles on its song again
                                    else -> row.letGo()
                                }
                            }
                        }
                    }
            ) {

                // isolate mount check inside its own scope so frame 1 of opening never recomposes morphing cover
                if (frostedCover && isEdgeToEdge && coverBlur) {
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                        val mountBlurredUnder by remember { derivedStateOf { progressProvider() > 0.001f } }
                        val showBlurredUnder = remember { derivedStateOf { progressProvider() > 0.48f } }
                        if (mountBlurredUnder) Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = if (showBlurredUnder.value && edges() > 0f) 1f else 0f }
                                .coverMorphFade(
                                    sides = {
                                        coverMorphSideFade(progressProvider()) * edges() * (1f - lyricsProgressProvider()).coerceIn(0f, 1f)
                                    },
                                    bottom = null,
                                    inFlight = melting,
                                    saturation = { if (!isCard()) animatedPauseSaturationState.value else 1f },
                                    boundsProvider = artShapeFor,
                                    spread = cardSpread,
                                )
                        ) {
                            CarouselPictures(
                                carousel = carousel,
                                fallbackUrl = trackInfo.thumbnailUrl,
                                modifier = Modifier.fillMaxSize(),
                                parallaxShare = fullness,
                                cardGap = cardGap,
                                pageWidth = if (!endpointsPx.boxedStage) dynamicPageWidth else null,
                                pageClipShape = if (!endpointsPx.boxedStage) artShapeFor else null,
                            ) { url, pictureModifier ->
                                val shown = pictureModifier.then(if (stage != null) cardGreyFilter else Modifier)
                                    .graphicsLayer { if (pictureHidden(url)) alpha = 0f }
                                if (pull == null) {
                                    BlurredCoverPicture(url = url, modifier = shown)
                                } else if (url != null) {
                                    DroppedPicture(model = rememberBlurredCoverRequest(url), drop = dropInLayer, box = artShapeFor, modifier = shown)
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isDiscStyle) {
                                Modifier.graphicsLayer {
                                    alpha = 1f - discWeight(progressProvider, lyricsProgressProvider)
                                }
                            } else Modifier
                        )
                        .coverMorphFade(
                            // the sides dissolve into the backdrop while the cover flies between mini and full player, none at either end and not into the lyrics header, and the squared card flies whole since melting looked broken
                            sides = if (coverStyle == PlayerCoverStyle.SQUARED) NoCoverFade else {
                                {
                                    coverMorphSideFade(progressProvider()) * edges() *
                                        (1f - lyricsProgressProvider()).coerceIn(0f, 1f)
                                }
                            },
                            bottom = if (fadeCoverEdge) {
                                {
                                    // only on the full size cover, never the mini player's or the lyrics header's thumbnail
                                    val open = ((progressProvider() - 0.5f) / 0.45f).coerceIn(0f, 1f)
                                    open * foot() * (1f - lyricsProgressProvider()).coerceIn(0f, 1f)
                                }
                            } else null,
                            bottomShare = if (frostedCover && coverBlur) FrostedEdgeFadeFraction else CoverEdgeFadeFraction,
                            inFlight = melting,
                            saturation = { if (!isCard() && (!isDiscStyle || discWeight(progressProvider, lyricsProgressProvider) < 0.5f)) animatedPauseSaturationState.value else 1f },
                            boundsProvider = artShapeFor,
                            spread = cardSpread,
                        )
                ) {

                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = trackInfo.thumbnailUrl,
                    modifier = Modifier.fillMaxSize(),
                    parallax = if (squaredCards) 0f else 0.3f,
                    cardShape = if (squaredCards) artShapeFor else null,
                    parallaxShare = fullness,
                    cardGap = cardGap,
                    pageWidth = if (!squaredCards && !endpointsPx.boxedStage) dynamicPageWidth else null,
                    pageClipShape = if (!squaredCards && !endpointsPx.boxedStage) artShapeFor else null,
                ) { url, pictureModifier ->
                    CoverPicture(
                        thumbnailUrl = url,
                        modifier = (if (greysItself) pictureModifier.then(cardGreyFilter) else pictureModifier)
                            .graphicsLayer { if (pictureHidden(url)) alpha = 0f },
                        // a look theme's lines go on the mini cover only when another style draws the open player, the flagship's cover grows out of this one and keeps its own look
                        themed = alternateStyle,
                        drop = if (pull != null) dropInLayer else null,
                        box = artShapeFor,
                    )
                }

                // each song's canvas rides on its own cover's page so a swipe takes it along, positioned by whatever is playng the old one jumped back over the new cover
                val canvasTracks = remember { mutableStateListOf(trackInfo) }
                LaunchedEffect(trackInfo.mediaId) {
                    val current = trackInfo.mediaId
                    if (canvasTracks.none { it.mediaId == current }) canvasTracks.add(trackInfo)
                    // older songs leave once their page has slid out of view
                    snapshotFlow {
                        canvasTracks.filter { old ->
                            old.mediaId != current &&
                                (carousel?.offsetOfSong(old.mediaId)?.let { kotlin.math.abs(it) >= 1f } ?: true)
                        }
                    }.collect { gone -> if (gone.isNotEmpty()) canvasTracks.removeAll(gone) }
                }
                for (entry in canvasTracks) {
                    key(entry.mediaId) {
                        val playing = entry.mediaId == trackInfo.mediaId
                        val info = if (playing) trackInfo else entry
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val o = carousel?.offsetOfSong(info.mediaId) ?: carousel?.playingOffset ?: 0f
                                    if (kotlin.math.abs(o) >= 1f) {
                                        alpha = 0f
                                        return@graphicsLayer
                                    }
                                    val currentShape = artShapeFor(size.width)
                                    val stepW = if (squaredCards) {
                                        size.width + cardGap(size.width)
                                    } else {
                                        ((currentShape.right - currentShape.left).takeIf { it > 0f } ?: size.width) + cardGap(size.width)
                                    }
                                    // on a squared card the canvas is part of the card, so it moves and rounds with it
                                    translationX = o * stepW
                                    // the playing canvas fades through the same blur as its cover when the song moves to another copy
                                    val swap = if (playing) carousel?.sourceSwap ?: 0f else 0f
                                    alpha = 1f - 0.3f * swap
                                    renderEffect = blurEffectForRadius(swap * 10.dp.toPx())
                                    if (squaredCards || !endpointsPx.boxedStage) shape = currentShape
                                    clip = true
                                }
                                .then(if (greysItself) cardGreyFilter else Modifier)
                        ) {
                            // the clip and the video keep the size that fills the full cover and are only scaled into the shape there is
                            val clipAspect = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                            val liveFrame = if (stage == null) null else remember(endpointsPx, artShapeFor, dropInLayer) {
                                LiveCoverFrame(fullSize = endpointsPx::fillFullArt, box = artShapeFor, aspect = { clipAspect.floatValue }, drop = dropInLayer)
                            }
                            val videoFrame = if (stage == null) null else remember(endpointsPx, artShapeFor) {
                                LiveCoverFrame(fullSize = endpointsPx::fillFullArt, box = artShapeFor)
                            }
                            // never run a second animated cover decoder underneath an active youtube video cover
                            if (!(playing && isVideoActive)) {
                                PulledClip(frame = liveFrame, pull = pull) { framed ->
                                    CoverCanvasLayer(
                                        trackInfo = info,
                                        alternateStyle = alternateStyle,
                                        isDiscStyle = isDiscStyle,
                                        editMode = editMode,
                                        progressProvider = progressProvider,
                                        lyricsProgressProvider = lyricsProgressProvider,
                                        // a squared card keeps its canvas the whole way down, it only fades as it lands in the mini player
                                        sheetFade = if (squaredCards) ::squaredCanvasSheetFade else ::canvasSheetFade,
                                        mirror = if (playing && canvasMirrorWanted) canvasMirror else null,
                                        // only the playing song's canvas feeds the colours, the one sliding away has had its turn
                                        onFrameColors = if (playing && feedsAmbient) ambient?.let { it::live } else null,
                                        onLiveEnd = if (playing && feedsAmbient) ambient?.let { it::endLive } else null,
                                        onShowingChange = if (playing) { shown -> liveCanvasShown = shown } else null,
                                        feedsMenu = playing,
                                        onFound = coverStage?.let { found -> { moves -> found.found(info.mediaId, moves) } },
                                        onAspect = { clipAspect.floatValue = it },
                                        modifier = framed ?: Modifier.coverBoxSized(fullArtBuf),
                                    )
                                }
                            }

                            if (playing && !isDiscStyle && playVideoBackground && videoInfo != null) {
                                com.mochyy.mochymusic.ui.utils.OwnScope {
                                    if (videoCoverMountedState.value) {
                                        val videoVisible by remember {
                                            derivedStateOf { !appObscured.value && lyricsProgressProvider() < 0.92f }
                                        }
                                        YouTubeVideoBackground(
                                            video = videoInfo,
                                            isPlaying = isPlaying && videoVisible,
                                            glassState = if (mirrorsOff) null else videoGlassState,
                                            glassActive = { !appObscured.value && progressProvider() > 0.02f && lyricsProgressProvider() < 0.92f },
                                            sampleActive = { !appObscured.value && progressProvider() > 0.98f && lyricsProgressProvider() < 0.85f },
                                            onFrameColors = if (feedsAmbient) ambient?.let { it::live } else null,
                                            onShowingChange = { shown -> liveVideoShown = shown },
                                            modifier = (videoFrame?.frame() ?: Modifier.coverBoxSized(fullArtBuf))
                                                .graphicsLayer {
                                                    alpha = (1f - lyricsProgressProvider()).coerceIn(0f, 1f)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }

                if (isDiscStyle) {
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                    DiscCoverStack(
                        style = coverStyle,
                        artworkUrl = trackInfo.thumbnailUrl,
                        mediaId = trackInfo.mediaId,
                        isPlaying = isPlaying,
                        spinActive = discSpinActiveState.value,
                        editMode = editMode,
                        carousel = carousel,
                        // greyed here only where the cover's layer above doesn't grey it already
                        saturationProvider = {
                            if (discWeight(progressProvider, lyricsProgressProvider) < 0.5f) 1f else animatedPauseSaturationState.value
                        },
                        modifier = Modifier
                            .coverBoxSized(fullArtBuf)
                            .graphicsLayer { alpha = discWeight(progressProvider, lyricsProgressProvider) },
                    )
                    }
                }

                if (onLongPressCover != null || onDoubleTapCover != null || onTapCover != null) {
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                        if (longPressEnabledState.value) {
                            val likeAt: (Offset) -> Unit = { position ->
                                val coordinates = artCoordinates[0]
                                val onDoubleTap = currentOnDoubleTap
                                if (coordinates != null && coordinates.isAttached && onDoubleTap != null) {
                                    onDoubleTap(coordinates.localToRoot(position))
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .then(if (isDiscStyle) Modifier.coverBoxSized(fullArtBuf) else Modifier.fillMaxSize())
                                    .then(
                                        if (isDiscStyle) {
                                            // shared with the record under it, or this layer swallowed every touch and the turntable's arm could never be grabbed
                                            Modifier.pointerInputSharedWithSiblings(isDiscStyle) {
                                                // a record isn't the background so holding it opens nothing, and a touch beside it is left for the player's own hold
                                                detectDiscDoubleTap(
                                                    onDisc = { p -> com.mochyy.mochymusic.ui.player.customize.isOnDisc(currentCoverStyle, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()), p) },
                                                    onDoubleTap = likeAt,
                                                )
                                            }
                                        } else {
                                            Modifier.pointerInput(isDiscStyle) {
                                                detectTapGestures(
                                                    // the cover opens the song's details, like its title does
                                                    onTap = { currentOnTap?.invoke() },
                                                    onLongPress = { currentOnLongPress?.invoke() },
                                                    onDoubleTap = likeAt,
                                                )
                                            }
                                        }
                                    )
                                    .onGloballyPositioned { artCoordinates[0] = it }
                            )
                        }
                    }
                }
            }
            }
        }

        // the new flagship's cover melts into its own colour under the title, over the cover and its mirror both: each song's own, sliding with its cover
        if (frostedCover && isEdgeToEdge && !alternateStyle && ambient != null) {
            CoverMelt(
                carousel = carousel,
                playingUrl = trackInfo.thumbnailUrl,
                live = ambient,
                maxHeight = maxHeight,
                alpha = { reflectionFade(progressProvider(), lyricsProgressProvider()) * edges() },
                offsetProvider = { currentCoverOffset() },
            )
        }

        // an overlay lands on the open squared cover in a layer of its own, the cover under it never redraws for it
        if (squaredCards || (stage != null && adaptiveCover)) {
            com.mochyy.mochymusic.ui.overlay.OpenCoverEdge(
                corner = SquaredCoverCornerRadius,
                place = if (stage == null) endpointsPx::fillFullArt else ({ out -> endpointsPx.cardArt().copyInto(out); Unit }),
                zoom = coverMagnify,
                shown = {
                    val open = ((progressProvider() - 0.97f) / 0.03f).coerceIn(0f, 1f)
                    val still = (1f - 6f * kotlin.math.abs(carousel?.playingOffset ?: 0f)).coerceIn(0f, 1f)
                    val card = if (stage == null) 1f else (1f - 10f * fullness()).coerceIn(0f, 1f)
                    open * still * card * (1f - 10f * lyricsProgressProvider()).coerceIn(0f, 1f)
                },
            )
        }

        if (buttonFlight != null) {
            val tint = MaterialTheme.colorScheme.onSurface
            androidx.compose.runtime.SideEffect {
                // a module's own mini player keeps its buttons, there's nothing here to send off
                val leaves = if (moduleMini != null) null else miniButtons(endpointsPx, with(density) { miniPlaySize.toPx() } / 2f, pillFrame.withPrevious, tint)
                if (buttonFlight.leaves != leaves) buttonFlight.leaves = leaves
            }
        }

        if (moduleMini == null) {
            MiniSongInfo(
                carousel = carousel,
                trackInfo = trackInfo,
                progressProvider = progressProvider,
                horizontalOffsetProvider = horizontalOffsetProvider,
                endpointsPx = endpointsPx,
            )

            if (pillFrame.withPrevious) {
                MiniPreviousButton(progressProvider = progressProvider, endpointsPx = endpointsPx, size = miniPlaySize, flight = buttonFlight)
            }

            Box(
                modifier = Modifier
                    .requiredSize(miniPlaySize)
                    .graphicsLayer {
                        val p = progressProvider()
                        translationX = lerpF(endpointsPx.miniPlayXPx, endpointsPx.fullPlayXPx, p)
                        translationY = lerpF(endpointsPx.miniPlayYPx, endpointsPx.fullPlayYPx, p)
                        val playScale = 1f + (p * 1.0f)
                        scaleX = playScale
                        scaleY = playScale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        alpha = miniButtonAlpha(p, buttonFlight)
                    }
            ) {
                val miniHaptics = LocalMochyHaptics.current
                MiniPlayerButton(
                    progressProvider = progressProvider,
                    onClick = {
                        miniHaptics.play(if (isPlaying && playbackState != Player.STATE_ENDED) HapticCue.PAUSE else HapticCue.PLAY)
                        playerConnection?.togglePlayPause()
                    },
                ) {
                    val tint = MaterialTheme.colorScheme.onSurface
                    // replay pops in for a finished song; play and pause swap with the flagship's squash
                    AnimatedContent(
                        targetState = playbackState == Player.STATE_ENDED,
                        transitionSpec = { MiniIconSwap },
                        contentAlignment = Alignment.Center,
                        label = "miniPlayerIcon",
                    ) { ended ->
                        if (ended) {
                            Icon(painter = painterResource(R.drawable.replay), contentDescription = null, tint = tint, modifier = Modifier.size(MiniReplaySize))
                        } else {
                            AnimatedPlayGlyph(playing = isPlaying, color = tint, height = MiniPlayHeight)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .requiredSize(miniPlaySize)
                    .graphicsLayer {
                        val p = progressProvider()
                        translationX = lerpF(endpointsPx.miniSkipXPx, endpointsPx.fullPlayXPx + 80f, p)
                        translationY = lerpF(endpointsPx.miniSkipYPx, endpointsPx.fullPlayYPx, p)
                        val playScale = 1f + (p * 1.0f)
                        scaleX = playScale
                        scaleY = playScale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        alpha = miniButtonAlpha(p, buttonFlight)
                    }
            ) {
                val skipScope = rememberCoroutineScope()
                val skipHaptics = LocalMochyHaptics.current
                val skipCycle = remember(buttonFlight) { buttonFlight?.nextCycle ?: SkipCycleState() }
                MiniPlayerButton(
                    progressProvider = progressProvider,
                    onClick = {
                        skipHaptics.play(HapticCue.SKIP)
                        skipScope.launch { skipCycle.step() }
                        playerConnection?.let { connection ->
                            // through the same skip as every other button (its fade, the cast), with the row gliding first so the song change can't make it stutter
                            val row = currentCarousel
                            if (row == null) {
                                connection.seekToNext()
                            } else {
                                row.skipToNext(connection.player, connection.service.transport.skipDelayMs()) { connection.seekToNext() }
                            }
                        }
                    },
                ) {
                    AnimatedSkipGlyph(cycle = skipCycle, backwards = false, color = MaterialTheme.colorScheme.onSurface, width = MiniSkipWidth)
                }
            }
        }
    }
}

// the wide mini player's previous button, fading and growing away with the open like play and next
@Composable
private fun MiniPreviousButton(progressProvider: () -> Float, endpointsPx: MorphEndpointsPx, size: Dp, flight: TransportFlight?) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val cycle = remember(flight) { flight?.previousCycle ?: SkipCycleState() }
    Box(
        modifier = Modifier
            .requiredSize(size)
            .graphicsLayer {
                val p = progressProvider()
                translationX = lerpF(endpointsPx.miniPrevXPx, endpointsPx.fullPlayXPx - 80f, p)
                translationY = lerpF(endpointsPx.miniSkipYPx, endpointsPx.fullPlayYPx, p)
                val scale = 1f + p
                scaleX = scale
                scaleY = scale
                alpha = miniButtonAlpha(p, flight)
            }
    ) {
        MiniPlayerButton(
            progressProvider = progressProvider,
            onClick = {
                haptics.play(HapticCue.SKIP)
                scope.launch { cycle.step() }
                playerConnection?.seekToPrevious()
            },
        ) {
            AnimatedSkipGlyph(cycle = cycle, backwards = true, color = MaterialTheme.colorScheme.onSurface, width = MiniSkipWidth)
        }
    }
}

// the round highlight behind a pressed mini player button, the nav bar's highlight colour 4dp past the 36dp button so it sits 8dp in from the pill's end like the cover
private val MiniButtonHighlight = RoundedHighlight(
    cornerRadius = 22.dp,
    spillX = 4.dp,
    spillY = 4.dp,
    color = ChromeHighlightColor,
)

// the old icons' size in their 20dp box: the play triangle nearly as tall, the skip pair nearly as wide
private val MiniPlayHeight = 19.dp
private val MiniSkipWidth = 19.dp
private val MiniReplaySize = 20.dp

// the buttons fade out by halfway, or go at once when travelling copies take over from them
private fun miniButtonAlpha(p: Float, flight: TransportFlight?): Float =
    if (flight?.flying == true) 0f else (1f - p / 0.5f).coerceIn(0f, 1f)

// where the mini player's buttons sit, for the ones that travel out of them
private fun miniButtons(at: MorphEndpointsPx, half: Float, withPrevious: Boolean, tint: Color) = MiniButtons(
    previous = if (withPrevious) Offset(at.miniPrevXPx + half, at.miniSkipYPx + half) else null,
    play = Offset(at.miniPlayXPx + half, at.miniPlayYPx + half),
    next = Offset(at.miniSkipXPx + half, at.miniSkipYPx + half),
    playHeight = MiniPlayHeight,
    replaySize = MiniReplaySize,
    skipWidth = MiniSkipWidth,
    tint = tint,
)

/** Play turning into pause (and back) pops the new icon in from small as the old one shrinks away. */
private val MiniIconSwap = (fadeIn(tween(160)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.6f)) togetherWith
    (fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.6f))

// one of the mini player's buttons: a round highlight comes up under the finger and the button squishes with it
@Composable
private fun MiniPlayerButton(
    progressProvider: () -> Float,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // gone by half open, but still tappable it sat invisible in the open player and a tap on that empty spot paused or skipped the song
    val tappable by remember(progressProvider) { derivedStateOf { progressProvider() < 0.5f } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pressBounce(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = MiniButtonHighlight,
                enabled = tappable,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

// the mini player's title and artist flying with the morph and fading out by halfway, its own function so dropping it recomposes only this
@Composable
private fun MiniSongInfo(
    carousel: SongCarousel?,
    trackInfo: TrackInfo,
    progressProvider: () -> Float,
    horizontalOffsetProvider: () -> Float,
    endpointsPx: MorphEndpointsPx,
) {
    // the mini player's title is fully faded by halfway open, yet it was still measured at a new width and drawn through an offscreen fade layer every frame
    val miniTextShown by remember { derivedStateOf { progressProvider() < 0.5f } }
    if (miniTextShown) Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val w = endpointsPx.miniTextWidthPx().roundToInt().coerceAtLeast(1)
                val h = endpointsPx.miniHeightPx.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                val p = progressProvider()
                // BottomSheet already translates the sheet horizontally by state.horizontalOffset
                translationX = lerpF(endpointsPx.miniTextXPx(), endpointsPx.fullTextXPx, p)
                translationY = lerpF(0f, endpointsPx.fullTextYPx + endpointsPx.coverOffset(), p)
                val a = (1f - (p / 0.5f)).coerceIn(0f, 1f)
                alpha = a
                compositingStrategy = if (a > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithCache {

                val fade = Brush.horizontalGradient(
                    0f to Color.Black,
                    0.82f to Color.Black,
                    1f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = fade, blendMode = BlendMode.DstIn)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // the leaving and arriving songs' lines ride the row with the cover
        if (carousel == null) {
            MiniSongLines(trackInfo.title, trackInfo.artist, trackInfo.album, Modifier)
        } else {
            for (slot in rememberTextSlots(carousel)) {
                key(slot.uid) {
                    MiniSongLines(slot.title, slot.artist, slot.album, Modifier.carouselText(carousel, slot))
                }
            }
        }
    }
}

@Composable
private fun MiniSongLines(title: String, artist: String, album: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(Alignment.CenterVertically),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
        val subtitle = remember(artist, album) {
            listOf(artist, album)
                .filter { it.isNotBlank() }
                .joinToString(" - ")
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun CoverPicture(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    themed: Boolean = false,
    // set on the cover whose top can be pulled down: how far, for a layer this wide, and the part of it that shows
    drop: ((Float) -> Float)? = null,
    box: ((Float) -> MorphArtShape)? = null,
) {
    val context = LocalContext.current
    val imageRequest = remember(thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl?.resize(800, 800))
            .allowHardware(true)
            .size(CoilSize(800, 800))
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    val shown = if (themed) modifier.lookCover() else modifier
    if (drop != null) {
        // without a live blur the part turned over gets a soft copy that was blurred beforehand
        val soft = if (com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable()) null else rememberReflectionPicture(thumbnailUrl)
        DroppedPicture(model = imageRequest, drop = drop, box = box, soft = soft, modifier = shown)
        return
    }
    AsyncImage(
        model = imageRequest,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = shown,
    )
}

@Composable
private fun PlayerBackdropCrossfade(
    trackInfo: TrackInfo,
    backgroundStyle: PlayerBackgroundStyle,
    pureBlack: Boolean,
    playVideoBackground: Boolean,
    ambient: AmbientColors?,
    uprightCopy: Boolean,
    magnify: () -> Float,
    coverRect: () -> FloatArray,
    // how far the cover's top is pulled down, the clip's copy behind it goes along
    drop: () -> Float,
    // none of the mirrors while the cover is a square card
    edges: () -> Float,
    videoInfo: SongVideo?,
    videoGlassState: GlassState,
    canvasGlassState: GlassState,
    canvasMirrorAlpha: () -> Float,
    maxWidth: Dp,
    maxHeight: Dp,
    warpShader: Any?,
    warpTimeState: androidx.compose.runtime.MutableFloatState,
    lyricsProgressProvider: () -> Float = { 0f },
    // false while the sheet is collapsed: the backdrop is invisible then, but its blurs still re-rendered on every video frame
    sheetShown: () -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    // the video's backdrop is a blurred reflection, without blur the cover's gradient stays up under the video instead of a bare surface
    val blurAvailable = rememberCoverBlurAvailable()
    val isVideoActive = playVideoBackground && videoInfo != null && blurAvailable
    val videoAlpha = animateFloatAsState(
        targetValue = if (isVideoActive) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "videoBackdropAlphaFade"
    )

    // read in the layers, not here, the lyrics progress moves every frame of a page opening and reading it in composition recomposed the whoel backdrop
    val appObscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    val currentLyricsProgress = androidx.compose.runtime.rememberUpdatedState(lyricsProgressProvider)
    val currentEdges = androidx.compose.runtime.rememberUpdatedState(edges)
    val effectiveVideoAlpha = { (videoAlpha.value * currentEdges.value() * (1f - currentLyricsProgress.value())).coerceIn(0f, 1f) }
    val currentSheetShown = androidx.compose.runtime.rememberUpdatedState(sheetShown)
    val videoShown by remember { derivedStateOf { !appObscured.value && effectiveVideoAlpha() > 0.005f && currentSheetShown.value() } }
    val currentCanvasAlpha = androidx.compose.runtime.rememberUpdatedState(canvasMirrorAlpha)
    val effectiveCanvasAlpha = { (currentCanvasAlpha.value() * (1f - currentLyricsProgress.value())).coerceIn(0f, 1f) }
    val canvasShown by remember { derivedStateOf { !appObscured.value && effectiveCanvasAlpha() > 0.005f && currentSheetShown.value() } }
    val backdropAnimate by remember {
        derivedStateOf {
            currentSheetShown.value() && !appObscured.value &&
                (1f - effectiveVideoAlpha()) * (1f - effectiveCanvasAlpha()) > 0.005f
        }
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - effectiveVideoAlpha()) * (1f - effectiveCanvasAlpha()) }
        ) {
            if (ambient != null) {
                // one for every song: its colours drift to the next song's by themselves, on the player's clock
                AmbientBackdrop(
                    colors = ambient,
                    time = { warpTimeState.floatValue },
                    modifier = Modifier.requiredSize(maxWidth, maxHeight),
                )
            } else if (backgroundStyle != PlayerBackgroundStyle.COVER_GRADIENT) {
                // one instance for every song since these styles ease between songs themselves, a second copy for the outgoing song had no colours yet and showed as a dark flash
                PlayerBackgroundContent(
                    style = backgroundStyle,
                    thumbnailUrl = trackInfo.thumbnailUrl,
                    pureBlack = pureBlack,
                    modifier = Modifier.requiredSize(maxWidth, maxHeight),
                    animate = backdropAnimate,
                )
            } else {
                CoverBackdropFade(
                    thumbnailUrl = trackInfo.thumbnailUrl,
                    width = maxWidth,
                    height = maxHeight,
                    warpShader = warpShader,
                    warpTimeState = warpTimeState,
                )
            }
        }

        // the animated cover's mirror, drawn just like the video's; a video playing over the canvas wins
        if (canvasShown) {
            VideoBackdropBlur(
                glassState = canvasGlassState,
                upright = uprightCopy,
                magnify = magnify,
                coverRect = coverRect,
                drop = drop,
                modifier = Modifier
                    .requiredSize(maxWidth, maxHeight)
                    .graphicsLayer { alpha = effectiveCanvasAlpha() }
            )
        }

        // The video backdrop fades in on top when there is a video, and dissolves when lyrics open.
        if (videoShown) {
            VideoBackdropBlur(
                glassState = videoGlassState,
                upright = uprightCopy,
                magnify = magnify,
                coverRect = coverRect,
                modifier = Modifier
                    .requiredSize(maxWidth, maxHeight)
                    .graphicsLayer { alpha = effectiveVideoAlpha() }
            )
        }
    }
}

// the cover gradient backdrop, one per song in the row crossfading along it, with the songs before and after kept built so a fade never waits or starts from nothing
@Composable
private fun CoverBackdropFade(
    thumbnailUrl: String?,
    width: Dp,
    height: Dp,
    warpShader: Any?,
    warpTimeState: androidx.compose.runtime.MutableFloatState,
) {
    CarouselCrossfade(
        carousel = LocalSongCarousel.current,
        fallbackUrl = thumbnailUrl,
        modifier = Modifier.fillMaxSize(),
    ) { url ->
        CoverGradientBackdrop(
            thumbnailUrl = url,
            width = width,
            height = height,
            // the clock is the player's (timeProvider), so this one never runs
            animate = false,
            shader = warpShader,
            timeProvider = { warpTimeState.floatValue },
        )
    }
}

@Composable
private fun VideoBackdropBlur(
    glassState: GlassState,
    modifier: Modifier = Modifier,
    // also the video itself, blurred where it plays, for a cover that fades into it; one pass with its mirror so they always meet
    upright: Boolean = false,
    magnify: () -> Float = { 1f },
    // the cover's box on the sheet (x, y, width, height), where the upright copy goes
    coverRect: () -> FloatArray = { FloatArray(4) },
    // how far the picture's top is pulled down inside that box
    drop: () -> Float = { 0f },
) {
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val (force1500pxBlur) = rememberPreference(ForceYtBackdropBlur1500Key, defaultValue = false)
    if (disableBlur) return

    // kept off snapshot state so sliding the sheet never triggers composition during video backdrop draws
    val backdropPos = remember { FloatArray(2) }
    val copyPlace = remember { com.mochyy.mochymusic.ui.player.customize.CoverPlace() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val p = it.positionInWindow()
                backdropPos[0] = p.x
                backdropPos[1] = p.y
            }
    ) {
        // the video's mirror, flipped flush under its frame and scaled a touch to fill the backdrop without a gap
        val drawMirror: androidx.compose.ui.graphics.drawscope.DrawScope.(androidx.compose.ui.geometry.Size) -> Unit = mirror@{ full ->
            val node = glassState.renderNode
            if (node == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return@mirror
            if (!glassNodeHasContent(node)) return@mirror
            val nodeWidth = glassNodeWidth(node).toFloat()
            val nodeHeight = glassNodeHeight(node).toFloat()
            if (nodeWidth <= 0f || nodeHeight <= 0f) return@mirror

            val videoWindowX = glassState.rootPosition.x
            val videoWindowY = glassState.rootPosition.y
            val hasValidRootPos = videoWindowX > 0f || videoWindowY > 0f

            val videoLeft = if (hasValidRootPos) {
                videoWindowX - backdropPos[0]
            } else {
                (full.width - nodeWidth) / 2f
            }
            val videoTop = if (hasValidRootPos) {
                videoWindowY - backdropPos[1]
            } else {
                (full.height * 0.35f) - (nodeHeight / 2f)
            }

            if (upright) {
                // placed from the cover's own box and zoomed about its centre so it sits under the sharp one, the mirror is that copy flipped about its bottom edge so they always meet
                val r = coverRect()
                if (r[2] <= 0f || r[3] <= 0f) return@mirror
                val m = magnify()
                val centre = Offset(r[0] + r[2] / 2f, r[1] + r[3] / 2f)
                val bottom = centre.y + r[3] * m / 2f
                val s = maxOf(r[2] / nodeWidth, r[3] / nodeHeight)
                copyPlace.set(nodeWidth * s, nodeHeight * s, r[0], r[1], r[2], r[3], drop())
                val copyScale = copyPlace.width / nodeWidth
                val placeCopy: androidx.compose.ui.graphics.drawscope.DrawTransform.() -> Unit = {
                    scale(m, m, centre)
                    translate(left = copyPlace.left, top = copyPlace.top)
                    scale(copyScale, copyScale, Offset.Zero)
                }
                withTransform(placeCopy) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
                withTransform({
                    scale(1f, -1f, Offset(0f, bottom))
                    placeCopy()
                }) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
                return@mirror
            }

            // Positioned flush at the bottom of the main video frame with slight overlap to prevent any sub-pixel gap
            val reflectionTop = videoTop + nodeHeight - 2f

            // Flipped vertically and scaled slightly up to fill the background seamlessly with zero spacing or gap
            withTransform({
                translate(left = videoLeft, top = reflectionTop)
                scale(scaleX = 1.04f, scaleY = -1.04f, pivot = Offset(nodeWidth / 2f, nodeHeight / 2f))
            }) {
                drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
            }
        }
        if (force1500pxBlur) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = BlurEffectCache.get(1500f, android.graphics.Shader.TileMode.CLAMP, allowLargeRadius = true)
                    },
            ) { drawMirror(size) }
        } else {
            // blurred at a quarter of the size: the same picture, where a full-size 120px blur on every video frame was among the player's heaviest work
            DownscaledBlur(
                radius = { VideoMirrorBlur },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = null,
                modifier = Modifier.fillMaxSize(),
            ) { fullSize -> drawMirror(fullSize) }
        }
    }
}

// how soft the video's mirror is, in px
private const val VideoMirrorBlur = 120f

// fades the cover into the backdrop by its sides and bottom edge; uses a persistent Offscreen layer only at rest where the size is fixed, and Skia's bucketed saveLayer while resizing in flight so opening the player never allocates dozens of unique-size GPU render targets
private fun Modifier.coverMorphFade(
    sides: () -> Float,
    bottom: (() -> Float)?,
    // how much of the cover, from its bottom up, the bottom fade covers
    bottomShare: Float = CoverEdgeFadeFraction,
    inFlight: () -> Boolean = { false },
    saturation: () -> Float = { 1f },
    boundsProvider: ((Float) -> MorphArtShape)? = null,
    // how far past those bounds the neighbours' cards still show, for a layer this wide
    spread: (Float) -> Float = { 0f },
): Modifier = this
    .graphicsLayer {
        val settled = !inFlight()
        compositingStrategy = if (settled && (sides() > 0f || (bottom?.invoke() ?: 0f) > 0f)) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithContent {
        val s = sides()
        val b = bottom?.invoke() ?: 0f
        val flying = inFlight()
        val sat = if (flying) saturation() else 1f
        val needsSat = sat < 0.999f
        val needsErase = s > 0f || b > 0f
        if (!needsErase && !needsSat) {
            drawContent()
            return@drawWithContent
        }
        val native = drawContext.canvas.nativeCanvas
        val bounds = boundsProvider?.invoke(size.width)
        val hasBounds = bounds != null && bounds.right > bounds.left && bounds.bottom > bounds.top
        val left = if (hasBounds) bounds!!.left else 0f
        val top = if (hasBounds) bounds!!.top else 0f
        val w = if (hasBounds) bounds!!.right - left else size.width
        val h = if (hasBounds) bounds!!.bottom - top else size.height
        val past = if (flying) spread(size.width) else 0f
        if (flying && !needsSat && s <= 0f) {
            drawMeltingFoot(left - past, top, w + 2f * past, h, bottomShare, b)
            return@drawWithContent
        }
        // saveLayer uses Skia's approximate bucketed scratch pool while resizing instead of leaking dozens of exact-size RenderTargets
        val layerSave = if (flying) {
            native.saveLayer(left, top, left + w, top + h, if (needsSat) CoverFadeMask.saturationPaint(sat) else null)
        } else {
            -1
        }
        try {
            drawContent()
            if (needsErase) {
                if (s > 0f) {
                    val band = w * CoverSideFadeFraction * s
                    // left edge, then the right one mirrored onto it
                    CoverFadeMask.erase(native, s) { translate(left, top); scale(band, h) }
                    CoverFadeMask.erase(native, s) { translate(left + w, top); scale(-band, h) }
                }
                if (b > 0f) {
                    // turned so the gradient runs up from the bottom edge
                    CoverFadeMask.erase(native, b) { translate(left, top + h); rotate(-90f); scale(h * bottomShare, w) }
                }
            }
        } finally {
            if (layerSave >= 0) native.restoreToCount(layerSave)
        }
    }

// near the end of the way only the bottom still melts, so just that strip goes through a buffer and the rest is drawn straight, both cut at the same pixel
private fun ContentDrawScope.drawMeltingFoot(left: Float, top: Float, w: Float, h: Float, share: Float, strength: Float) {
    val native = drawContext.canvas.nativeCanvas
    val cut = top + h * (1f - share)
    native.withClip(left - 1f, top - 1f, left + w + 1f, cut) { drawContent() }
    native.withClip(left - 1f, cut, left + w + 1f, top + h + 1f) {
        saveLayer(left, cut, left + w, top + h, null)
        drawContent()
        // turned so the gradient runs up from the bottom edge
        CoverFadeMask.erase(native, strength) { translate(left, top + h); rotate(-90f); scale(h * share, w) }
        restore()
    }
}

// the cover's fade masks, a unit square whose eased gradient erases all at the edge and none inward, placed by the canvas transform and only darwn on the main thread
private object CoverFadeMask {
    val paint = android.graphics.Paint().apply {
        val steps = 16
        val colors = IntArray(steps + 1) { i ->
            val t = i / steps.toFloat()
            val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
            android.graphics.Color.argb(((1f - eased) * 255f).roundToInt(), 0, 0, 0)
        }
        val positions = FloatArray(steps + 1) { it / steps.toFloat() }
        shader = android.graphics.LinearGradient(
            0f, 0f, 1f, 0f, colors, positions, android.graphics.Shader.TileMode.CLAMP,
        )
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
    }

    // reused native saturation paint for in-flight paused cover saves so zero objects allocate per frame
    private var lastSat = Float.NaN
    private val satMatrix = android.graphics.ColorMatrix()
    private val satPaint = android.graphics.Paint()

    fun saturationPaint(value: Float): android.graphics.Paint {
        if (value != lastSat) {
            lastSat = value
            satMatrix.setSaturation(value)
            satPaint.colorFilter = android.graphics.ColorMatrixColorFilter(satMatrix)
        }
        return satPaint
    }

    /** Erases [strength] (0 to 1) of the gradient's worth under the square [place] puts on an edge. */
    inline fun erase(canvas: android.graphics.Canvas, strength: Float, place: android.graphics.Canvas.() -> Unit) {
        val alpha = (strength * 255f).roundToInt().coerceIn(0, 255)
        if (alpha == 0) return
        paint.alpha = alpha
        val saved = canvas.save()
        canvas.place()
        canvas.drawRect(0f, 0f, 1f, 1f, paint)
        canvas.restoreToCount(saved)
    }
}

private val NoCoverFade: () -> Float = { 0f }

/** How much of the cover, from its bottom up, [coverMorphFade] fades without blur. */
private const val CoverEdgeFadeFraction = 0.2f

// the new flagship's sharp cover fades from the middle of the title down (this much of its bottom), into its blurred copy behind it
private const val FrostedEdgeFadeFraction = 0.13f

/** How much of the cover's width, at each side, [coverMorphFade] fades at the height of the morph. */
private const val CoverSideFadeFraction = 0.2f

/** The sheet progress the side fade is full at, starts easing off at, and is gone by. */
private const val SideFadeFullAt = 0.28f
private const val SideFadeEaseAt = 0.55f
private const val SideFadeGoneAt = 0.9f

// how far open an edge to edge cover has let go of its round corners
private const val SquareCornersBy = 0.6f

// on its way between the mini player, the open one and the lyrics header; the sheet counts to its very last step, or the cover's big buffer was painted again on each of them
private fun coverInFlight(sheet: Float, lyrics: Float): Boolean =
    (sheet > 0.001f && sheet < 1f) || (lyrics > 0.001f && lyrics < 0.999f)

// how far the cover's sides are faded at sheet progress, rising as it leaves the pill and gone before it lands, exactly 0 at both ends so its layer stops being offscreen
private fun coverMorphSideFade(p: Float): Float {
    if (p <= 0f || p >= SideFadeGoneAt) return 0f
    val rise = smoothstep(p / SideFadeFullAt)
    val fall = smoothstep((p - SideFadeEaseAt) / (SideFadeGoneAt - SideFadeEaseAt))
    return rise * (1f - fall)
}

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The grey filter of a paused cover, built again only when the saturation moves. */
private class SaturationFilterCache {
    private var saturation = Float.NaN
    private var filter: ColorFilter? = null

    fun forSaturation(value: Float): ColorFilter {
        val cached = filter
        if (cached != null && value == saturation) return cached
        return ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(value) }).also {
            filter = it
            saturation = value
        }
    }
}

/** The backdrop over the opening sheet is solid from this progress on, the sheet still little more than the pill. */
private const val BackdropSolidAt = 0.18f

// custom glass and older phones mount their own surfaces while the backdrop is still opaque
private const val PillGlassUnmountAbove = 0.21f
private const val PillGlassMountBelow = 0.19f

// in the wide bar the mini player's own glass is all the way in by this much of the open
private const val MergedGlassInBy = 0.06f

internal fun sheetBackdropAlpha(p: Float): Float =
    FastOutSlowInEasing.transform((p / BackdropSolidAt).coerceIn(0f, 1f))

// size the native frost once for the part of the opening where it can show through the sheet
private fun Modifier.sheetShapeLayout(
    surfaceExtent: () -> Float,
    endpointsPx: MorphEndpointsPx,
    startPx: Float,
    endPx: Float,
) = this.layout { measurable, constraints ->
    val extent = surfaceExtent()
    val left = kotlin.math.floor(startPx * (1f - extent)).toInt()
    val right = kotlin.math.ceil(endpointsPx.fullWidthPx - endPx * (1f - extent)).toInt()
    val height = kotlin.math.ceil(lerpF(endpointsPx.miniHeightPx, endpointsPx.fullHeightPx, extent)).toInt()
    val placeable = measurable.measure(
        Constraints.fixed((right - left).coerceAtLeast(1), height.coerceAtLeast(1))
    )
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(left, 0) }
}

@Composable
private fun SheetPillGlass(
    progressProvider: () -> Float,
    endpointsPx: MorphEndpointsPx,
    pureBlack: Boolean,
    glassBlur: Boolean,
    isDismissedProvider: () -> Boolean = { false },
) {
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val accentWash = com.mochyy.mochymusic.ui.component.rememberChromeAccentWash()
    val pillFrame = com.mochyy.mochymusic.ui.component.LocalMiniPillFrame.current
    val merged = pillFrame.merged
    val currentProgress by androidx.compose.runtime.rememberUpdatedState(progressProvider)
    val currentIsDismissed by androidx.compose.runtime.rememberUpdatedState(isDismissedProvider)
    val fixedFrost = glassBlur && !merged && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        com.mochyy.mochymusic.ui.component.rememberChromeModuleGlass() == null
    val covered = remember { derivedStateOf { currentProgress() >= BackdropSolidAt } }
    // a look's glass draws a rim along its edge, so it has to be the sheet's own size all the way or the rim cuts across it
    val lookGlass = com.mochyy.mochymusic.ui.component.rememberChromeModuleGlass() != null
    val surfaceExtent = remember(fixedFrost, lookGlass) {
        derivedStateOf {
            when {
                fixedFrost -> BackdropSolidAt
                lookGlass -> currentProgress().coerceIn(0f, PillGlassUnmountAbove)
                currentProgress() > 0.001f -> PillGlassUnmountAbove
                else -> 0f
            }
        }
    }
    val mountedHolder = remember { booleanArrayOf(true) }
    val mounted by remember(merged, fixedFrost) {
        derivedStateOf {
            if (currentIsDismissed()) {
                mountedHolder[0] = false
                return@derivedStateOf false
            }
            if (fixedFrost) return@derivedStateOf true
            val progress = currentProgress()
            val next = when {
                merged && progress <= 0f -> false
                progress < PillGlassMountBelow -> true
                progress > PillGlassUnmountAbove -> false
                else -> mountedHolder[0]
            }
            mountedHolder[0] = next
            next
        }
    }
    if (!mounted) return
    val density = LocalDensity.current
    val startPx = with(density) { pillFrame.start.toPx() }
    val endPx = with(density) { pillFrame.end.toPx() }
    Box(
        modifier = Modifier
            .sheetShapeLayout({ surfaceExtent.value }, endpointsPx, startPx, endPx)
            .then(
                if (merged) Modifier.graphicsLayer { alpha = smoothstep(progressProvider() / MergedGlassInBy) }
                else Modifier
            ),
    ) {
        FrostedChromeGlass(
            state = glassState,
            pureBlack = pureBlack,
            accentWash = accentWash,
            modifier = Modifier.fillMaxSize(),
            surface = com.mochyy.mochymusic.ui.component.ChromeSurface.MiniPlayer,
            obscured = if (fixedFrost) remember(covered) { { covered.value } } else null,
            corner = if (!lookGlass) null else remember(density) {
                {
                    val p = currentProgress()
                    if (p <= 0f) -1f else with(density) { com.mochyy.mochymusic.ui.component.sheetPillCorner(p).toPx() }
                }
            },
        )
    }
}

// the open player's backdrop growing with the sheet, solid over the pill's glass so the opening plyer is never see through
@Composable
private fun SheetBackdrop(
    progressProvider: () -> Float,
    endpointsPx: MorphEndpointsPx,
    trackInfo: TrackInfo,
    alternateStyle: Boolean,
    backgroundStyle: PlayerBackgroundStyle,
    coverStyle: PlayerCoverStyle,
    pureBlack: Boolean,
    playVideoBackground: Boolean,
    // set when the backdrop is the ambient one, drawn from these colours
    ambient: AmbientColors?,
    uprightCopy: Boolean,
    magnify: () -> Float,
    coverRect: () -> FloatArray,
    // how far the cover's top is pulled down, the clip's copy behind it goes along
    drop: () -> Float,
    // none of the mirrors while the cover is a square card
    edges: () -> Float,
    videoInfo: SongVideo?,
    videoGlassState: GlassState,
    canvasGlassState: GlassState,
    canvasMirrorAlpha: () -> Float,
    maxWidth: Dp,
    maxHeight: Dp,
    warpShader: Any?,
    warpTimeState: androidx.compose.runtime.MutableFloatState,
    lyricsProgressProvider: () -> Float,
) {
    // the cover gradient is composed even while collapsed at alpha 0 so its picture is loaded before the open's first frame, the ambient one is built early too since it has nothing to load once colours are in
    val composed by remember(alternateStyle, backgroundStyle, ambient) {
        derivedStateOf {
            (!alternateStyle && (backgroundStyle == PlayerBackgroundStyle.COVER_GRADIENT || ambient != null)) || progressProvider() > 0f
        }
    }
    if (!composed) return
    val containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
    // the sheet only shows its top strip during the fade, keep the picture full size but blend just that strip
    val currentProgress by androidx.compose.runtime.rememberUpdatedState(progressProvider)
    val blending = remember { derivedStateOf { currentProgress() < BackdropSolidAt } }
    val fadeHeight = kotlin.math.ceil(lerpF(endpointsPx.miniHeightPx, endpointsPx.fullHeightPx, BackdropSolidAt)).toInt()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val height = if (blending.value) fadeHeight.coerceIn(0, constraints.maxHeight) else constraints.maxHeight
                val strip = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(constraints.maxWidth, constraints.maxHeight) { strip.place(0, 0) }
            }
            .graphicsLayer {
                alpha = if (blending.value) sheetBackdropAlpha(currentProgress()) else 1f
            }
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .height(maxHeight)
            .background(containerColor)
    ) {
        // a song without art has no cover gradient, the crossfade would hold the last song's picture so it gets the plain surface
        if (!alternateStyle && (trackInfo.thumbnailUrl != null || backgroundStyle != PlayerBackgroundStyle.COVER_GRADIENT)) {
            PlayerBackdropCrossfade(
                trackInfo = trackInfo,
                backgroundStyle = backgroundStyle,
                pureBlack = pureBlack,
                playVideoBackground = playVideoBackground,
                ambient = ambient,
                uprightCopy = uprightCopy,
                magnify = magnify,
                coverRect = coverRect,
                drop = drop,
                edges = edges,
                videoInfo = videoInfo,
                videoGlassState = videoGlassState,
                canvasGlassState = canvasGlassState,
                canvasMirrorAlpha = canvasMirrorAlpha,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                warpShader = warpShader,
                warpTimeState = warpTimeState,
                lyricsProgressProvider = lyricsProgressProvider,
                // the collapsed mini player keeps playing the video, and this full-screen blur of it sat at alpha 0 re-blurring every frame
                sheetShown = { progressProvider() > 0f },
                modifier = Modifier.fillMaxSize()
            )
            // the Turntable sits in a dim room: the cover's colours only as a glow
            if (coverStyle == PlayerCoverStyle.TURNTABLE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TurntableDim)
                )
            }
        }
    }
}

// a video or canvas fades in over this long, so the picture under it stays until it's fully there
private const val LiveCoverFadeInMs = 450L

/** The sheet progress the canvas is built at: the open spring all but at rest. */
private const val CanvasMountAt = 0.995f

/** The canvas's share of the cover as the sheet closes: all of it near open, none by 60%. */
private fun canvasSheetFade(p: Float): Float = ((p - 0.6f) / 0.35f).coerceIn(0f, 1f)

// the squared card carries its canvas through the close and only lets it go as it shrinks into the mini player
private fun squaredCanvasSheetFade(p: Float): Float = ((p - 0.05f) / 0.25f).coerceIn(0f, 1f)

// the playing canvas captured for the backdrop's mirror; one for the whole player, so a skip keeps the old frame up while it fades
@Stable
private class CanvasMirror {
    val glass = GlassState()
    var ready by mutableStateOf(false)
}

// the cover's canvas over the picture, built once the open spring has nearly settled and kept until the sheet is down, closing the sheet or opening a page fades it out and it stops playing once gone
@Composable
private fun CoverCanvasLayer(
    trackInfo: TrackInfo,
    alternateStyle: Boolean,
    isDiscStyle: Boolean,
    editMode: Boolean,
    progressProvider: () -> Float,
    lyricsProgressProvider: () -> Float = { 0f },
    sheetFade: (Float) -> Float = ::canvasSheetFade,
    mirror: CanvasMirror? = null,
    // the ambient backdrop following the canvas's colours, and told when it stops
    onFrameColors: ((List<Color>) -> Unit)? = null,
    onLiveEnd: (() -> Unit)? = null,
    // told when the canvas's picture is up over the cover, and when it's gone
    onShowingChange: ((Boolean) -> Unit)? = null,
    // the playing song's canvas tells the player's menu what size it plays
    feedsMenu: Boolean = false,
    // told whether the song has an animated cover, once that's known
    onFound: ((Boolean) -> Unit)? = null,
    // told its shape, width over height
    onAspect: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sizeOwner = remember { Any() }
    var playingSide by remember { mutableIntStateOf(0) }
    LaunchedEffect(feedsMenu, playingSide) { PlayerCanvasPlayback.report(sizeOwner, if (feedsMenu) playingSide else 0) }
    DisposableEffect(Unit) { onDispose { PlayerCanvasPlayback.report(sizeOwner, 0) } }
    val playerConnection = LocalPlayerConnection.current
    val canvasEnabled = rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true).value && !alternateStyle
    val canvasWifiOnly by rememberPreference(CanvasWifiOnlyKey, defaultValue = true)
    var canvasArtwork by remember(trackInfo.mediaId, canvasEnabled, canvasWifiOnly) { mutableStateOf<CanvasArtwork?>(null) }
    val currentOnFound by androidx.compose.runtime.rememberUpdatedState(onFound)
    LaunchedEffect(trackInfo.mediaId, trackInfo.title, trackInfo.artist, canvasEnabled, canvasWifiOnly) {
        val mediaId = trackInfo.mediaId
        if (!canvasEnabled) currentOnFound?.invoke(false)
        if (!canvasEnabled || mediaId.isBlank() || trackInfo.title.isBlank() || trackInfo.artist.isBlank()) return@LaunchedEffect

        // the song's length tells a studio recording from a live one with the same title
        val durationSec = playerConnection?.mediaMetadata?.value
            ?.takeIf { it.id == mediaId }?.duration?.takeIf { it > 0 }
        canvasArtwork = findPlaybackCanvas(context, mediaId, trackInfo.title, trackInfo.artist, canvasWifiOnly, durationSec)
        currentOnFound?.invoke(canvasArtwork?.preferredAnimationUrl != null)
    }

    val mountedHolder = remember { booleanArrayOf(false) }
    val mounted by remember(canvasArtwork, canvasEnabled, isDiscStyle) {
        derivedStateOf {
            val p = progressProvider()
            val next = when {
                isDiscStyle || !canvasEnabled || canvasArtwork?.preferredAnimationUrl == null -> false
                p >= CanvasMountAt -> true
                p <= 0f -> false
                else -> mountedHolder[0]
            }
            mountedHolder[0] = next
            next
        }
    }
    val appObscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    val playing by remember(editMode, sheetFade) {
        derivedStateOf {
            !editMode && !appObscured.value && lyricsProgressProvider() < 0.92f && sheetFade(progressProvider()) > 0f
        }
    }
    AnimatedVisibility(
        visible = mounted,
        enter = fadeIn(tween(300)),
        exit = fadeOut(tween(300)),
        modifier = modifier
    ) {
        CanvasArtworkPlayer(
            primaryUrl = canvasArtwork?.preferredAnimationUrl,
            fallbackUrl = null,

            isPlaying = playing,
            onReadyChange = if (mirror == null && onLiveEnd == null && onShowingChange == null) null else { ready ->
                mirror?.ready = ready
                onShowingChange?.invoke(ready)
                if (!ready) onLiveEnd?.invoke()
            },
            onFrameColors = onFrameColors,
            onPlayingSize = { playingSide = it },
            onAspect = onAspect,
            sampleActive = { !appObscured.value && progressProvider() > 0.98f && lyricsProgressProvider() < 0.85f },
            modifier = Modifier
                .fillMaxSize()
                // gone under the lyrics and queue pages like the video, so their header shows the still cover instead of a frozen frame
                .graphicsLayer { alpha = sheetFade(progressProvider()) * (1f - lyricsProgressProvider()).coerceIn(0f, 1f) }
                // recorded only once it has a frame, until then the mirror keeps the last song's
                .then(if (mirror != null) Modifier.glassRoot(mirror.glass, isActive = { playing && mirror.ready && !appObscured.value && lyricsProgressProvider() < 0.92f }) else Modifier)
        )
    }
}

@androidx.annotation.RequiresApi(33)
private fun Modifier.liquidWarpEffect(
    shader: Any,
    time: () -> Float,
): Modifier = this.graphicsLayer {

    shader.setAgslUniform("resolution", size.width, size.height)
    shader.setAgslUniform("time", time())
    renderEffect = agslRenderEffect(shader, "image").asComposeRenderEffect()
    clip = true
}

// a double tap on the record for the like, a touch beside it is left alone so the player's hold sees background there, and there's no hold on the record itself
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectDiscDoubleTap(
    onDisc: (Offset) -> Boolean,
    onDoubleTap: (Offset) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        if (!onDisc(down.position)) return@awaitEachGesture
        down.consume()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() } ?: return@awaitEachGesture
        if ((second.position - down.position).getDistance() > viewConfiguration.touchSlop * 4f) return@awaitEachGesture
        second.consume()
        val secondUp = waitForUpOrCancellation() ?: return@awaitEachGesture
        secondUp.consume()
        onDoubleTap(secondUp.position)
    }
}
