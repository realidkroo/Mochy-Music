// YouTubeVideoBackground.kt

package com.mochyy.mochymusic.ui.player

import android.app.ActivityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.player.video.DriveYouTubeVideo
import com.mochyy.mochymusic.ui.player.video.VideoLoadingIndicator
import com.mochyy.mochymusic.ui.player.video.YouTubeVideoSurface
import com.mochyy.mochymusic.ui.player.video.rememberYouTubeVideoSession
import com.mochyy.mochymusic.ui.utils.rememberSettled

/** how long a song has to stay before its video starts */
private const val VideoSettleMs = 700L

// behind lyrics and under a blur, auto never needs more than this; weaker phones step down to 480p right away
private const val BackgroundAutoCap = 720
private const val BackgroundLowCap = 480

@Composable
fun YouTubeVideoBackground(
    video: SongVideo?,
    isPlaying: Boolean,
    // null when nothing mirrors the video, so its picture isn't recorded for nobody
    glassState: GlassState?,
    modifier: Modifier = Modifier,
    // the flagship's moving backdrop following the video's colours
    onFrameColors: ((List<androidx.compose.ui.graphics.Color>) -> Unit)? = null,
    // told when the video's picture is up over the cover, and when it's gone again
    onShowingChange: ((Boolean) -> Unit)? = null,
    // 0 zooms the video to fill, 1 shows all of it with room round it
    fit: () -> Float = { 0f },
    // gates offscreen backdrop recording when the mirror isn't visible
    glassActive: (() -> Boolean)? = null,
    // gates off-thread gpu frame copies when obscured, morphing, or covered by lyrics
    sampleActive: () -> Boolean = { true },
) {
    if (video == null) return
    val context = LocalContext.current
    val lowRam = remember(context) {
        runCatching { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }.getOrDefault(false)
    }
    val lowBlur = LocalBlurQuality.current == BlurQuality.LOW
    val autoCap = if (lowRam || lowBlur) BackgroundLowCap else BackgroundAutoCap
    // a decoder for every song skipped past ran memory past a gigabyte and got the app killed, so the video waits for the song to stay
    val settledId = rememberSettled(video.videoId, VideoSettleMs) ?: return
    if (settledId != video.videoId) return
    val session = rememberYouTubeVideoSession(settledId)
    val currentOnShowing by rememberUpdatedState(onShowingChange)
    androidx.compose.runtime.LaunchedEffect(session) {
        androidx.compose.runtime.snapshotFlow { session.hasFrame }.collect { currentOnShowing?.invoke(it) }
    }
    androidx.compose.runtime.DisposableEffect(session) { onDispose { currentOnShowing?.invoke(false) } }
    val playing by rememberUpdatedState(isPlaying)
    val currentGlassActive by rememberUpdatedState(glassActive)
    DriveYouTubeVideo(session, video, isPlaying, autoCap = autoCap)
    Box(modifier = modifier) {
        YouTubeVideoSurface(
            session = session,
            isPlaying = isPlaying,
            glassState = glassState,
            glassActive = { playing && (currentGlassActive?.invoke() ?: true) },
            onFrameColors = onFrameColors,
            sampleActive = sampleActive,
            fit = fit,
            modifier = Modifier.fillMaxSize(),
        )
        // the cover shows until the first picture, so only a picture that froze mid-song gets a loader
        VideoLoadingIndicator(
            loading = session.hasFrame && session.isStalled,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
