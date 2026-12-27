// ArtistListCard.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.resize

private val ArtistCardOuterShape by squarable { RoundedCornerShape(20.dp) }
private val ArtistCardTileShape by squarable { RoundedCornerShape(16.dp) }

@Composable
fun ArtistListCard(
    group: ArtistGroup,
    onClick: () -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tintCovers = remember(group) {
        listOfNotNull(group.artistThumbnailUrl) + group.items.take(2).mapNotNull { it.thumbnail }
    }
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier
            .width(276.dp)
            .height(344.dp)
            .clip(ArtistCardOuterShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .coverTintBackground(tintCovers, seed = group.artistName)
        )

        Column(modifier = Modifier.fillMaxSize()) {

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(placeholderColor),
                ) {
                    if (group.artistThumbnailUrl != null) {
                        AsyncImage(
                            model = group.artistThumbnailUrl.resize(256, 256),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.lookCover().fillMaxSize(),
                        )
                    } else {
                        AlbumGradient(thumbnailUrl = null, modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = stringResource(R.string.pc_hero_similar_to),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                    Text(
                        text = group.artistName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        fontSize = 24.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .padding(start = 24.dp)
                    .wrapContentWidth(unbounded = true, align = Alignment.Start)
            ) {
                group.items.take(3).forEach { item ->
                    Box(
                        modifier = Modifier
                            .requiredSize(96.dp)
                            .clip(ArtistCardTileShape)
                            .background(placeholderColor)
                    ) {
                        val url = item.thumbnail
                        if (url != null) {
                            AsyncImage(
                                model = url.resize(300, 300),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.lookCover().fillMaxSize(),
                            )
                        } else {
                            AlbumGradient(thumbnailUrl = null, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .padding(start = 24.dp)
                    .offset(y = 20.dp)
                    .wrapContentWidth(unbounded = true, align = Alignment.Start)
            ) {
                group.items.drop(3).take(2).forEach { item ->
                    Box(
                        modifier = Modifier
                            .requiredSize(160.dp)
                            .clip(CircleShape)
                            .background(placeholderColor)
                    ) {
                        val url = item.thumbnail
                        if (url != null) {
                            AsyncImage(
                                model = url.resize(480, 480),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.lookCover().fillMaxSize(),
                            )
                        } else {
                            AlbumGradient(thumbnailUrl = null, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}
