// the store's trending page: the week's leader big at the top, then this week's most added of each type as a row of cards, each with its ranked list

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.browser.FeedKind
import com.mochyy.mochymusic.modules.browser.FeedModule
import com.mochyy.mochymusic.modules.browser.FeedResult
import com.mochyy.mochymusic.modules.browser.StoreChart
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.ModuleBrowserViewModel
import com.mochyy.mochymusic.viewmodels.ModulesViewModel

const val ModuleTrendingRoute = "module_store_trending"

// the types the page has rows for, in the order the concept lists them
private val TrendKinds = listOf(FeedKind.Look, FeedKind.Player, FeedKind.Source)
private const val PerRow = 10
private val HeroHeight = 330.dp
private val HeroShade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.55f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black)
private val CardPeek = 72.dp
private val CardMaxWidth = 420.dp

@Composable
fun ModuleTrendingScreen(navController: NavController, viewModel: ModuleBrowserViewModel, modules: ModulesViewModel = hiltViewModel()) {
    val page by viewModel.page.collectAsState()
    val fetching by viewModel.fetching.collectAsState()
    val entries by modules.entries.collectAsState()
    val added = remember(entries) { addedModules(entries) }
    val act = rememberStoreAdd(viewModel, modules, navController)
    val open = remember(navController) { { module: FeedModule -> navController.navigate(moduleStoreRoute(module.id)) } }
    val store = page as? FeedResult.Modules
    // each type's part of the week's list, worked out once per list and not per frame
    val sections = remember(store) {
        val week = store?.trending.orEmpty()
        TrendKinds.map { kind -> kind to week.filter { it.kind == kind }.take(PerRow) }.filter { it.second.isNotEmpty() }
    }
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val cardWidth = min(LocalConfiguration.current.screenWidthDp.dp - StorePadding - CardPeek, CardMaxWidth)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 140.dp)) {
            item(key = "hero", contentType = "hero") { TrendingHero(store?.trending?.firstOrNull(), statusTop) }
            if (store != null && sections.isEmpty()) {
                item(key = "nothing", contentType = "note") {
                    BrowserNote(null, stringResource(R.string.module_store_trending_nothing), Modifier.padding(horizontal = StorePadding))
                }
            }
            items(sections, key = { it.first.name }, contentType = { "section" }) { (kind, list) ->
                TrendingSection(
                    kind = kind,
                    modules = list,
                    cardWidth = cardWidth,
                    added = added,
                    fetching = fetching,
                    onOpen = open,
                    onAction = act,
                    onRank = { navController.navigate(moduleChartRoute(StoreChart.Trending, kind)) },
                )
            }
        }
        BackButton(onClick = { navController.navigateUp() })
    }
}

// the week's leader as a big banner with the page's name over its foot
@Composable
private fun TrendingHero(leader: FeedModule?, statusTop: Dp) {
    Box(Modifier.fillMaxWidth().height(HeroHeight + statusTop)) {
        AsyncImage(
            model = storeArtModel(leader?.banner ?: leader?.icon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(HeroShade))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = StorePadding).padding(bottom = 18.dp)) {
            Text(
                stringResource(R.string.module_store_trending),
                color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-1.2).sp,
            )
            Text(
                stringResource(R.string.module_chart_trending_blurb),
                color = Color.White.copy(alpha = 0.85f), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp,
                modifier = Modifier.widthIn(max = 340.dp),
            )
        }
    }
}

// "trending in themes" with its view rank pill, then the week's cards for that type
@Composable
private fun TrendingSection(
    kind: FeedKind,
    modules: List<FeedModule>,
    cardWidth: Dp,
    added: AddedModules,
    fetching: String?,
    onOpen: (FeedModule) -> Unit,
    onAction: (FeedModule) -> Unit,
    onRank: () -> Unit,
) {
    Column(Modifier.padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = StorePadding).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.module_store_chart_in, stringResource(R.string.module_store_trending), stringResource(kind.storeLabel)),
                color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.5).sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.module_store_view_rank),
                color = Color.White.copy(alpha = 0.85f), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(BrowserCard).clickable(onClick = onRank).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        val row = rememberLazyListState()
        LazyRow(
            state = row,
            flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
            contentPadding = PaddingValues(horizontal = StorePadding),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(modules, key = { it.id }, contentType = { "trend" }) { module ->
                FeaturedCard(module, actionFor(module, added), fetching == module.id, onOpen, onAction, Modifier.width(cardWidth), trend = true)
            }
        }
    }
}
