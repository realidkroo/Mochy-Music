// compact rewrap promo pill banner for library and mochy page: animated sharp wavey 2-color gradient derived from your top 2 rewrap covers

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.rememberLabTime
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.screens.recap.RecapPalette
import com.mochyy.mochymusic.ui.screens.recap.RecapPalettes
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.resize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val BannerShape by squarable { RoundedCornerShape(24.dp) }
private val CoverCardShape by squarable { RoundedCornerShape(14.dp) }
private val FallbackColorA = Color(0xFF537B8C)
private val FallbackColorB = Color(0xFF2E4F5E)
private val BackCoverBlank = Color(0xFFE5E3E1)
private val FrontCoverBlank = Color(0xFFD5B9B9)

// compact rewrap pill banner with 2-color animated sharp wavey gradient and peeking tilted covers
@Composable
fun RewrapPillBanner(
    card: RewrapHeroCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cover1 = remember(card) { card.covers.getOrNull(0) }
    val cover2 = remember(card) { card.covers.getOrNull(1) ?: cover1 }
    val shortYear = remember(card.year) { (card.year % 100).toString().padStart(2, '0') }

    // extracts two readable contrasting tones off-main-thread from the top two rewrap covers
    val colors by produceState(initialValue = FallbackColorA to FallbackColorB, cover1, cover2) {
        val p1 = cover1?.let { RecapPalettes.extract(context, it) }
        val p2 = cover2?.let { RecapPalettes.extract(context, it) }
        val c1 = p1?.takeIf { it !== RecapPalette.Fallback }?.let { tuneBannerTone(it.c1, 0.44f) } ?: FallbackColorA
        val raw2 = p2?.takeIf { it !== RecapPalette.Fallback }?.let { tuneBannerTone(it.c0, 0.34f) }
        val c2 = when {
            raw2 != null && hueDistance(c1, raw2) >= 24f -> raw2
            p1 != null && p1 !== RecapPalette.Fallback -> shiftBannerPartner(tuneBannerTone(p1.c2, 0.32f), c1)
            else -> FallbackColorB
        }
        value = c1 to c2
    }

    val colorA by animateColorAsState(colors.first, tween(480), label = "rewrapBannerA")
    val colorB by animateColorAsState(colors.second, tween(480), label = "rewrapBannerB")

    // pauses frame ticks automatically whenever scrolled off screen or app is in background
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held, moving = { true })

    val interaction = remember { MutableInteractionSource() }
    val backBlank = remember { ColorPainter(BackCoverBlank) }
    val frontBlank = remember { ColorPainter(FrontCoverBlank) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(94.dp)
            .pressBounce(interaction, pressedScale = 0.97f)
            .clip(BannerShape)
            .trackOnScreen(onScreen)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .loopPaint {
                // allocate wave paths once per size change so frame ticks allocate zero objects
                val wave1 = Path()
                val wave2 = Path()
                val ridge = Path()
                val steps = 28

                val paint: DrawScope.() -> Unit = {
                    val w = size.width
                    val h = size.height
                    val t = time.value

                    val deepA = lerp(colorA, Color.Black, 0.18f)
                    val deepB = lerp(colorB, Color.Black, 0.24f)
                    val brightA = lerp(colorA, Color.White, 0.14f)
                    val brightB = lerp(colorB, Color.White, 0.10f)

                    // crisp diagonal base gradient between both cover tones
                    drawRect(
                        Brush.linearGradient(
                            0f to brightA,
                            0.52f to lerp(colorA, colorB, 0.45f),
                            1f to deepB,
                            start = Offset(0f, 0f),
                            end = Offset(w, h),
                        ),
                    )

                    // first animated sharp-crested wave ribbon sweeping smoothly across the banner
                    wave1.rewind()
                    ridge.rewind()
                    val stepX = w / steps
                    for (i in 0..steps) {
                        val x = i * stepX
                        val u = i.toFloat() / steps
                        // combining fundamental + sharpened second harmonic gives a sleek kinetic ridge
                        val phase1 = u * 2.15f * PI.toFloat() - t * 0.85f
                        val s1 = sin(phase1)
                        val sharp1 = s1 + 0.34f * sin(phase1 * 2f + 0.4f)
                        val y = h * (0.44f + 0.18f * u) + sharp1 * h * 0.18f
                        if (i == 0) {
                            wave1.moveTo(0f, h)
                            wave1.lineTo(x, y)
                            ridge.moveTo(x, y)
                        } else {
                            wave1.lineTo(x, y)
                            ridge.lineTo(x, y)
                        }
                    }
                    wave1.lineTo(w, h)
                    wave1.close()

                    drawPath(
                        path = wave1,
                        brush = Brush.linearGradient(
                            0f to brightB.copy(alpha = 0.72f),
                            0.65f to deepB.copy(alpha = 0.86f),
                            1f to deepA.copy(alpha = 0.68f),
                            start = Offset(0f, h * 0.15f),
                            end = Offset(w, h),
                        ),
                    )
                    // delicate crisp highlight tracing the first wave's crest
                    drawPath(
                        path = ridge,
                        color = Color.White.copy(alpha = 0.12f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // second counter-moving sharp wave band for depth and dual-color contrast
                    wave2.rewind()
                    for (i in 0..steps) {
                        val x = i * stepX
                        val u = i.toFloat() / steps
                        val phase2 = u * 1.85f * PI.toFloat() + t * 0.62f + 1.4f
                        val sharp2 = sin(phase2) - 0.30f * sin(phase2 * 2f)
                        val y = h * (0.72f - 0.20f * u) + sharp2 * h * 0.16f
                        if (i == 0) {
                            wave2.moveTo(0f, h)
                            wave2.lineTo(x, y)
                        } else {
                            wave2.lineTo(x, y)
                        }
                    }
                    wave2.lineTo(w, h)
                    wave2.close()

                    drawPath(
                        path = wave2,
                        brush = Brush.linearGradient(
                            0f to colorA.copy(alpha = 0.48f),
                            0.55f to lerp(colorA, brightB, 0.55f).copy(alpha = 0.58f),
                            1f to deepB.copy(alpha = 0.74f),
                            start = Offset(w * 0.15f, h * 0.25f),
                            end = Offset(w, h),
                        ),
                    )

                    // soft left scrim keeps title text crisp against bright covers
                    drawRect(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.16f),
                            0.55f to Color.Transparent,
                        ),
                    )
                }
                paint
            },
    ) {
        // peeking tilted cover cards anchored to the bottom-right corner
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp),
        ) {
            AsyncImage(
                model = cover1?.resize(240, 240),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = backBlank,
                error = backBlank,
                fallback = backBlank,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-42).dp, y = 14.dp)
                    .size(72.dp)
                    .graphicsLayer { rotationZ = -7f }
                    .clip(CoverCardShape)
                    .background(BackCoverBlank),
            )
            AsyncImage(
                model = cover2?.resize(240, 240),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = frontBlank,
                error = frontBlank,
                fallback = frontBlank,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = 18.dp)
                    .size(68.dp)
                    .graphicsLayer { rotationZ = 4f }
                    .clip(CoverCardShape)
                    .background(FrontCoverBlank),
            )
        }

        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxSize()
                .padding(start = 20.dp, end = 132.dp),
        ) {
            Text(
                text = stringResource(R.string.rw_banner_title, shortYear),
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    lineHeight = 25.sp,
                    letterSpacing = (-0.04).em,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.rw_banner_subtitle),
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    letterSpacing = (-0.02).em,
                    color = Color.White.copy(alpha = 0.80f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun tuneBannerTone(color: Color, targetLightness: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    if (hsl[1] >= 0.08f) hsl[1] = hsl[1].coerceIn(0.28f, 0.62f)
    hsl[2] = targetLightness
    var argb = ColorUtils.HSLToColor(hsl)
    while (ColorUtils.calculateLuminance(argb) > 0.20 && hsl[2] > 0.22f) {
        hsl[2] -= 0.03f
        argb = ColorUtils.HSLToColor(hsl)
    }
    return Color(argb)
}

private fun hueDistance(a: Color, b: Color): Float {
    val ha = FloatArray(3).also { ColorUtils.colorToHSL(a.toArgb(), it) }
    val hb = FloatArray(3).also { ColorUtils.colorToHSL(b.toArgb(), it) }
    if (ha[1] < 0.08f || hb[1] < 0.08f) return 0f
    val diff = abs(ha[0] - hb[0])
    return minOf(diff, 360f - diff)
}

private fun shiftBannerPartner(base: Color, primary: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(primary.toArgb(), hsl)
    val partner = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), partner)
    if (hsl[1] >= 0.08f) {
        partner[0] = (hsl[0] + 42f) % 360f
        partner[1] = (hsl[1] * 0.9f).coerceIn(0.26f, 0.58f)
    }
    partner[2] = 0.30f
    return Color(ColorUtils.HSLToColor(partner))
}
