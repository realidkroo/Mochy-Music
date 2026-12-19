// the module store's floating layer: back button and account pill, the search circle that rides beside "categories" and slides up to the bar, the chips that stick under it, and the progressive blur behind them once they do

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.KeyboardActions
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.browser.FeedPerson
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.ProgressiveGlassBackground
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.scrollEdgeFade

internal val StorePadding = 20.dp
internal val StoreChipsHeight = 32.dp
// between the status bar and the chips once they've stuck at the top
private val StoreStuckGap = 10.dp
// the search field under the all modules title
private val StoreSearchHeight = 46.dp
// how far the blur runs past the stuck chips before it fades out
private val StoreBlurTail = 30.dp

internal const val CategoriesKey = "categories"
internal const val ChipsKey = "chips"

/** where the list's first row, the store's own header, starts */
internal fun storeContentTop(statusTop: Dp): Dp = statusTop + 16.dp

private fun stuckChipsTop(statusTop: Dp): Dp = statusTop + StoreStuckGap

// where a row of the list sits from the page's top right now, or null when it isn't on screen
private fun LazyListState.topOf(key: Any): Int? {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return null
    return item.offset - info.viewportStartOffset
}

// true once the row at this index has gone up past the top of the screen
private fun LazyListState.scrolledPast(index: Int): Boolean = layoutInfo.visibleItemsInfo.firstOrNull()?.let { it.index > index } ?: false

/** 0 to 1 once the list has moved off the top, for the blur and dark fade behind the bar like home's */
@Composable
internal fun rememberVeil(list: LazyListState): State<Float> {
    val scrolled by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    return animateFloatAsState(if (scrolled) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "veil")
}

/** what floats over the store's list: the chips once they stick at the top, and the blur behind them; [showStore] is false while there's only a message on screen */
@Composable
internal fun StoreChrome(
    statusTop: Dp,
    glass: GlassState,
    list: LazyListState,
    chipsIndex: Int,
    veil: State<Float>,
    showStore: Boolean,
    categories: List<String>,
    category: String?,
    onCategory: (String?) -> Unit,
) {
    if (!showStore) return
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        StoreBlur(glass, veil, height = stuckChipsTop(statusTop) + StoreChipsHeight + StoreBlurTail)
        val stuckPx = with(density) { stuckChipsTop(statusTop).roundToPx() }
        StoreChips(
            categories = categories,
            selected = category,
            onSelect = onCategory,
            // sits on its slot in the list until that reaches the top, then stays put there
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                layout(placeable.width, placeable.height) {
                    val slot = list.topOf(ChipsKey)
                    val y = when {
                        list.scrolledPast(chipsIndex) -> stuckPx
                        slot != null -> maxOf(slot, stuckPx)
                        else -> constraints.maxHeight
                    }
                    placeable.place(0, y)
                }
            },
        )
    }
}

/** the store's own header like the concept: the mochy mark over a big "Store", and the signed-in person's picture across from it */
@Composable
internal fun StoreTitle(person: FeedPerson?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = StorePadding).padding(bottom = 22.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_mochy_mark), contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            Text(
                stringResource(R.string.module_store_title),
                color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1.6).sp,
            )
        }
        if (person != null && person.name.isNotBlank()) StoreAvatar(person)
    }
}

// the person's discord picture in a plain circle, or their first letter when they have none
@Composable
private fun StoreAvatar(person: FeedPerson) {
    val description = stringResource(R.string.module_browser_account, person.name)
    if (person.avatar != null) {
        AsyncImage(model = person.avatar, contentDescription = description, modifier = Modifier.padding(bottom = 4.dp).size(50.dp).clip(CircleShape).background(BrowserCard))
    } else {
        Box(Modifier.padding(bottom = 4.dp).size(50.dp).clip(CircleShape).background(BrowserCard), contentAlignment = Alignment.Center) {
            Text(person.name.take(1).uppercase(), color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
    }
}

/** the search field under the all modules title, always open like the concept's */
@Composable
internal fun StoreSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier.fillMaxWidth().height(StoreSearchHeight).clip(RoundedCornerShape(StoreSearchHeight / 2)).background(BrowserCard).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.search_outline), contentDescription = null, tint = BrowserSoft, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.module_browser_search), color = BrowserSoft, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                painterResource(R.drawable.close), stringResource(R.string.module_store_close_search), tint = Color.White,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { onQuery("") },
            )
        }
    }
}

// the blur and dark fade behind the bar and the stuck chips, there once the list moves; the list is only captured while it shows
@Composable
private fun StoreBlur(glass: GlassState, veil: State<Float>, height: Dp) {
    Box(Modifier.fillMaxWidth().height(height).graphicsLayer { alpha = veil.value }) {
        ProgressiveGlassBackground(
            state = glass,
            maxBlurRadius = { 40f * veil.value },
            foundationColor = Color.Black.copy(alpha = 0.55f),
            direction = BlurDirection.BottomToTop,
            steps = 3,
            modifier = Modifier.fillMaxSize(),
        )
        // the top darkens so the status bar and buttons stay readable over a bright banner
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val scrim = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.45f to Color.Black.copy(alpha = 0.35f), 1f to Color.Transparent)
                onDrawBehind { drawRect(scrim) }
            },
        )
    }
}

/** all, then every tag of the forum, the way discord's flair names them */
@Composable
private fun StoreChips(categories: List<String>, selected: String?, onSelect: (String?) -> Unit, modifier: Modifier) {
    val scroll = rememberScrollState()
    Row(
        modifier.fillMaxWidth().height(StoreChipsHeight).scrollEdgeFade(scroll, 28.dp).horizontalScroll(scroll).padding(horizontal = StorePadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StoreChip(stringResource(R.string.module_browser_all), selected == null) { onSelect(null) }
        categories.forEach { name -> StoreChip(name, selected == name) { onSelect(name) } }
    }
}

@Composable
private fun StoreChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(StoreChipsHeight)
            .clip(RoundedCornerShape(StoreChipsHeight / 2))
            .background(if (on) BrowserChipOn else BrowserCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (on) Color.White else BrowserSoft, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}
