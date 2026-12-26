// the customize cards for the page that rides on a finger and the lists that spring back, each with a small phone acting it out on the same maths the real thing uses

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.EdgeBounceKey
import com.mochyy.mochymusic.constants.PageFollowsFingerKey
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.CloseStart
import com.mochyy.mochymusic.ui.component.PageCloseTween
import com.mochyy.mochymusic.ui.component.carriedScale
import com.mochyy.mochymusic.ui.component.closingRect
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.screens.audiolab.rememberLabTime
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.utils.EdgeBounceStiffness
import com.mochyy.mochymusic.ui.utils.rubberBand
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

@Composable
internal fun PageSwipeSection(modifier: Modifier = Modifier) {
    val (follows, onFollows) = rememberPreference(PageFollowsFingerKey, defaultValue = true)
    EffectCard(
        title = stringResource(R.string.customise_page_follows),
        checked = follows,
        onCheckedChange = onFollows,
        floatingPreview = true,
        preview = { PageSwipePreview(follows) },
        modifier = modifier,
    )
}

@Composable
internal fun EdgeBounceSection(modifier: Modifier = Modifier) {
    val (bounces, onBounces) = rememberPreference(EdgeBounceKey, defaultValue = true)
    EffectCard(
        title = stringResource(R.string.customise_edge_bounce),
        checked = bounces,
        onCheckedChange = onBounces,
        floatingPreview = true,
        preview = { EdgeBouncePreview(bounces) },
        modifier = modifier,
    )
}

private val CoverTop = Color(0xFF8A8A8E)
private val CoverFoot = Color(0xFF4A4A4D)
private val CoverSun = Color(0xFFD2D2D6)
private val CoverHill = Color(0xFF38383A)
private val PageFill = Color(0xFF1C1C1E)
private val Fingertip = Color.White.copy(alpha = 0.55f)

// the parts of one round of the page's demo, in seconds
private const val PageRound = 4.2f
private const val PageOpensAt = 0.5f
private const val PageOpenTakes = 0.6f
private const val FingerDownAt = 1.5f
private const val FingerMoves = 1f
private const val FingerUpAt = 2.7f
private const val FingerFade = 0.18f
private const val PageCoverShare = 0.6f

/** 0 to 1 as [seconds] goes through a stretch starting at [from] and lasting [takes] */
private fun eased(seconds: Float, from: Float, takes: Float): Float =
    FastOutSlowInEasing.transform(((seconds - from) / takes).coerceIn(0f, 1f))

/** how much of the fingertip shows, fading in as it lands and out as it lifts */
private fun touchAt(seconds: Float, down: Float, up: Float): Float =
    (((seconds - down) / FingerFade + 1f).coerceIn(0f, 1f)) * (1f - ((seconds - up) / FingerFade).coerceIn(0f, 1f))

// a cover opens into its page, a finger carries the page off and it drops back into the cover, switched off the page waits for the finger to leave
@Composable
private fun PageSwipePreview(follows: Boolean) {
    val onScreen = rememberOnScreen()
    val time = rememberLabTime(rememberPicturesHeld(onScreen))
    val carries by rememberUpdatedState(follows)
    Canvas(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        val seconds = time.value.mod(PageRound)
        val gap = 9.dp.toPx()
        val side = (size.width - gap * 3f) / 2f
        val card = Rect(Offset(gap, gap), Size(side, side))
        val full = Rect(Offset.Zero, size)
        val grab = Offset(size.width * 0.3f, size.height * 0.42f)
        val pull = Offset(size.width * 0.42f, size.height * 0.14f) * eased(seconds, FingerDownAt, FingerMoves)

        val held = if (carries) {
            val scale = carriedScale(hypot(pull.x, pull.y), size.minDimension)
            Rect(Offset(grab.x * (1f - scale) + pull.x, grab.y * (1f - scale) + pull.y), size * scale)
        } else {
            full
        }
        val closing = seconds - FingerUpAt
        val page = when {
            seconds < PageOpensAt -> card
            seconds < FingerDownAt -> lerp(card, full, eased(seconds, PageOpensAt, PageOpenTakes))
            closing < 0f -> held
            closing * 1000f < PageCloseTween.durationMillis -> closingRect((closing * 1e9f).toLong(), full, card, CloseStart(held, Offset.Zero))
            else -> card
        }
        val open = ((page.width - card.width) / (full.width - card.width)).coerceIn(0f, 1f)

        // the covers behind sink back a little while the page is up
        scale(lerp(1f, 0.92f, open)) { drawCoverGrid(gap, side) }
        drawRect(Color.Black.copy(alpha = 0.45f * open))
        drawPage(page, open)
        val touch = touchAt(seconds, FingerDownAt, FingerUpAt)
        if (touch > 0f) drawCircle(Fingertip, 7.dp.toPx(), grab + pull, alpha = touch)
    }
}

private fun DrawScope.drawCoverGrid(gap: Float, side: Float) {
    val corner = CornerRadius(7.dp.toPx())
    // the first one is left out, the page itself stands there
    for (i in 1 until 6) {
        val at = Offset(gap + (i % 2) * (side + gap), gap + (i / 2) * (side + gap))
        drawRoundRect(Bone, at, Size(side, side), corner)
    }
}

// the page at whatever size it is right now: all cover while it's a card, the cover over its songs once it's open
private fun DrawScope.drawPage(page: Rect, open: Float) {
    val outline = Path().apply { addRoundRect(RoundRect(page, CornerRadius(lerp(7.dp.toPx(), 15.dp.toPx(), open)))) }
    val cover = Size(page.width, page.height * lerp(1f, PageCoverShare, open))
    clipPath(outline) {
        drawRect(PageFill, page.topLeft, page.size)
        translate(page.left, page.top) {
            drawCoverArt(cover)
            val unit = page.width / size.width
            drawSongs(top = cover.height + 9.dp.toPx() * unit, unit = unit, width = page.width, rows = 4)
        }
    }
}

private fun DrawScope.drawCoverArt(art: Size) {
    drawRect(Brush.verticalGradient(listOf(CoverTop, CoverFoot), endY = art.height), size = art)
    drawCircle(CoverSun, art.width * 0.17f, Offset(art.width * 0.66f, art.height * 0.36f))
    val hill = Path().apply {
        moveTo(0f, art.height * 0.78f)
        quadraticTo(art.width * 0.32f, art.height * 0.5f, art.width * 0.62f, art.height * 0.76f)
        quadraticTo(art.width * 0.82f, art.height * 0.9f, art.width, art.height * 0.7f)
        lineTo(art.width, art.height)
        lineTo(0f, art.height)
        close()
    }
    drawPath(hill, CoverHill)
}

private fun DrawScope.drawSongs(top: Float, unit: Float, width: Float, rows: Int) {
    val inset = 10.dp.toPx() * unit
    val thumb = 13.dp.toPx() * unit
    val step = 20.dp.toPx() * unit
    val bar = 4.dp.toPx() * unit
    repeat(rows) { row ->
        val y = top + row * step
        drawRoundRect(Bone, Offset(inset, y), Size(thumb, thumb), CornerRadius(thumb * 0.28f))
        val x = inset + thumb + 7.dp.toPx() * unit
        val long = (width - x - inset) * if (row % 2 == 0) 0.72f else 0.52f
        drawRoundRect(Bone, Offset(x, y + thumb / 2f - bar / 2f), Size(long, bar), CornerRadius(bar / 2f))
    }
}

// the parts of one round of the list's demo, in seconds
private const val ListRound = 5.4f
private const val PullAt = 0.6f
private const val PullTakes = 0.8f
private const val PullEndsAt = 1.7f
private const val ThrowAt = 2.6f
private const val ThrowTakes = 0.55f
private const val BackUpAt = 4.3f
private const val BackUpTakes = 0.7f
private const val ListRows = 7

// the throw is still fast when it hits the end, and the bounce starts at exactly that speed
private const val ThrowLandingSlope = 1.6f
private fun thrownShare(share: Float): Float = share * share * (1.4f - 0.4f * share)

/** a spring heading home without swinging past it, [seconds] after it was let go at [from] moving at [speed] */
private fun homeward(seconds: Float, from: Float, speed: Float): Float {
    val pace = sqrt(EdgeBounceStiffness)
    return (from + (speed + pace * from) * seconds) * exp(-pace * seconds)
}

// a finger pulls the list down and the cover grows into the gap and goes soft, then the list is thrown to its end and bounces there, switched off it just stops at both ends
@Composable
private fun EdgeBouncePreview(bounces: Boolean) {
    val onScreen = rememberOnScreen()
    val time = rememberLabTime(rememberPicturesHeld(onScreen))
    val springs by rememberUpdatedState(bounces)

    // how far the songs are moved, down past the top is above 0
    fun DrawSize.listAt(seconds: Float): Float {
        val finger = height * 0.62f * eased(seconds, PullAt, PullTakes)
        val end = -(coverHeight + rowsHeight - height).coerceAtLeast(0f)
        val sinceThrow = seconds - ThrowAt
        val pulled = when {
            seconds < PullEndsAt -> rubberBand(finger, height)
            sinceThrow < 0f -> homeward(seconds - PullEndsAt, rubberBand(finger, height), 0f)
            sinceThrow < ThrowTakes -> end * thrownShare(sinceThrow / ThrowTakes)
            else -> {
                val left = homeward(sinceThrow - ThrowTakes, 0f, end * ThrowLandingSlope / ThrowTakes)
                lerp(end + left, 0f, eased(seconds, BackUpAt, BackUpTakes))
            }
        }
        return if (springs) pulled else pulled.coerceIn(end, 0f)
    }

    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val moved = DrawSize(size, 20.dp.toPx()).listAt(time.value.mod(ListRound))
                    val down = moved.coerceAtLeast(0f)
                    // this runs once before the preview has a size, dividing by a 0 wide cover then crashed the page
                    val cover = (size.width * CoverShare).coerceAtLeast(1f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = 1f + down / cover
                    scaleY = scaleX
                    translationY = moved.coerceAtMost(0f)
                    renderEffect = BlurEffectCache.get(3.dp.toPx() * (down / (cover * 0.4f)).coerceIn(0f, 1f))
                },
        ) { drawCoverArt(Size(size.width, size.width * CoverShare)) }
        Canvas(Modifier.fillMaxSize()) {
            val seconds = time.value.mod(ListRound)
            val moved = DrawSize(size, 20.dp.toPx()).listAt(seconds)
            val cover = size.width * CoverShare
            translate(0f, moved) {
                drawRect(PageFill, Offset(0f, cover), Size(size.width, size.height * 2f))
                drawSongs(top = cover + 9.dp.toPx(), unit = 1f, width = size.width, rows = ListRows)
            }
            val touch = touchAt(seconds, PullAt, PullEndsAt)
            if (touch > 0f) {
                val finger = Offset(size.width * 0.5f, size.height * (0.22f + 0.62f * eased(seconds, PullAt, PullTakes)))
                drawCircle(Fingertip, 7.dp.toPx(), finger, alpha = touch)
            }
            // the flick that throws it, gone before the list gets to its end
            val flick = touchAt(seconds, ThrowAt, ThrowAt + ThrowTakes * 0.5f)
            if (flick > 0f) {
                drawCircle(Fingertip, 7.dp.toPx(), Offset(size.width * 0.5f, size.height * 0.8f + moved.coerceIn(-size.height * 0.6f, 0f)), alpha = flick)
            }
        }
    }
}

// the demo cover is a little wider than it's tall, so some songs fit under it
private const val CoverShare = 0.62f

/** the little phone's sizes, for working out where its list is */
private class DrawSize(size: Size, rowStep: Float) {
    val height = size.height
    val coverHeight = size.width * CoverShare
    val rowsHeight = rowStep * ListRows + rowStep / 2f
}
