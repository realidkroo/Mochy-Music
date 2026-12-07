package com.mochyy.mochymusic.tv.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvTrack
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
    val TopBarOverlayOffset = 84.dp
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

private val videoThumbnailSize = Regex("(default|mqdefault|hqdefault|sddefault|maxresdefault)\\.jpg$")

internal fun largerTvArtwork(url: String, pixels: Int): String {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" || uri.query != null || uri.fragment != null) return url
    val host = uri.host ?: return url
    return when {
        host == "i.ytimg.com" -> {
            val target = if (pixels >= 540) "maxresdefault.jpg" else "sddefault.jpg"
            url.replace(videoThumbnailSize, target)
        }
        host.startsWith("lh") && host.endsWith(".googleusercontent.com") ->
            "${url.substringBeforeLast('=')}=w${pixels}-h${pixels}-p-l90-rj"
        host == "yt3.googleusercontent.com" || host == "yt3.ggpht.com" ->
            "${url.substringBeforeLast('=')}=s$pixels"
        else -> url
    }
}

internal fun fallbackTvArtwork(originalUrl: String, failedUrl: String): String? {
    if (failedUrl == originalUrl) return null
    val uri = Uri.parse(failedUrl)
    if (uri.host == "i.ytimg.com" && failedUrl.endsWith("maxresdefault.jpg")) {
        return failedUrl.replace(videoThumbnailSize, "hqdefault.jpg")
    }
    return originalUrl
}

/**
 * Fast pure-Kotlin 3-pass separable box blur (approximates true Gaussian blur) on tiny 72px bitmaps.
 * Runs once on Coil's background thread (<1ms) and works identically across Android 7–15 (API 24–37),
 * avoiding Modifier.blur()'s API 31+ no-op and heavy offscreen GPU RenderTarget allocations.
 */
private class TvSoftBlurTransformation(
    private val radius: Int = 8,
    private val passes: Int = 3,
) : Transformation() {
    override val cacheKey: String = "tv_soft_blur_${radius}_$passes"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w <= 2 || h <= 2 || radius <= 0) return input

        val srcBitmap = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
        }
        val pixels = IntArray(w * h)
        val scratch = IntArray(w * h)
        srcBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        if (srcBitmap !== input) srcBitmap.recycle()

        val r = radius.coerceAtMost(minOf(w, h) - 1)
        val div = r * 2 + 1

        repeat(passes) {
            // Horizontal pass: pixels -> scratch
            for (y in 0 until h) {
                val row = y * w
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (i in -r..r) {
                    val p = pixels[row + i.coerceIn(0, w - 1)]
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (x in 0 until w) {
                    scratch[row + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                    val outP = pixels[row + (x - r).coerceIn(0, w - 1)]
                    val inP = pixels[row + (x + r + 1).coerceIn(0, w - 1)]
                    sumR += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                    sumG += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                    sumB += (inP and 0xFF) - (outP and 0xFF)
                }
            }
            // Vertical pass: scratch -> pixels
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (i in -r..r) {
                    val p = scratch[i.coerceIn(0, h - 1) * w + x]
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                    val outP = scratch[(y - r).coerceIn(0, h - 1) * w + x]
                    val inP = scratch[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    sumR += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                    sumG += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                    sumB += (inP and 0xFF) - (outP and 0xFF)
                }
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }
}

private val BackdropBlurTransform = TvSoftBlurTransformation(radius = 8, passes = 3)

/**
 * Silky blurred ambient color backdrop driven by the active artwork.
 * Uses a true software-blurred 72px bitmap so every Android TV version (API 24–37) gets a smooth
 * painterly color wash with zero pixelation and minimal GPU/RAM overhead.
 */
@Composable
fun TvAmbientBackdrop(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.56f,
    animated: Boolean = false,
    topGlowOnly: Boolean = false,
) {
    val lowPower = LocalLowPowerMode.current
    val motion = LocalTvMotion.current && !lowPower && animated
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize().clipToBounds().background(TvColors.Background)) {
        if (!lowPower && !artworkUrl.isNullOrBlank()) {
            val request = remember(context, artworkUrl) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(72)
                    .allowHardware(false)
                    .transformations(BackdropBlurTransform)
                    .build()
            }
            val breathe = if (motion) {
                val loop = rememberInfiniteTransition(label = "BackdropBreathe")
                loop.animateFloat(
                    initialValue = 1.12f,
                    targetValue = 1.18f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 20_000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "BackdropScale",
                )
            } else null

            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = breathe?.value ?: 1.14f
                        scaleX = s
                        scaleY = s
                        alpha = if (topGlowOnly) 0.72f else 0.90f
                    },
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (topGlowOnly) {
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = (scrimAlpha * 0.62f).coerceIn(0.32f, 0.76f)),
                                0.36f to Color.Black.copy(alpha = (scrimAlpha * 0.88f).coerceIn(0.55f, 0.88f)),
                                0.62f to TvColors.Background,
                                1.0f to TvColors.Background,
                            )
                        } else {
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = (scrimAlpha * 0.56f).coerceIn(0.24f, 0.72f)),
                                0.48f to Color.Black.copy(alpha = (scrimAlpha * 0.78f).coerceIn(0.36f, 0.82f)),
                                1.0f to Color.Black.copy(alpha = (scrimAlpha + 0.28f).coerceIn(0.68f, 0.94f)),
                            )
                        },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tvFocusable(
    shape: Shape = TvCardShape,
    scaleOnFocus: Float = 1.05f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val lowPower = LocalLowPowerMode.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var longPressConsumed by remember { mutableStateOf(false) }
    val motion = LocalTvMotion.current && !lowPower && scaleOnFocus != 1f
    val scale = if (motion) {
        animateFloatAsState(
            targetValue = if (focused) scaleOnFocus else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "TV focus",
        ).value
    } else 1f
    val longPressKeyMod = if (onLongClick != null) {
        Modifier.onPreviewKeyEvent { event ->
            val isSelect = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
            if (!isSelect) return@onPreviewKeyEvent false
            when (event.type) {
                KeyEventType.KeyDown -> {
                    val native = event.nativeKeyEvent
                    if (!longPressConsumed && (native.isLongPress || native.repeatCount >= 4)) {
                        longPressConsumed = true
                        onLongClick()
                        true
                    } else {
                        longPressConsumed
                    }
                }
                KeyEventType.KeyUp -> {
                    if (longPressConsumed) {
                        longPressConsumed = false
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    } else {
        Modifier
    }
    return this
        .then(longPressKeyMod)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .then(if (focused) Modifier.border(2.5.dp, TvColors.Accent, shape) else Modifier)
        .then(
            if (onLongClick != null) {
                Modifier.combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
            } else {
                Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
            },
        )
}

@Composable
fun TvArtwork(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.toPx().roundToInt() }.coerceIn(96, 720)
    var source by remember(url, px) { mutableStateOf(url?.let { largerTvArtwork(it, px) }) }
    val request = remember(context, source, px) {
        source?.let {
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
                onError = {
                    if (url != null && source != null) {
                        fallbackTvArtwork(url, source!!)?.let { next -> source = next }
                    }
                },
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
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = if (round) CircleShape else TvCardShape
    Column(modifier = modifier.width(size)) {
        Box {
            TvArtwork(
                url = thumbnailUrl,
                size = size,
                shape = shape,
                modifier = Modifier.tvFocusable(shape = shape, onLongClick = onLongClick, onClick = onClick),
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
        selected -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val fg = if (focused) Color.Black else TvColors.TextPrimary
    val borderColor = when {
        focused -> TvColors.Accent
        selected -> Color.White.copy(alpha = 0.36f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, CircleShape)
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

/**
 * Apple TV–style acrylic glass context menu revealed by holding OK on any track card or row.
 */
@Composable
fun TvTrackContextMenuDialog(
    track: TvTrack,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onOpenAlbum: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(24.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 420.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1F1F26).copy(alpha = 0.94f),
                            Color(0xFF121216).copy(alpha = 0.96f),
                        ),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                TvArtwork(url = track.thumbnailUrl, size = 54.dp, shape = RoundedCornerShape(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(track.title, style = TvText.Section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(4.dp))
            TvContextMenuRow(
                label = stringResource(R.string.play),
                icon = Icons.Default.PlayArrow,
                modifier = Modifier.focusRequester(firstFocus),
                onClick = { onDismiss(); onPlay() },
            )
            TvContextMenuRow(
                label = stringResource(R.string.playing_next),
                icon = Icons.Default.Add,
                onClick = { onDismiss(); onPlayNext() },
            )
            TvContextMenuRow(
                label = "Add to Queue",
                icon = Icons.Default.Add,
                onClick = { onDismiss(); onAddToQueue() },
            )
            TvContextMenuRow(
                label = if (isLiked) stringResource(R.string.tv_player_liked) else stringResource(R.string.tv_player_like),
                icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                onClick = { onDismiss(); onToggleLike() },
            )
            val artistId = track.artistId?.takeIf { it.isNotBlank() }
            if (artistId != null && onOpenArtist != null) {
                TvContextMenuRow(
                    label = stringResource(R.string.tv_player_view_artist),
                    icon = Icons.Default.Person,
                    onClick = { onDismiss(); onOpenArtist(artistId) },
                )
            }
            val albumId = track.albumId?.takeIf { it.isNotBlank() }
            if (albumId != null && onOpenAlbum != null) {
                TvContextMenuRow(
                    label = "Open Album",
                    icon = Icons.Default.PlayArrow,
                    onClick = { onDismiss(); onOpenAlbum(albumId) },
                )
            }
            LaunchedEffect(Unit) { firstFocus.requestFocus() }
        }
    }
}

@Composable
private fun TvContextMenuRow(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) TvColors.Accent else Color.White.copy(alpha = 0.06f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) Color.Black else TvColors.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = TvText.Item.copy(
                color = if (focused) Color.Black else TvColors.TextPrimary,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
