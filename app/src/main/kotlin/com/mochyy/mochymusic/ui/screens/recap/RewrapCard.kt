// the year on one card to share: your avatar, minutes or play count, top 3 songs, top 3 artists with plays, top 3 albums, and the rewrap mark — swipeable between minutes and times

package com.mochyy.mochymusic.ui.screens.recap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

// Frame 409 exact proportions (583x1215 normalized to 494x1030); everything scales linearly with card width
private const val CardW = 494f
private const val CardH = 1030f
private const val CardCorner = 32f

// concept slate-blue body and dusky violet-slate upper-left glow, used as fallback and tint reference
private val CardSlate = Color(0xFF566A85)
private val ExportPillColor = Color(0xFF474747)

// the brightest a card colour may be with white text on it
private const val MaxCardLuminance = 0.16

// max width and size of the big hero stat number
private const val StatWidth = 418f
private const val StatSize = 76f

internal enum class RewrapCardMode {
    Minutes,
    Times,
}

@Composable
internal fun RewrapShareCard(
    bundle: RewarpBundle,
    mode: RewrapCardMode = RewrapCardMode.Minutes,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cover = bundle.heroSong?.thumbnailUrl
    // the card adapts its smooth diffused gradient tones to the top song's palette without any background cover image
    val tone by produceState<Color?>(null, cover) {
        val palette = cover?.let { RecapPalettes.extract(context, it) }
        value = palette?.takeIf { it !== RecapPalette.Fallback }?.let { cardTone(it.c0) }
    }
    val base = animateColorAsState(tone ?: CardSlate, tween(500), label = "rewrapCardTone")
    val (username) = rememberPreference(UsernameKey, "")
    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val name = username.trim()
    val statValue = remember(bundle.totalMinutes, bundle.stats.plays, mode) {
        when (mode) {
            RewrapCardMode.Minutes -> formatNumber(bundle.totalMinutes)
            RewrapCardMode.Times -> formatNumber(bundle.stats.plays.toLong())
        }
    }

    BoxWithConstraints(
        modifier = modifier.aspectRatio(CardW / CardH),
    ) {
        val density = LocalDensity.current
        val scale = constraints.maxWidth / CardW
        fun dp(v: Float): Dp = with(density) { (v * scale).toDp() }
        fun sp(v: Float): TextUnit = with(density) { (v * scale).toSp() }
        val cardShape = RoundedCornerShape(dp(CardCorner))

        val heading = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sp(27.5f),
            lineHeight = sp(31f),
            letterSpacing = (-0.03).em,
            color = Color.White,
        )
        val line = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = sp(18.5f),
            lineHeight = sp(22f),
            letterSpacing = (-0.015).em,
            color = Color.White.copy(alpha = 0.92f),
        )
        val songs = bundle.stats.topSongs.take(3)
        val artists = bundle.stats.topArtists.take(3)
        val albums = bundle.extras.topAlbums.take(3)

        // sharp rounded-corner container with a clean diffused multi-stop gradient (no blurred background image)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .drawBehind {
                    val mid = base.value
                    val topDusk = shiftDusk(mid)
                    val topRight = lerp(mid, topDusk, 0.45f)
                    val lowerGlow = lerp(mid, Color.White, 0.05f)
                    // smooth base wash: dusky muted top transitioning cleanly into calm slate body
                    drawRect(
                        Brush.verticalGradient(
                            0f to topDusk,
                            0.30f to topRight,
                            0.58f to mid,
                            1f to lowerGlow,
                        ),
                    )
                    // soft top-left atmospheric shadow glow matching Frame 409's diffused upper corner
                    drawRect(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to lerp(topDusk, Color.Black, 0.22f).copy(alpha = 0.65f),
                                0.55f to topDusk.copy(alpha = 0.22f),
                                1f to Color.Transparent,
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.06f),
                            radius = size.width * 0.95f,
                        ),
                    )
                    // subtle luminous mid-lower wash so the bottom stays bright and crisp like Frame 409
                    drawRect(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to lowerGlow.copy(alpha = 0.42f),
                                0.65f to mid.copy(alpha = 0.12f),
                                1f to Color.Transparent,
                            ),
                            center = Offset(size.width * 0.78f, size.height * 0.72f),
                            radius = size.width * 1.15f,
                        ),
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = dp(42f), end = dp(32f), top = dp(50f), bottom = dp(34f)),
            ) {
                // top row: large circular user avatar on the left, greeting on the top-right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    UserAvatar(
                        uri = profilePicUri,
                        name = name,
                        size = dp(110f),
                        initialSize = sp(44f),
                    )
                    Spacer(Modifier.width(dp(12f)))
                    Text(
                        text = if (name.isEmpty()) {
                            stringResource(R.string.rw_card_greeting_anon)
                        } else {
                            stringResource(R.string.rw_card_greeting, name)
                        },
                        style = line.copy(
                            fontSize = sp(15.5f),
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.85f),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = dp(2f)),
                    )
                }

                Spacer(Modifier.height(dp(20f)))

                // hero stat number + 2-line sentence
                val statTextSize = statSizeFor(statValue)
                Text(
                    text = statValue,
                    style = heading.copy(
                        fontSize = sp(statTextSize),
                        lineHeight = sp(statTextSize * 0.95f),
                        letterSpacing = (-0.04).em,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.height(dp(8f)))
                val subtitleText = when (mode) {
                    RewrapCardMode.Minutes -> if (name.isEmpty()) {
                        stringResource(R.string.rw_card_minutes_sentence_anon)
                    } else {
                        stringResource(R.string.rw_card_minutes_sentence, name)
                    }
                    RewrapCardMode.Times -> if (name.isEmpty()) {
                        stringResource(R.string.rw_card_times_sentence_anon)
                    } else {
                        stringResource(R.string.rw_card_times_sentence, name)
                    }
                }
                Text(
                    text = subtitleText,
                    style = line.copy(
                        fontSize = sp(15f),
                        fontWeight = FontWeight.Normal,
                        lineHeight = sp(19.5f),
                        color = Color.White.copy(alpha = 0.82f),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                // top 3 songs
                if (songs.isNotEmpty()) {
                    Spacer(Modifier.height(dp(40f)))
                    Text(stringResource(R.string.rw_card_top_songs), style = heading)
                    Spacer(Modifier.height(dp(15f)))
                    songs.forEachIndexed { i, song ->
                        if (i > 0) Spacer(Modifier.height(dp(9f)))
                        CardRow(
                            picture = song.thumbnailUrl,
                            round = false,
                            text = "${i + 1}. ${song.title}",
                            style = line,
                            dot = dp(24f),
                            gap = dp(11f),
                            corner = dp(5.5f),
                        )
                    }
                }

                // top 3 artists with play count
                if (artists.isNotEmpty()) {
                    Spacer(Modifier.height(dp(40f)))
                    Text(
                        text = stringResource(R.string.rw_card_and_also),
                        style = line.copy(
                            fontSize = sp(14.5f),
                            fontWeight = FontWeight.Normal,
                            lineHeight = sp(17f),
                            color = Color.White.copy(alpha = 0.78f),
                        ),
                    )
                    Spacer(Modifier.height(dp(5f)))
                    Text(stringResource(R.string.rw_card_top_artists), style = heading)
                    Spacer(Modifier.height(dp(26f)))
                    artists.forEachIndexed { i, artist ->
                        if (i > 0) Spacer(Modifier.height(dp(9f)))
                        val playsText = pluralStringResource(
                            R.plurals.rw_album_plays,
                            artist.plays,
                            formatNumber(artist.plays.toLong()),
                        )
                        CardRow(
                            picture = artist.thumbnailUrl,
                            round = true,
                            text = "${i + 1}. ${artist.name} - $playsText",
                            style = line,
                            dot = dp(24f),
                            gap = dp(11f),
                            corner = dp(12f),
                        )
                    }
                }

                // top 3 albums in a horizontal row (exact 107u squares matching Frame 409)
                if (albums.isNotEmpty()) {
                    Spacer(Modifier.height(dp(42f)))
                    Text(stringResource(R.string.rw_card_top_albums), style = heading)
                    Spacer(Modifier.height(dp(22f)))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(dp(12f)),
                    ) {
                        albums.forEach { album ->
                            Column(Modifier.width(dp(107f))) {
                                RecapArtwork(
                                    url = album.coverUrl,
                                    decodePx = ArtSmall,
                                    shape = RoundedCornerShape(dp(16f)),
                                    modifier = Modifier.size(dp(107f)),
                                )
                                Spacer(Modifier.height(dp(12f)))
                                Text(
                                    text = album.title,
                                    style = line.copy(
                                        fontSize = sp(14f),
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = sp(17f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                album.artist?.let {
                                    Spacer(Modifier.height(dp(2f)))
                                    Text(
                                        text = it,
                                        style = line.copy(
                                            fontSize = sp(12f),
                                            fontWeight = FontWeight.Normal,
                                            lineHeight = sp(15f),
                                            color = Color.White.copy(alpha = 0.70f),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // bottom-right mark + 2-digit year
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dp(7f)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mochy_mark),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.size(dp(23f), dp(25f)),
                    )
                    Text(
                        text = (bundle.year % 100).toString().padStart(2, '0'),
                        style = heading.copy(
                            fontSize = sp(25f),
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.03).em,
                            color = Color.White.copy(alpha = 0.62f),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun UserAvatar(uri: String, name: String, size: Dp, initialSize: TextUnit) {
    val model = remember(uri) {
        uri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFFD9D9D9)),
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (name.isNotEmpty()) {
            Text(
                text = name.first().uppercase(),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = initialSize,
                color = Color(0xFF2C2C2E),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.person),
                contentDescription = null,
                tint = Color(0xFF2C2C2E),
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}

// produces the calm dusky top tone (slightly cooler/deeper violet-shifted like Frame 409's #423F52 -> #566A85)
private fun shiftDusk(base: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    if (hsl[1] >= 0.08f) {
        hsl[0] = (hsl[0] + 34f) % 360f
        hsl[1] = (hsl[1] * 0.72f).coerceIn(0.10f, 0.36f)
    }
    hsl[2] = (hsl[2] * 0.70f).coerceIn(0.18f, 0.32f)
    return Color(ColorUtils.HSLToColor(hsl))
}

// the cover's colour at about the concept slate's lightness and a little calmer, darkened until white text stays readable on it
private fun cardTone(main: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(main.toArgb(), hsl)
    // a grey cover stays grey instead of getting a made-up hue
    if (hsl[1] >= 0.08f) hsl[1] = (hsl[1] * 0.72f).coerceIn(0.16f, 0.42f)
    hsl[2] = 0.44f
    var argb = ColorUtils.HSLToColor(hsl)
    while (ColorUtils.calculateLuminance(argb) > MaxCardLuminance && hsl[2] > 0.2f) {
        hsl[2] -= 0.03f
        argb = ColorUtils.HSLToColor(hsl)
    }
    return Color(argb)
}

// the concept's size for four digits, smaller for a longer number so it never runs off the card
private fun statSizeFor(text: String): Float {
    val digits = text.count { it.isDigit() }
    val widthEm = digits * 0.62f + (text.length - digits) * 0.3f - text.length * 0.045f
    return minOf(StatSize, StatWidth / widthEm.coerceAtLeast(1f))
}

// a little cover or face and "1. name" beside it
@Composable
private fun CardRow(
    picture: String?,
    round: Boolean,
    text: String,
    style: TextStyle,
    dot: Dp,
    gap: Dp,
    corner: Dp,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RecapArtwork(
            url = picture,
            decodePx = ArtSmall,
            shape = if (round) CircleShape else RoundedCornerShape(corner),
            modifier = Modifier.size(dot),
        )
        Spacer(Modifier.width(gap))
        Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** the year card in a sheet, swipeable between minutes listened and times listened, exporting whichever card is in front as a curved-corner PNG */
internal fun PopupSheetState.showRewrapCard(bundle: RewarpBundle) {
    show(fullBleed = true) { RewrapCardSheet(bundle) }
}

@Composable
private fun RewrapCardSheet(bundle: RewarpBundle) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modes = remember { listOf(RewrapCardMode.Minutes, RewrapCardMode.Times) }
    val pagerState = rememberPagerState(pageCount = { modes.size })
    val minutesCapture = rememberGraphicsLayer()
    val timesCapture = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 6.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = modes[pagerState.currentPage],
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                    (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 3 })
            },
            label = "rewrapCardModeTitle",
        ) { mode ->
            Text(
                text = stringResource(
                    if (mode == RewrapCardMode.Minutes) R.string.rw_card_minutes_listened else R.string.rw_card_times_listened,
                ),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = (-0.03).em,
                color = Color.White,
            )
        }

        Spacer(Modifier.height(22.dp))

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val screenH = LocalConfiguration.current.screenHeightDp.dp
            val maxCardH = (screenH * 0.78f - 148.dp).coerceAtLeast(260.dp)
            // matches guideline's 72.4% sheet width card with peeking neighbor
            val cardWidth = minOf(maxWidth * 0.724f, 304.dp, maxCardH * (CardW / CardH))
            val horizontalPad = ((maxWidth - cardWidth) / 2f).coerceAtLeast(24.dp)

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = horizontalPad),
                pageSpacing = 14.dp,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val mode = modes[page]
                val layer = if (page == 0) minutesCapture else timesCapture
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val s = lerpF(1f, 0.94f, pageOffset)
                            scaleX = s
                            scaleY = s
                            alpha = lerpF(1f, 0.72f, pageOffset)
                        },
                ) {
                    // recorded OUTSIDE the card's rounded clip so the exported PNG preserves curved transparent corners
                    RewrapShareCard(
                        bundle = bundle,
                        mode = mode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            },
                    )
                }
            }
        }

        Spacer(Modifier.height(26.dp))

        // guideline's charcoal pill button ("export & share")
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(horizontal = 36.dp)
                .fillMaxWidth()
                .height(50.dp)
                .clip(CircleShape)
                .background(ExportPillColor)
                .graphicsLayer { alpha = if (busy) 0.55f else 1f }
                .clickable(enabled = !busy) {
                    val activePage = pagerState.currentPage
                    val activeLayer = if (activePage == 0) minutesCapture else timesCapture
                    val suffix = if (activePage == 0) "minutes" else "times"
                    busy = true
                    status = null
                    scope.launch {
                        val saved = try {
                            exportRecapPhoto(context, activeLayer, "rewrap-${bundle.year}-$suffix-card")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            status = R.string.rc_new_export_failed
                            false
                        }
                        if (saved) status = R.string.rc_new_export_saved
                        busy = false
                    }
                },
        ) {
            Text(
                text = stringResource(if (busy) R.string.rw_card_sharing else R.string.rw_card_share),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                letterSpacing = (-0.02).em,
                color = Color.White,
            )
        }

        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(it), color = Color.White.copy(alpha = 0.6f), fontFamily = InterFontFamily, fontSize = 13.sp)
        }
    }
}
