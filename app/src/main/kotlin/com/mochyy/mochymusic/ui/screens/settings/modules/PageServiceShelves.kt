// rows of covers from the module that picks home's music, on a page that would otherwise only show the catalog's

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.viewmodels.ServiceShelvesViewModel

/** one cover of a shelf, whatever it stands for; tapping it plays it */
@Immutable
private class ServiceCard(val key: String, val title: String, val subtitle: String?, val art: String?, val play: (PlayerConnection) -> Unit)

@Composable
internal fun PageServiceShelves(shelves: List<IntegrationShelf>, viewModel: ServiceShelvesViewModel, cardWidth: Dp, edgePad: Dp) {
    val connection = LocalPlayerConnection.current
    val busy by viewModel.busy.collectAsState()
    shelves.forEach { shelf ->
        val cards = remember(shelf, viewModel) { cardsOf(shelf, viewModel) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.padding(horizontal = edgePad)) { ShelfHeader(title = shelf.title) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = edgePad),
                horizontalArrangement = Arrangement.spacedBy(LocalShelfLook.current.gap),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(cards, key = { it.key }, contentType = { "card" }) { card ->
                    ServiceCoverCard(card, cardWidth, isBusy = busy != null && card.key.endsWith("/$busy")) { connection?.let(card.play) }
                }
            }
        }
    }
}

private fun cardsOf(shelf: IntegrationShelf, viewModel: ServiceShelvesViewModel): List<ServiceCard> = buildList {
    shelf.albums.forEach { album -> add(ServiceCard("album/${album.id}", album.name, album.artist, album.artworkUrl) { viewModel.play(album, it) }) }
    shelf.playlists.forEach { list -> add(ServiceCard("playlist/${list.id}", list.name, list.ownerName ?: list.description, list.artworkUrl) { viewModel.play(list, it) }) }
    shelf.tracks.forEachIndexed { index, track -> add(ServiceCard("song/${shelf.id}:$index", track.title, track.artist, track.artworkUrl) { viewModel.play(shelf, index, it) }) }
}.distinctBy { it.key }.take(MostCards)

@Composable
private fun ServiceCoverCard(card: ServiceCard, width: Dp, isBusy: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(width).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(ExactCornerShape(LocalShelfLook.current.cover ?: 10.dp)).background(Color.White.copy(alpha = 0.06f))) {
            AsyncImage(
                model = rememberBoundedImageRequest(card.art, 360),
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isBusy) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
        ShelfWords(card.title, card.subtitle)
    }
}

private const val MostCards = 24
