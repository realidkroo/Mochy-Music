// a row lying straight on a page, with nothing behind it but a thin line underneath: the library's own lists, its rows and its lists' titles

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.FlatRowLook
import com.mochyy.mochymusic.ui.theme.lookIcon
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FlatRow(
    look: FlatRowLook,
    title: String,
    subtitle: String?,
    line: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    ink: Color = Color.White,
    // a favourite's star hangs in the margin so the covers stay in line
    starred: Boolean = false,
    explicit: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    lead: @Composable () -> Unit,
) {
    val words = look.thumb + look.gap
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .reachRight(look.reach)
            .fillMaxWidth()
            .heightIn(min = look.height)
            .drawBehind {
                if (line) drawLine(FlatLine, Offset(words.toPx(), size.height), Offset(size.width + look.lineOut.toPx(), size.height), 0.5.dp.toPx())
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(look.thumb).then(if (starred) Modifier.marginStar() else Modifier)) { lead() }
        Spacer(Modifier.width(look.gap))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = look.size.sp, lineHeight = (look.size * 1.2f).sp,
                    color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (explicit) Icon(lookIcon(R.drawable.explicit), contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(start = 5.dp).size(15.dp))
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle, fontFamily = InterFontFamily, fontSize = look.subSize.sp, lineHeight = (look.subSize * 1.2f).sp,
                    color = LabColors.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (look.chevron) {
            Spacer(Modifier.width(8.dp))
            Icon(lookIcon(R.drawable.navigate_next), contentDescription = null, tint = Color.White.copy(alpha = 0.36f), modifier = Modifier.size(20.dp).offset(x = 3.dp))
        }
    }
}

/** the picture at a row's start, or its icon on a quiet tile when there's no picture */
@Composable
internal fun FlatThumb(cover: Any?, icon: Int, size: Dp, corner: Dp, round: Boolean, modifier: Modifier = Modifier) {
    FlatCover(cover, icon, modifier.size(size).clip(if (round) CircleShape else ExactCornerShape(corner)), size * 0.42f)
}

/** the picture itself, its size and corners already on [modifier] */
@Composable
internal fun FlatCover(cover: Any?, icon: Int, modifier: Modifier, iconSize: Dp = 34.dp) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.background(LabColors.Row)) {
        if (cover != null) {
            AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(lookIcon(icon), contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(iconSize))
        }
    }
}

/** the three dots at a song row's end */
@Composable
internal fun RowDots(onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick)) {
        Icon(lookIcon(R.drawable.more_vert), contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
    }
}

/** lets a row run a little past the page's right edge, so its arrow lines up with the buttons at the top */
internal fun Modifier.reachRight(by: Dp): Modifier = if (by <= 0.dp) this else layout { measurable, constraints ->
    val more = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + more, maxWidth = constraints.maxWidth + more))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
}

private fun Modifier.marginStar(): Modifier = drawBehind {
    drawStar(center = Offset(-10.dp.toPx(), size.height / 2f), radius = 4.6.dp.toPx(), color = FavouriteStar)
}

internal val FlatLine = Color.White.copy(alpha = 0.2f)
internal val FavouriteStar = Color(0xFFFFD54A)
