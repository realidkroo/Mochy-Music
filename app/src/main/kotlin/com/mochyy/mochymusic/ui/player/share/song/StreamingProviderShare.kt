// StreamingProviderShare.kt

package com.mochyy.mochymusic.ui.player.share.song

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.linkresolver.LinkResolverService
import com.mochyy.mochymusic.linkresolver.ResolveException
import com.mochyy.mochymusic.linkresolver.ResolveFailure
import com.mochyy.mochymusic.linkresolver.ResolvedLink
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.player.share.ShareTitle

private sealed interface Lookup {
    data object Loading : Lookup
    data class Found(val link: ResolvedLink) : Lookup
    data class Failed(val message: String) : Lookup
}

// a short row under the share tiles instead of a fourth tile, so the sheet keeps fitting on small screens
@Composable
internal fun StreamingShareRow(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MenuRowSurface)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        Icon(
            painterResource(R.drawable.link),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(24.dp),
        )
        Column {
            Text(stringResource(R.string.streaming_share_tile), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.streaming_share_tile_hint), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

// pick a streaming service, then open, copy or share this track's link there
internal fun PopupSheetState.showStreamingProviderPage(session: SongShareSession): PopupSheetHandle {
    val popup = this
    return showWithHandle(buttonBar = { GoBackButton(popup::dismiss) }) {
        val context = LocalContext.current
        val sourceUrl = session.link
        ShareTitle(stringResource(R.string.streaming_share_title), stringResource(R.string.streaming_share_subtitle))
        if (sourceUrl == null) {
            Text(
                stringResource(R.string.streaming_share_local_file),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            StreamingProviderContent(session, sourceUrl, context)
        }
    }
}

@Composable
private fun StreamingProviderContent(session: SongShareSession, sourceUrl: String, context: Context) {
    val resolver = remember(sourceUrl) { LinkResolverService.session(context, sourceUrl) }
    var selected by remember { mutableStateOf<StreamingPlatform?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var lookup by remember { mutableStateOf<Lookup>(Lookup.Loading) }

    val target = selected
    if (target == null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)) {
            StreamingPlatform.entries.forEach { platform ->
                PillRow(platform.label) { selected = platform }
            }
        }
        return
    }

    LaunchedEffect(target, attempt) {
        lookup = Lookup.Loading
        lookup = try {
            Lookup.Found(resolver.resolve(target))
        } catch (e: ResolveFailure) {
            LinkResolverService.logFailure(e)
            Lookup.Failed(failureMessage(context, e, target))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)) {
        Text(target.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        when (val state = lookup) {
            Lookup.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(vertical = 18.dp),
            ) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.streaming_share_finding), color = Color.White, fontSize = 15.sp)
            }
            is Lookup.Failed -> {
                Text(state.message, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                PillRow(stringResource(R.string.streaming_share_try_again)) { attempt++ }
            }
            is Lookup.Found -> {
                val link = state.link
                link.title?.let { Text(it, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                link.artist?.let { Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp) }
                Text(
                    if (link.exact) stringResource(R.string.streaming_share_found_by, link.resolver)
                    else stringResource(R.string.streaming_share_approximate, target.label),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                PillRow(stringResource(R.string.streaming_share_open)) { openLink(context, link.url) }
                PillRow(stringResource(R.string.streaming_share_copy)) {
                    copyLink(context, link.url)
                    TopToaster.show(
                        context.getString(R.string.streaming_share_copied, target.label),
                        thumbnail = session.song.thumbnailUrl,
                    )
                }
                PillRow(stringResource(R.string.streaming_share_share)) { shareLink(context, link.url) }
            }
        }
        PillRow(stringResource(R.string.streaming_share_another)) { selected = null }
    }
}

// the same grey pill the other share and sort sheets use
@Composable
private fun PillRow(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MenuRowSurface)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun failureMessage(context: Context, failure: ResolveFailure, target: StreamingPlatform): String = when {
    failure.attempts.isEmpty() -> context.getString(R.string.streaming_share_no_resolver)
    failure.attempts.all { it.kind == ResolveException.Kind.NETWORK } -> context.getString(R.string.streaming_share_offline)
    else -> context.getString(R.string.streaming_share_not_found, target.label)
}

private fun copyLink(context: Context, link: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.final_clipboard_streaming_link), link))
}

private fun openLink(context: Context, link: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun shareLink(context: Context, link: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, link)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.streaming_share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
