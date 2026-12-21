// a store ranking on its own page, trending, most downloaded or any other: the leader big at the top, then each type's top three, each card sliding over to its previews, with the type's full ranked list behind view rank

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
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

const val ModuleRankingRoutePattern = "module_store_ranking/{chart}"

fun moduleRankingRoute(chart: StoreChart) = "module_store_ranking/${chart.wire}"

// every type gets its section when the ranking has any of it, in the order the concept lists them
private val RankKinds = listOf(FeedKind.Look, FeedKind.Player, FeedKind.Source, FeedKind.Other)
private const val PerSection = 3
private val HeroHeight = 330.dp
private val HeroShade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.55f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black)
// on a tablet the cards stop growing here and the page centres
private val SlideMaxWidth = 560.dp

@Composable
fun ModuleRankingScreen(navController: NavController, chart: StoreChart, viewModel: ModuleBrowserViewModel, modules: ModulesViewModel = hiltViewModel()) {
    val page by viewModel.page.collectAsState()
    val fetching by viewModel.fetching.collectAsState()
    val entries by modules.entries.collectAsState()
    val added = remember(entries) { addedModules(entries) }
    val act = rememberStoreAdd(viewModel, modules, navController)
    val open = remember(navController) { { module: FeedModule -> navController.navigate(moduleStoreRoute(module.id)) } }
    val store = page as? FeedResult.Modules
    val ranking = remember(store, chart) { store?.chartList(chart).orEmpty() }
    // each type's part of the ranking, worked out once per list and not per frame
    val sections = remember(ranking) {
        RankKinds.map { kind -> kind to ranking.filter { it.kind == kind }.take(PerSection) }.filter { it.second.isNotEmpty() }
    }
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val slideWidth = min(LocalConfiguration.current.screenWidthDp.dp, SlideMaxWidth)
    val trend = chart == StoreChart.Trending

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "hero", contentType = "hero") { RankingHero(chart, ranking.firstOrNull(), statusTop) }
            if (store != null && sections.isEmpty()) {
                item(key = "nothing", contentType = "note") {
                    BrowserNote(
                        null,
                        stringResource(if (trend) R.string.module_store_trending_nothing else R.string.module_chart_empty),
                        Modifier.padding(horizontal = StorePadding),
                    )
                }
            }
            sections.forEach { (kind, list) ->
                item(key = "title-${kind.name}", contentType = "title") {
                    SectionTitle(chart, kind, Modifier.widthIn(max = slideWidth), onRank = { navController.navigate(moduleChartRoute(chart, kind)) })
                }
                items(list, key = { "${kind.name}-${it.id}" }, contentType = { "slide" }) { module ->
                    ModuleSlide(
                        module, actionFor(module, added), fetching == module.id, open, act,
                        screenWidth = slideWidth,
                        modifier = Modifier.widthIn(max = slideWidth).padding(bottom = 14.dp),
                        trend = trend,
                    )
                }
            }
        }
    }
}

// the ranking's leader as a big banner, with the ranking's name and where it comes from over its foot
@Composable
private fun RankingHero(chart: StoreChart, leader: FeedModule?, statusTop: Dp) {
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
                stringResource(chart.label),
                color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-1.2).sp,
            )
            Text(
                stringResource(chart.blurb),
                color = Color.White.copy(alpha = 0.85f), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp,
                modifier = Modifier.widthIn(max = 340.dp),
            )
        }
    }
}

// "most downloaded in themes" with its view rank pill
@Composable
private fun SectionTitle(chart: StoreChart, kind: FeedKind, modifier: Modifier, onRank: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = StorePadding).padding(top = 24.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.module_store_chart_in, stringResource(chart.label), stringResource(kind.storeLabel)),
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
}
