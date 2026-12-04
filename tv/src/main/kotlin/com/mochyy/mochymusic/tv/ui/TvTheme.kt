package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
    val Surface = Color(0xFF141414)
    val Card = Color(0xFF1C1C1C)
    val CardFocused = Color(0xFF2A2A2A)
    val Accent = Color(0xFFFFFFFF)
    val AccentMuted = Color(0xFF9AD0FF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B8B8)
    val TextMuted = Color(0xFF7A7A7A)
    val Border = Color(0xFF2B2B2B)
}

object TvSpace {
    val OverscanX = 40.dp
    val OverscanY = 24.dp
    val RailWidth = 84.dp
    val CardSize = 136.dp
}

object TvText {
    val Hero = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
    val Title = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, color = TvColors.TextPrimary)
    val Section = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.TextSecondary)
    val Item = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = TvColors.TextPrimary)
    val Sub = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, color = TvColors.TextSecondary)
    val LyricActive = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
    val LyricInactive = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, color = TvColors.TextMuted)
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
    size: Dp = TvSpace.CardSize,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = if (round) CircleShape else RoundedCornerShape(14.dp)
    Column(modifier = modifier.width(size)) {
        TvArtwork(
            url = thumbnailUrl,
            size = size,
            shape = shape,
            modifier = Modifier.tvFocusable(shape = shape, onClick = onClick),
        )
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lowPower = LocalLowPowerMode.current
    val bg = when {
        focused -> TvColors.Accent
        selected -> Color.White.copy(alpha = 0.25f)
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
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = TvText.Item.copy(color = fg), maxLines = 1)
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
