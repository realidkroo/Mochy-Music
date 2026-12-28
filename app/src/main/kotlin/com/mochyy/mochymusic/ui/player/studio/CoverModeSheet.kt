package com.mochyy.mochymusic.ui.player.studio

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.FullCoverMode
import com.mochyy.mochymusic.constants.FullCoverModeKey
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.player.customize.CoverRegionFraction
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.rememberEnumPreference
import kotlinx.coroutines.delay

private val TileShape = RoundedCornerShape(28.dp)
private val PhoneShape = RoundedCornerShape(16.dp)

// a phone's own shape, narrow enough for two beside each other
private const val PhoneAspect = 0.52f

// the little cover waits as a square, zooms out like the player's does and stays a while
private const val SquareForMs = 1_100L
private const val FullForMs = 1_700L

@get:StringRes
internal val FullCoverMode.labelRes: Int
    get() = when (this) {
        FullCoverMode.ADAPTIVE -> R.string.ps_cover_mode_adaptive
        FullCoverMode.ALWAYS_FULL -> R.string.ps_cover_mode_full
    }

/** the full cover's two modes, a big tile each */
@Composable
internal fun ColumnScope.CoverModeOptions() {
    var mode by rememberEnumPreference(FullCoverModeKey, FullCoverMode.ALWAYS_FULL)
    val track = LocalPlayerConnection.current?.uiState?.trackInfo?.collectAsState()?.value
    OptionSheet(stringResource(R.string.ps_cover_mode), plain = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            FullCoverMode.entries.forEach { option ->
                ModeTile(
                    option = option,
                    selected = option == mode,
                    artworkUrl = track?.thumbnailUrl,
                    onClick = { mode = option },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ModeTile(
    option: FullCoverMode,
    selected: Boolean,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val picked by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 1f, stiffness = 500f), label = "coverModePicked")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(TileShape)
            .background(lerp(MenuRowSurface, Color.White, 0.09f * picked))
            .border(2.5.dp, Color.White.copy(alpha = 0.9f * picked), TileShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 16.dp),
    ) {
        ModePhone(artworkUrl, moves = option == FullCoverMode.ADAPTIVE)
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(option.labelRes),
            color = Color.White.copy(alpha = 0.6f + 0.4f * picked),
            style = studioText(StudioType.Body, FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

// a small phone with the playing song's cover on it, a square zooming out to full and back for the adaptive one
@Composable
private fun ModePhone(artworkUrl: String?, moves: Boolean) {
    val fullness = remember(moves) { Animatable(if (moves) 0f else 1f) }
    if (moves) LaunchedEffect(fullness) {
        while (true) {
            delay(SquareForMs)
            fullness.animateTo(1f, spring(dampingRatio = 1f, stiffness = 95f))
            delay(FullForMs)
            fullness.animateTo(0f, spring(dampingRatio = 1f, stiffness = 95f))
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(PhoneAspect)
            .clip(PhoneShape)
            .background(Color(0xFF17171A))
            .damageBoundary(),
    ) {
        BlurredCoverPicture(url = artworkUrl, modifier = Modifier.fillMaxSize())
        ModeCover(artworkUrl, fullness = { fullness.value })
    }
}

@Composable
private fun ModeCover(artworkUrl: String?, fullness: () -> Float) {
    val context = LocalContext.current
    val request = remember(context, artworkUrl) { ImageRequest.Builder(context).data(artworkUrl?.resize(512, 512)).build() }
    val painter = rememberAsyncImagePainter(request)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val path = Path()
                val region = size.height * CoverRegionFraction
                val inset = size.width * 0.09f
                val side = size.width - inset * 2f
                val card = Rect(Offset(inset, (region - side) / 2f + inset / 2f), Size(side, side))
                val full = Rect(0f, 0f, size.width, region)
                val scrim = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.2f), 1f to Color.Black.copy(alpha = 0.45f))
                onDrawBehind {
                    drawRect(scrim)
                    val f = fullness()
                    val box = androidx.compose.ui.geometry.lerp(card, full, f)
                    path.rewind()
                    path.addRoundRect(RoundRect(box, CornerRadius(side * 0.07f * (1f - f))))
                    clipPath(path) {
                        val picture = maxOf(box.width, box.height)
                        translate(box.center.x - picture / 2f, box.center.y - picture / 2f) {
                            with(painter) { draw(Size(picture, picture)) }
                        }
                    }
                    drawPlayerParts(region)
                }
            },
    )
}

// the title, the seek bar and the buttons, just enough of them to read as the player
private fun DrawScope.drawPlayerParts(region: Float) {
    val left = size.width * 0.1f
    val wide = size.width - left * 2f
    val thick = size.width * 0.045f
    fun bar(y: Float, width: Float, height: Float, alpha: Float) = drawRoundRect(
        Color.White.copy(alpha = alpha),
        topLeft = Offset(left, y),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2f),
    )
    bar(region + thick * 1.1f, wide * 0.56f, thick, 0.9f)
    bar(region + thick * 2.8f, wide * 0.36f, thick * 0.7f, 0.5f)
    bar(region + thick * 5.4f, wide, thick * 0.4f, 0.3f)
    bar(region + thick * 5.4f, wide * 0.4f, thick * 0.4f, 0.9f)
    val y = region + (size.height - region) * 0.68f
    drawCircle(Color.White.copy(alpha = 0.9f), radius = thick * 1.5f, center = Offset(size.width / 2f, y))
    for (x in listOf(0.24f, 0.76f)) drawCircle(Color.White.copy(alpha = 0.6f), radius = thick * 0.95f, center = Offset(size.width * x, y))
}
