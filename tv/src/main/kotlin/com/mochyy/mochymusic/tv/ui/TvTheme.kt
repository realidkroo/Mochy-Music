package com.mochyy.mochymusic.tv.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.tv.R
import kotlin.math.roundToInt

val LocalLowPowerMode = compositionLocalOf { false }
val LocalTvMotion = compositionLocalOf { true }

object TvColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF141414)
    val Card = Color(0xFF1A1A1A)
    val CardFocused = Color(0xFF333333)
    val Accent = Color(0xFFFFFFFF)
    val AccentMuted = Color(0xFFE0E0E0)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB0B0B0)
    val TextMuted = Color(0xFF888888)
    val Border = Color(0xFF2C2C2C)
}

object TvSpace {
    val OverscanX = 40.dp
    val OverscanY = 24.dp
    val CardSize = 140.dp
}

val TvCardShape = RoundedCornerShape(25.dp)

object TvText {
    private val Inter = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_bold, FontWeight.Bold),
    )
    private val Base = TextStyle(fontFamily = Inter, color = TvColors.TextPrimary, letterSpacing = (-0.02).em)

    val Hero = Base.copy(fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em)
    val Title = Hero.copy(fontSize = 24.sp, lineHeight = 30.sp)
    val Section = Base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
    val Item = Base.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    val Sub = Base.copy(fontSize = 12.sp, lineHeight = 16.sp, color = TvColors.TextSecondary)
    val Badge = Base.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
    val LyricActive = Hero.copy(fontSize = 32.sp, lineHeight = 42.sp)
    val LyricInactive = LyricActive.copy(fontSize = 23.sp, lineHeight = 32.sp, color = TvColors.TextMuted)
}

@Composable
fun MochyBrandMark(
    size: Dp = 28.dp,
    tint: Color = TvColors.Accent,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(R.drawable.ic_mochy_mark),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/**
 * Living Apple Music / Mochy-style blurred mesh gradient backdrop driven by the active artwork.
 * Uses tiny 128px decodes to keep RAM minimal on 1-2 GB TV boxes, and automatically degrades
 * to a clean dark surface when Low-Power Mode is active.
 */
@Composable
fun TvAmbientBackdrop(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.56f,
    animated: Boolean = false,
) {
    val lowPower = LocalLowPowerMode.current
    val motion = LocalTvMotion.current && !lowPower && animated
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize().background(TvColors.Background)) {
        if (!lowPower && !artworkUrl.isNullOrBlank()) {
            val request = remember(context, artworkUrl) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(128) // tiny decode keeps RAM ultra-low while delivering rich color mesh
                    .build()
            }
            val drift = if (motion) {
                val loop = rememberInfiniteTransition(label = "BackdropMeshDrift")
                loop.animateFloat(
                    initialValue = -1f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 16_000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "MeshPhase",
                )
            } else null

            // Primary saturated blur field
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = drift?.value ?: 0f
                        scaleX = 1.38f + 0.06f * p
                        scaleY = 1.38f - 0.05f * p
                        translationX = size.width * 0.04f * p
                        translationY = size.height * 0.03f * -p
                        alpha = 0.86f
                    }
                    .blur(76.dp),
            )

            // Secondary counter-drifting color bloom for organic Apple Music / Mochy mesh depth
            if (motion) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = drift?.value ?: 0f
                            scaleX = 1.55f - 0.07f * p
                            scaleY = 1.55f + 0.07f * p
                            rotationZ = 18f * p
                            translationX = size.width * -0.06f * p
                            translationY = size.height * 0.05f * p
                            alpha = 0.36f
                        }
                        .blur(96.dp),
                )
            }

            // Soft cinematic legibility vignette that preserves rich upper/mid artwork hues
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = (scrimAlpha * 0.52f).coerceIn(0.18f, 0.72f)),
                            0.45f to Color.Black.copy(alpha = (scrimAlpha * 0.76f).coerceIn(0.28f, 0.82f)),
                            1.0f to Color.Black.copy(alpha = (scrimAlpha + 0.28f).coerceIn(0.68f, 0.94f)),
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
    shape: Shape = TvCardShape,
    scaleOnFocus: Float = 1.05f,
    onClick: () -> Unit,
): Modifier {
    val lowPower = LocalLowPowerMode.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val motion = LocalTvMotion.current && !lowPower && scaleOnFocus != 1f
    val scale = if (motion) {
        animateFloatAsState(
            targetValue = if (focused) scaleOnFocus else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "TV focus",
        ).value
    } else 1f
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
    val shape = if (round) CircleShape else TvCardShape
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
    val motion = LocalTvMotion.current && !LocalLowPowerMode.current
    val scale = if (motion) {
        animateFloatAsState(
            targetValue = if (focused) 1.06f else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "TV button focus",
        ).value
    } else 1f
    val bg = when {
        focused -> TvColors.Accent
        selected -> TvColors.AccentMuted
        else -> Color.White.copy(alpha = 0.11f)
    }
    val fg = if (focused || selected) Color.Black else TvColors.TextPrimary
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (focused) TvColors.Accent else Color.White.copy(alpha = 0.18f), CircleShape)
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

@Composable
fun TvBackButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .size(42.dp)
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.nav_back), tint = TvColors.Accent)
    }
}

@Composable
fun TvPlayerTransport(
    icon: Int,
    label: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(if (primary) 54.dp else 42.dp)
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1f, onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (primary) TvColors.Accent else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                contentDescription = label,
                modifier = Modifier.size(if (primary) 22.dp else 18.dp),
                tint = if (primary) Color.Black else TvColors.Accent,
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
