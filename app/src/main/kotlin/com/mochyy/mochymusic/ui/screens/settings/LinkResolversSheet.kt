// LinkResolversSheet.kt

package com.mochyy.mochymusic.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.linkresolver.LinkResolverService
import com.mochyy.mochymusic.linkresolver.ResolverConfig
import com.mochyy.mochymusic.linkresolver.ResolverConfigs
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.TextFieldDialog
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.screens.devices.SheetTitle
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val KURL_REPO = "https://github.com/johnshields/kurl"

private enum class TestState { Running, Works, Failed }

// the link resolvers top to bottom in the order they're tried; every change is saved straight away through onChange
fun PopupSheetState.showLinkResolversSheet(initial: List<ResolverConfig>, onChange: (List<ResolverConfig>) -> Unit) {
    val resolvers = mutableStateOf(initial)
    val update = { next: List<ResolverConfig> ->
        resolvers.value = next
        onChange(next)
    }
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(
        buttonBar = {
            SheetPillButton(text = stringResource(R.string.link_resolvers_done), onClick = { sheet?.dismiss() })
        },
    ) {
        val context = LocalContext.current
        var adding by remember { mutableStateOf(false) }
        SheetTitle(stringResource(R.string.link_resolvers_sheet_title))
        Text(
            stringResource(R.string.link_resolvers_sheet_hint),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(16.dp))
        ResolverList(resolvers, update, Modifier.weight(1f, fill = false))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            ActionRow(stringResource(R.string.link_resolvers_add), Modifier.weight(1f)) { adding = true }
            ActionRow(stringResource(R.string.link_resolvers_restore), Modifier.weight(1f)) { update(ResolverConfigs.defaults()) }
        }
        Text(
            stringResource(R.string.link_resolvers_self_host),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KURL_REPO)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                .padding(vertical = 12.dp),
        )
        if (adding) {
            TextFieldDialog(
                title = { Text(stringResource(R.string.link_resolvers_custom_title)) },
                placeholder = { Text(stringResource(R.string.link_resolvers_custom_endpoint)) },
                isInputValid = { ResolverConfigs.custom(it) != null },
                onDone = { endpoint -> ResolverConfigs.custom(endpoint)?.let { update(resolvers.value + it) } },
                onDismiss = { adding = false },
            )
        }
    }
}

@Composable
private fun ResolverList(
    resolvers: MutableState<List<ResolverConfig>>,
    update: (List<ResolverConfig>) -> Unit,
    modifier: Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tests = remember { mutableStateMapOf<String, TestState>() }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val current = resolvers.value
        val fromIndex = current.indexOfFirst { it.id == from.key }
        val toIndex = current.indexOfFirst { it.id == to.key }
        if (fromIndex < 0 || toIndex < 0) return@rememberReorderableLazyListState
        update(current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) })
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(resolvers.value, key = { it.id }, contentType = { "resolver" }) { config ->
            ReorderableItem(reorderState, key = config.id) { isDragging ->
                ResolverRow(
                    config = config,
                    isDragging = isDragging,
                    test = tests[config.id],
                    onToggle = { on -> update(resolvers.value.map { if (it.id == config.id) it.copy(enabled = on) else it }) },
                    onTest = {
                        tests[config.id] = TestState.Running
                        scope.launch {
                            tests[config.id] = if (LinkResolverService.test(config)) TestState.Works else TestState.Failed
                        }
                    },
                    onRemove = { update(resolvers.value.filterNot { it.id == config.id }) },
                    onPickUp = { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                    onDrop = { haptic.performHapticFeedback(HapticFeedbackType.GestureEnd) },
                )
            }
        }
    }
}

@Composable
private fun ReorderableCollectionItemScope.ResolverRow(
    config: ResolverConfig,
    isDragging: Boolean,
    test: TestState?,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRemove: () -> Unit,
    onPickUp: () -> Unit,
    onDrop: () -> Unit,
) {
    val lift = animateFloatAsState(if (isDragging) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "lift")
    val address = if (config.builtIn) stringResource(R.string.link_resolvers_kurl_public) else config.endpoint.removePrefix("https://")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f + 0.02f * lift.value
                scaleY = 1f + 0.02f * lift.value
            }
            .clip(RoundedCornerShape(18.dp))
            .background(if (isDragging) lerp(MenuRowSurface, Color.White, 0.1f) else MenuRowSurface)
            .longPressDraggableHandle(onDragStarted = { onPickUp() }, onDragStopped = { onDrop() })
            .padding(start = 18.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                config.name,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AppSwitch(checked = config.enabled, onCheckedChange = onToggle)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .draggableHandle(onDragStarted = { onPickUp() }, onDragStopped = { onDrop() }),
            ) {
                Icon(
                    painter = painterResource(R.drawable.queue_drag_handle),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (isDragging) 0.9f else 0.5f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 18.dp)) {
            Text(
                address,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val result = when (test) {
                TestState.Running -> stringResource(R.string.link_resolvers_testing)
                TestState.Works -> stringResource(R.string.link_resolvers_works)
                TestState.Failed -> stringResource(R.string.link_resolvers_failed)
                null -> stringResource(R.string.link_resolvers_test)
            }
            RowAction(result, enabled = test != TestState.Running, onClick = onTest)
            if (!config.builtIn) RowAction(stringResource(R.string.link_resolvers_remove), onClick = onRemove)
        }
    }
}

@Composable
private fun RowAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 14.dp),
    ) {
        Text(text, color = Color.White.copy(alpha = if (enabled) 0.9f else 0.5f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ActionRow(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MenuRowSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
