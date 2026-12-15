// StreamFormatBadge.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.playback.StreamFacts
import com.mochyy.mochymusic.ui.theme.InterFontFamily

// the format and optionally the sample rate as an outlined tag in the design's proportions, every one of them a fraction of the height so it reads the same at any size and font scale
@Composable
fun StreamFormatBadge(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
    color: Color = Color.White.copy(alpha = 0.55f),
    /** the player's badge eases from one format to the next; list rows keep the plain tag */
    morph: Boolean = false,
) {
    // the text is sized off the box, not the user's font scale, so the two never drift apart
    val fontSize = with(LocalDensity.current) { (height * 0.5f).toSp() }
    // Inter's line box centres on its capitals, as the design centres them in the tag
    val style = TextStyle(
        color = color,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = fontSize,
        letterSpacing = 0.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height)
            .border(height * 0.0625f, color, RoundedCornerShape(height * 0.31f))
            .padding(horizontal = height * 0.29f),
    ) {
        if (morph) MorphingBadgeText(text, style) else Text(text = text, maxLines = 1, softWrap = false, style = style)
    }
}

// a new format fades in over the old one as the song's better copy fades in, each blurred as it comes or goes, while the tag eases to its new width
@Composable
private fun MorphingBadgeText(text: String, style: TextStyle) {
    val blurPx = with(LocalDensity.current) { MorphBlur.toPx() }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            fadeIn(tween(MorphMs, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(MorphMs * 2 / 3, easing = FastOutSlowInEasing)) using
                SizeTransform(clip = true) { _, _ -> tween(MorphMs, easing = FastOutSlowInEasing) }
        },
        contentAlignment = Alignment.Center,
        label = "formatBadge",
    ) { shown ->
        val blur = transition.animateFloat(
            transitionSpec = { tween(MorphMs, easing = FastOutSlowInEasing) },
            label = "formatBadgeBlur",
        ) { state -> if (state == EnterExitState.Visible) 0f else 1f }
        Text(
            text = shown,
            maxLines = 1,
            softWrap = false,
            style = style,
            // blurred only while it moves, so the resting tag costs no blur pass
            modifier = Modifier.graphicsLayer { renderEffect = blurEffectForRadius(blur.value * blurPx) },
        )
    }
}

// the length of the audio's own fade into the better copy, so the tag turns over with the sound
private const val MorphMs = 600
private val MorphBlur = 3.dp

/** The badge's words for [facts]: nothing until the codec is known */
fun streamBadgeText(facts: StreamFacts?, showSampleRate: Boolean): String? {
    val codec = facts?.codec ?: return null
    val rate = facts.sampleRate?.takeIf { showSampleRate && it > 0 } ?: return codec
    // written as the design writes it, "44,1 KHz", whatever the phone's language
    val tenths = (rate + 50) / 100
    return "$codec · ${tenths / 10},${tenths % 10} KHz"
}
