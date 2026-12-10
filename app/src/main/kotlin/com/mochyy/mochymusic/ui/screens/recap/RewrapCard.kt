// the year on one card to share: your avatar, minutes or play count, top 3 songs, top 3 artists with plays, top 3 albums, and the rewrap mark — swipeable between minutes and times

package com.mochyy.mochymusic.ui.screens.recap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

// the concept's card frame; everything on it is scaled to the card's actual width
private const val CardW = 494f
private const val CardH = 870f

// the concept's slate, until the cover's own colour is read
private val CardSlate = Color(0xFF5B6B8F)

// how much of the card the streaked cover covers from the top, and how strongly
private const val GlowShare = 0.65f
private const val GlowAlpha = 0.72f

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
    // the card takes its colour from the top song's cover; a cover that can't be read keeps the slate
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
        modifier
            .aspectRatio(CardW / CardH)
            .drawBehind {
                val mid = base.value
                val top = lerp(mid, Color.Black, 0.24f)
                val bottom = lerp(mid, Color.Black, 0.08f)
                drawRect(Brush.verticalGradient(0f to top, 0.45f to mid, 1f to bottom))
            },
    ) {
        val density = LocalDensity.current
        val scale = constraints.maxWidth / CardW
        fun dp(v: Float): Dp = with(density) { (v * scale).toDp() }
        fun sp(v: Float): TextUnit = with(density) { (v * scale).toSp() }

        val heading = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sp(25f),
            letterSpacing = (-0.03).em,
            color = Color.White,
        )
        val line = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = sp(18f),
            letterSpacing = (-0.015).em,
            color = Color.White.copy(alpha = 0.92f),
        )
        val songs = bundle.stats.topSongs.take(3)
        val artists = bundle.stats.topArtists.take(3)
        val albums = bundle.extras.topAlbums.take(3)

        CardGlow(cover) { base.value }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = dp(38f), vertical = dp(34f)),
        ) {
            // top row: circular user avatar on the left, greeting on the top-right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                UserAvatar(
                    uri = profilePicUri,
                    name = name,
                    size = dp(96f),
                    initialSize = sp(40f),
                )
                Spacer(Modifier.width(dp(12f)))
                Text(
                    text = if (name.isEmpty()) {
                        stringResource(R.string.rw_card_greeting_anon)
                    } else {
                        stringResource(R.string.rw_card_greeting, name)
                    },
                    style = line.copy(fontSize = sp(15f), color = Color.White.copy(alpha = 0.85f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = dp(4f)),
                )
            }

            Spacer(Modifier.height(dp(18f)))

            // hero stat number + 2-line sentence
            val statTextSize = statSizeFor(statValue)
            Text(
                text = statValue,
                style = heading.copy(
                    fontSize = sp(statTextSize),
                    lineHeight = sp(statTextSize * 0.96f),
                    letterSpacing = (-0.045).em,
                ),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(dp(4f)))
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
                    fontSize = sp(14.5f),
                    fontWeight = FontWeight.Normal,
                    lineHeight = sp(19f),
                    color = Color.White.copy(alpha = 0.78f),
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // top 3 songs
            if (songs.isNotEmpty()) {
                Spacer(Modifier.height(dp(26f)))
                Text(stringResource(R.string.rw_card_top_songs), style = heading)
                Spacer(Modifier.height(dp(11f)))
                songs.forEachIndexed { i, song ->
                    if (i > 0) Spacer(Modifier.height(dp(9f)))
                    CardRow(
                        picture = song.thumbnailUrl,
                        round = false,
                        text = "${i + 1}. ${song.title}",
                        style = line,
                        dot = dp(26f),
                        gap = dp(12f),
                        corner = dp(6f),
                    )
                }
            }

            // top 3 artists with play count
            if (artists.isNotEmpty()) {
                Spacer(Modifier.height(dp(24f)))
                Text(
                    text = stringResource(R.string.rw_card_and_also),
                    style = line.copy(
                        fontSize = sp(13.5f),
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.72f),
                    ),
                )
                Text(stringResource(R.string.rw_card_top_artists), style = heading)
                Spacer(Modifier.height(dp(11f)))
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
                        dot = dp(26f),
                        gap = dp(12f),
                        corner = dp(13f),
                    )
                }
            }

            // top 3 albums in a horizontal row
            if (albums.isNotEmpty()) {
                Spacer(Modifier.height(dp(26f)))
                Text(stringResource(R.string.rw_card_top_albums), style = heading)
                Spacer(Modifier.height(dp(12f)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dp(14f)),
                ) {
                    albums.forEach { album ->
                        Column(Modifier.weight(1f)) {
                            RecapArtwork(
                                url = album.coverUrl,
                                decodePx = ArtSmall,
                                shape = RoundedCornerShape(dp(16f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                            Spacer(Modifier.height(dp(7f)))
                            Text(
                                text = album.title,
                                style = line.copy(fontSize = sp(13.5f), fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            album.artist?.let {
                                Text(
                                    text = it,
                                    style = line.copy(
                                        fontSize = sp(11.5f),
                                        fontWeight = FontWeight.Normal,
                                        color = Color.White.copy(alpha = 0.65f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat((3 - albums.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // bottom-right mark + 2-digit year
            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dp(8f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mochy_mark),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(dp(23f), dp(25f)),
                )
                Text(
                    text = (bundle.year % 100).toString().padStart(2, '0'),
                    style = heading.copy(
                        fontSize = sp(26f),
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.03).em,
                        color = Color.White.copy(alpha = 0.65f),
                    ),
                )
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

// the top song's cover streaked sideways across the top of the card, fading into the card's colour
@Composable
private fun CardGlow(picture: String?, base: () -> Color) {
    if (picture == null) return
    val context = LocalContext.current
    val streak by produceState<ImageBitmap?>(null, picture) {
        value = loadCardStreak(context, picture)?.asImageBitmap()
    }
    val shown = animateFloatAsState(if (streak != null) 1f else 0f, tween(500), label = "rewrapCardGlow")
    val image = streak ?: return
    Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(GlowShare)
            // the picture and its fade each drawn at the glow's alpha, no layer of their own
            .graphicsLayer {
                alpha = shown.value * GlowAlpha
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithContent {
                drawContent()
                val tone = base()
                drawRect(
                    Brush.verticalGradient(
                        0f to lerp(tone, Color.Black, 0.28f).copy(alpha = 0.25f),
                        0.55f to tone.copy(alpha = 0.65f),
                        1f to tone,
                    ),
                )
            },
    )
}

// the cover's colour at about the concept slate's lightness and a little calmer, darkened until white text stays readable on it
private fun cardTone(main: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(main.toArgb(), hsl)
    // a grey cover stays grey instead of getting a made-up hue
    if (hsl[1] >= 0.08f) hsl[1] = (hsl[1] * 0.8f).coerceIn(0.16f, 0.5f)
    hsl[2] = 0.46f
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

/** the year card in a sheet, swipeable between minutes listened and times listened, exporting whichever card is in front */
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
            .padding(bottom = 14.dp),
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

        Spacer(Modifier.height(16.dp))

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val screenH = LocalConfiguration.current.screenHeightDp.dp
            val maxCardH = (screenH * 0.76f - 150.dp).coerceAtLeast(240.dp)
            val cardWidth = minOf(maxWidth * 0.76f, 310.dp, maxCardH * (CardW / CardH))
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
                        }
                        .clip(RoundedCornerShape(26.dp)),
                ) {
                    RewrapShareCard(
                        bundle = bundle,
                        mode = mode,
                        modifier = Modifier
                            .fillMaxWidth()
                            // recorded inside the rounding, so the shared picture keeps its square corners
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            },
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Box(Modifier.padding(horizontal = 24.dp)) {
            SheetPillButton(
                text = stringResource(if (busy) R.string.rw_card_sharing else R.string.rw_card_share),
                enabled = !busy,
                onClick = {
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
            )
        }

        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(it), color = Color.White.copy(alpha = 0.6f), fontFamily = InterFontFamily, fontSize = 13.sp)
        }
    }
}
