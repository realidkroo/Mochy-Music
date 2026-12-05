package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlin.math.roundToInt

val LocalLowPowerMode = compositionLocalOf { false }

object TvColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF111113)
    val Card = Color(0xFF1A1A1D)
    val CardFocused = Color(0xFF28282D)
    val Accent = Color(0xFFFFFFFF)
    val AccentMuted = Color(0xFF9AD0FF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B8BE)
    val TextMuted = Color(0xFF7A7A82)
    val Border = Color(0xFF2B2B30)
}

object TvSpace {
    val OverscanX = 40.dp
    val OverscanY = 24.dp
    val RailWidth = 88.dp
    val CardSize = 140.dp
}

object TvText {
    val Hero = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
    val Title = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, color = TvColors.TextPrimary)
    val Section = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.TextSecondary)
    val Item = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = TvColors.TextPrimary)
    val Sub = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, color = TvColors.TextSecondary)
    val Badge = TextStyle(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = TvColors.TextPrimary)
    val LyricActive = TextStyle(fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
    val LyricInactive = TextStyle(fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, color = TvColors.TextMuted)
}

/** Official Mochy rounded play-triangle brand mark (pure Compose Canvas, 0 extra assets). */
@Composable
fun MochyBrandMark(
    size: Dp = 28.dp,
    tint: Color = TvColors.Accent,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.17f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.83f)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(
            color = tint,
            radius = w * 0.085f,
            center = Offset(w * 0.44f, h * 0.50f),
        )
    }
}

/**
 * Ambient blurred artwork backdrop for Now Playing & Detail headers.
 * Automatically degrades to a flat dark gradient when Low-Power Mode is active.
 */
@Composable
fun TvAmbientBackdrop(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.72f,
) {
    val lowPower = LocalLowPowerMode.current
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize().background(TvColors.Background)) {
        if (!lowPower && !artworkUrl.isNullOrBlank()) {
            val request = remember(context, artworkUrl) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(160) // tiny decode size keeps RAM ultra-low even on 1-2 GB TV boxes
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(64.dp)
                    .graphicsLayer { alpha = 0.55f },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = scrimAlpha * 0.78f),
                                Color.Black.copy(alpha = scrimAlpha),
                                Color.Black.copy(alpha = 0.96f),
                            ),
                        ),
                    ),
            )
        }
    }
}

@Composable
fun TvBadge(
    text: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) Color.White.copy(alpha = 0.16f) else TvColors.Card)
            .border(1.dp, if (accent) Color.White.copy(alpha = 0.28f) else TvColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text.uppercase(),
            style = TvText.Badge.copy(color = if (accent) TvColors.Accent else TvColors.TextSecondary),
            maxLines = 1,
        )
    }
}

@Composable
fun Modifier.tvFocusable(
    shape: Shape = RoundedCornerShape(14.dp),
    scaleOnFocus: Float = 1.05f,
    onClick: () -> Unit,
): Modifier {
    val lowPower = LocalLowPowerMode.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale = if (focused && !lowPower) scaleOnFocus else 1f
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .then(if (focused) Modifier.border(2.5.dp, TvColors.Accent, shape) else Modifier)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

@Composable
fun TvArtwork(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.toPx().roundToInt() }.coerceAtLeast(64)
    val request = remember(context, url, px) {
        url?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(px)
                .build()
        }
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(TvColors.Card),
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
fun TvMediaCard(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    round: Boolean = false,
    badge: String? = null,
    size: Dp = TvSpace.CardSize,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = if (round) CircleShape else RoundedCornerShape(14.dp)
    Column(modifier = modifier.width(size)) {
        Box {
            TvArtwork(
                url = thumbnailUrl,
                size = size,
                shape = shape,
                modifier = Modifier.tvFocusable(shape = shape, onClick = onClick),
            )
            if (!badge.isNullOrBlank() && !round) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(badge.uppercase(), style = TvText.Badge, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun TvPillButton(
    text: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lowPower = LocalLowPowerMode.current
    val bg = when {
        focused -> TvColors.Accent
        selected -> Color.White.copy(alpha = 0.22f)
        else -> TvColors.Card
    }
    val fg = if (focused) Color.Black else TvColors.TextPrimary
    Row(
        modifier = modifier
            .graphicsLayer {
                val s = if (focused && !lowPower) 1.05f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (focused) TvColors.Accent else TvColors.Border, CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(
                horizontal = if (compact) 11.dp else 16.dp,
                vertical = if (compact) 6.dp else 9.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = (if (compact) TvText.Sub else TvText.Item).copy(color = fg, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
