// the search field, the way out beside it and the choice of where to look, standing in the page or floating over it

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyListState
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LookGlassButton
import com.mochyy.mochymusic.ui.component.carriesLamp
import com.mochyy.mochymusic.ui.component.litBy
import com.mochyy.mochymusic.ui.component.rememberFingerLamp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.lookIcon

/** the field in its place in the list, or held still at the top once it's open and the results slide under it */
@Composable
internal fun PageSearchOver(block: PageBlock.SearchLive, page: PageContext, search: PageSearch, list: LazyListState, slot: String, top: Dp, under: GlassState?) {
    val focus = LocalFocusManager.current
    LaunchedEffect(search.open) { if (list.canScrollBackward) list.animateScrollToItem(0) }
    // a scroll through the results puts the keyboard away, the field stays
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress && search.open) focus.clearFocus() }
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val rest = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == slot }?.offset?.toFloat()
                val pinned = top.toPx()
                val y = if (rest == null) -size.height - pinned else rest + pinned
                translationY = if (search.open) maxOf(y, pinned) else y
            }
            .padding(horizontal = page.side),
    ) {
        PageSearchBar(block, page, search, under)
    }
}

/** the room the floating field takes in the list */
@Composable
internal fun PageSearchSlot(block: PageBlock.SearchLive, search: PageSearch) {
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(block.height))
        AnimatedVisibility(!search.open, enter = expandVertically(rise()), exit = shrinkVertically(rise())) { Spacer(Modifier.height(SlotFoot)) }
        AnimatedVisibility(block.showSourceSwitcher && search.open, enter = expandVertically(rise()), exit = shrinkVertically(rise())) {
            Spacer(Modifier.height(SegmentsRoom))
        }
    }
}

@Composable
internal fun PageSearchBar(block: PageBlock.SearchLive, page: PageContext, search: PageSearch, under: GlassState?) {
    val focus = LocalFocusManager.current
    val close = {
        search.wipe()
        search.source = SearchSource.Online
        search.open = false
        focus.clearFocus()
    }
    BackHandler(block.rises && search.open, close)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(block, search, Modifier.weight(1f))
            AnimatedVisibility(
                block.rises && search.open,
                enter = expandHorizontally(rise(), Alignment.Start, clip = false) + scaleIn(rise(), 0.4f) + fadeIn(rise()),
                exit = shrinkHorizontally(rise(), Alignment.Start, clip = false) + scaleOut(rise(), 0.4f) + fadeOut(rise()),
            ) {
                LookGlassButton(under, Modifier.padding(start = 12.dp).size(block.height), growsMenus = false, onClick = close) {
                    Icon(lookIcon(R.drawable.close), contentDescription = stringResource(R.string.page_search_close), tint = Color.White, modifier = Modifier.size(block.height * 0.5f))
                }
            }
        }
        val choices: @Composable () -> Unit = {
            Box(Modifier.padding(top = SegmentsGap)) {
                SegmentedPillBar(
                    items = SearchSource.entries.map { it.name to pageLabel(block.labels, it.key, it.label) },
                    selected = search.source.name,
                    onSelect = { search.source = SearchSource.valueOf(it) },
                )
            }
        }
        if (!block.rises) {
            if (block.showSourceSwitcher) choices()
            return@Column
        }
        AnimatedVisibility(
            block.showSourceSwitcher && search.open,
            enter = expandVertically(rise(), Alignment.Top, clip = false) + fadeIn(rise()),
            exit = shrinkVertically(rise(), Alignment.Top, clip = false) + fadeOut(rise()),
        ) { choices() }
    }
}

@Composable
private fun SearchField(block: PageBlock.SearchLive, search: PageSearch, modifier: Modifier) {
    val shape = RoundedCornerShape(block.corner)
    val lamp = rememberFingerLamp()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .height(block.height)
            .clip(shape)
            .background(if (block.glass) Color.White.copy(alpha = 0.11f) else Color(0xFF1C1C1E))
            .carriesLamp(lamp)
            .litBy(lamp)
            .border(0.6.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            lookIcon(R.drawable.search_outline),
            contentDescription = null,
            tint = Color.White.copy(alpha = if (search.open) 1f else 0.65f),
            modifier = Modifier.size(18.dp).clickable { search.submit() },
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (search.query.isEmpty()) {
                Text(
                    text = block.placeholder ?: stringResource(R.string.page_search_placeholder),
                    fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White.copy(alpha = 0.45f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = search.query,
                onValueChange = { search.query = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White),
                cursorBrush = SolidColor(LookTheme.accent ?: Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search.submit() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) search.open = true },
            )
        }
        when {
            search.query.isNotEmpty() -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { search.wipe() },
            ) {
                Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.clear), tint = Color.White, modifier = Modifier.size(13.dp))
            }
            block.mic -> VoiceButton { search.open = true; search.submit(it) }
        }
    }
}

// the phone's own voice typing does the listening, so mochy needs no microphone permission for it
@Composable
private fun VoiceButton(onHeard: (String) -> Unit) {
    val context = LocalContext.current
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onHeard)
    }
    val ask = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH) }
    Icon(
        lookIcon(R.drawable.mic),
        contentDescription = stringResource(R.string.page_search_voice),
        tint = Color.White,
        modifier = Modifier.size(20.dp).clickable(interactionSource = null, indication = null) {
            try {
                listen.launch(ask)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.page_search_no_voice, Toast.LENGTH_SHORT).show()
            }
        },
    )
}

/** the page's title, which folds away while the field is up in its place */
@Composable
internal fun FoldsForSearch(search: PageSearch, title: @Composable () -> Unit) {
    AnimatedVisibility(!search.open, enter = expandVertically(rise()) + fadeIn(rise()), exit = shrinkVertically(rise()) + fadeOut(rise())) { title() }
}

/** how much of the top the open field stands on */
internal fun searchRoom(block: PageBlock.SearchLive): Dp = block.height + if (block.showSourceSwitcher) SegmentsRoom else 0.dp

private fun <T> rise() = MotionGroup.PAGES.spring<T>(1f, 420f)

private val SegmentsGap = 11.dp
private val SegmentsRoom = 51.dp
private val SlotFoot = 14.dp
