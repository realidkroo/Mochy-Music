// the sheet a carried pile lands on once it's dropped on a playlist: the covers, where they're going, and one button to add them

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable

private val PileCover = 92.dp
private val PileShape by squarable { RoundedCornerShape(12.dp) }
private val PileBacking = Color(0xFF3A3A3D)

/** [onClosed] runs however the sheet goes away, after [onAdd] too */
fun PopupSheetState.showSongDropSheet(
    pile: List<Pair<Any, String?>>,
    count: Int,
    playlist: Playlist,
    onAdd: () -> Unit,
    onClosed: () -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(onClosed = onClosed) {
        SongDropContent(pile, count, playlist.playlist.name) {
            onAdd()
            sheet?.dismiss()
        }
    }
}

//kalo ngebug salahin prabowo kontol
@Composable
private fun SongDropContent(pile: List<Pair<Any, String?>>, count: Int, name: String, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SheetPile(pile, Modifier.padding(top = 6.dp, bottom = 20.dp))
        Text(
            stringResource(R.string.song_drop_title, name),
            color = SearchColors.Primary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(pluralStringResource(R.plurals.n_song, count, count), color = SearchColors.Secondary, fontSize = 14.sp)
        Spacer(Modifier.height(SheetHeaderGap))
        SheetPillButton(text = stringResource(R.string.song_drop_add), onClick = onAdd)
    }
}

// the same pile the finger carried, each cover leaning its own way, springing out one after another as the sheet opens
@Composable
private fun SheetPile(pile: List<Pair<Any, String?>>, modifier: Modifier) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    Box(modifier.size(PileCover + 24.dp), contentAlignment = Alignment.Center) {
        pile.forEachIndexed { index, (key, url) ->
            val depth = pile.lastIndex - index
            val lean = leanOf(key) * (if (depth == 0) 0.4f else 1f)
            val shift = shiftOf(key)
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(PileCover)
                    .graphicsLayer {
                        // the lower covers fan out a beat after the top one
                        val grown = (appear.value - depth * 0.12f).coerceAtLeast(0f) / (1f - depth * 0.12f)
                        val spread = if (depth == 0) 0.35f else 1f
                        translationX = (shift.x * spread + depth * 2f).dp.toPx() * grown
                        translationY = (shift.y * spread + depth * 3f).dp.toPx() * grown
                        rotationZ = lean * grown
                        val size = (1f - depth * 0.035f) * (0.7f + 0.3f * grown)
                        scaleX = size
                        scaleY = size
                        shadowElevation = 8.dp.toPx()
                        shape = PileShape
                        clip = true
                    }
                    .background(PileBacking),
            )
        }
    }
}
