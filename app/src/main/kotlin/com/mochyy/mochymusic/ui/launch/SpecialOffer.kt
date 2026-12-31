// asks about a pack that's only offered for a few days, over the launch and before the app shows (docs/notes/special-packs.md)

package com.mochyy.mochymusic.ui.launch

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.special.SpecialInstall
import com.mochyy.mochymusic.modules.special.SpecialPack
import com.mochyy.mochymusic.modules.special.SpecialPacks
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.recap.Emphasized
import com.mochyy.mochymusic.ui.screens.recap.EmphasizedAccelerate
import com.mochyy.mochymusic.ui.screens.setup.onboarding.Onb
import com.mochyy.mochymusic.ui.screens.setup.onboarding.OnbButton
import com.mochyy.mochymusic.ui.screens.setup.onboarding.OnbButtonStyle
import com.mochyy.mochymusic.ui.screens.setup.onboarding.OnbError
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

/** the launch waits here while it's worked out whether to ask, and while the sheet is up */
@Stable
internal class SpecialOfferState(asks: Boolean) {
    private var deciding by mutableStateOf(asks)
    var pack by mutableStateOf<SpecialPack?>(null)
        private set

    /** it was downloaded just now, so its opening plays on this very launch */
    var fresh by mutableStateOf(false)
        internal set

    val holds: Boolean get() = deciding || pack != null

    fun decide(found: SpecialPack?) {
        pack = found
        deciding = false
    }

    internal fun close() {
        pack = null
    }
}

@Composable
internal fun SpecialOffer(state: SpecialOfferState, packsNow: () -> SpecialPacks) {
    val pack = state.pack ?: return
    val packs = remember { packsNow() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val introCoversApp = LocalLaunchIntro.current?.done == false
    val presence = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<Int?>(null) }
    val progress = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        LaunchGate.awaitSplashGone(1_500L)
        // laid out off screen first, so the slide never starts on a heavy frame
        withFrameNanos { }
        withFrameNanos { }
        presence.animateTo(1f, tween(560, easing = Emphasized))
    }

    fun leave() {
        if (leaving) return
        leaving = true
        scope.launch {
            presence.animateTo(0f, tween(380, easing = EmphasizedAccelerate))
            state.close()
        }
    }

    fun later() {
        if (loading) return
        packs.later(pack)
        leave()
    }

    fun download() {
        if (loading || leaving) return
        loading = true
        failed = null
        progress.floatValue = 0f
        scope.launch {
            when (val result = packs.install(pack) { progress.floatValue = it }) {
                SpecialInstall.Done -> {
                    state.fresh = true
                    leave()
                }
                is SpecialInstall.Failed -> {
                    loading = false
                    failed = result.message
                }
            }
        }
    }

    BackHandler { later() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                // over the launch the mark stays faintly there, without a launch to cover it the app stays out of sight until it's answered
                .graphicsLayer { alpha = if (introCoversApp) 0.7f * presence.value else if (leaving) presence.value else 1f }
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures { } },
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = SheetWidth)
                .fillMaxWidth()
                .graphicsLayer { translationY = (1f - presence.value) * size.height }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Onb.Page)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 18.dp),
        ) {
            OfferPicture(pack)
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.special_offer_title, pack.name),
                    fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 30.sp, letterSpacing = (-0.035).em,
                    color = Onb.Title, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                AnimatedContent(failed, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "specialOfferLine") { problem ->
                    Text(
                        text = problem?.let { stringResource(it) } ?: pack.facts(context),
                        fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp,
                        color = if (problem != null) OnbError else Onb.Muted, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(20.dp))
                DownloadButton(loading, retry = failed != null, progress = { progress.floatValue }, onClick = ::download)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = if (loading) 0.35f else 1f },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OnbButton(stringResource(R.string.special_offer_later), onClick = ::later, modifier = Modifier.weight(1f), style = OnbButtonStyle.Secondary)
                    OnbButton(
                        stringResource(R.string.special_offer_never),
                        onClick = {
                            if (!loading) {
                                packs.never(pack)
                                leave()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        style = OnbButtonStyle.Secondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OfferPicture(pack: SpecialPack) {
    val picture = pack.picture ?: return Spacer(Modifier.height(30.dp))
    Box(Modifier.fillMaxWidth().aspectRatio(PictureAspect)) {
        Image(remember(picture) { picture.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // melts into the sheet, so the picture has no hard bottom edge
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.62f to Color.Transparent, 1f to Onb.Page)))
    }
}

// white like the one thing to press, and it fills up from the left as the pack comes in
@Composable
internal fun DownloadButton(loading: Boolean, retry: Boolean, progress: () -> Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(if (loading) Color.White.copy(alpha = 0.32f) else Color.White)
                if (loading) drawRect(Color.White, size = Size(size.width * progress().coerceIn(0f, 1f), size.height))
            }
            .clickable(interactionSource = null, indication = RemoteFocus, enabled = !loading, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            stringResource(if (loading) R.string.special_offer_downloading else if (retry) R.string.special_offer_retry else R.string.special_offer_download),
            fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.Black, maxLines = 1,
        )
    }
}

/** how big it is and how long it's around, "320 kB · Until 28 December" */
internal fun SpecialPack.facts(context: Context): String {
    val day = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(until) }.getOrNull()
    val last = day?.let { DateUtils.formatDateTime(context, it.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR) } ?: until
    return context.getString(R.string.special_offer_facts, Formatter.formatShortFileSize(context, bytes), last)
}

private val SheetWidth = 480.dp
private const val PictureAspect = 4f / 3f
