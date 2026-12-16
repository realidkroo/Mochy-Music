// ScrollAwayCover.kt

package com.mochyy.mochymusic.ui.component

import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.ElementBlurKey
import com.mochyy.mochymusic.utils.rememberPreference

private const val CoverZoom = 0.22f
private const val CoverSoftBy = 0.55f
private const val CoverFadeFrom = 0.2f
private const val CoverFadeTo = 0.85f
private const val CoverDim = 0.22f
private const val CoverSoftRadius = 30f

/** 0 up to [from], 1 from [to] on, an s-curve in between */
internal fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** whether cover-level RenderEffect blur can run here: android 12 and up, and the user hasn't turned blur off */
@Composable
fun rememberCoverBlurAvailable(): Boolean {
    if (com.mochyy.mochymusic.ui.theme.LookTheme.noBlur) return false
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    return !disableBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

/** whether backdrop glass blur can run here: native on android 12+ and live gpu dual-kawase on android 10-11 */
@Composable
fun rememberGlassBlurAvailable(): Boolean {
    if (com.mochyy.mochymusic.ui.theme.LookTheme.noBlur) return false
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    return !disableBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
}

// whether a thing can blur itself (the cover zooming away, a ring fading out): android 12 and up, with element blur on
@Composable
fun rememberElementBlurAvailable(): Boolean {
    if (com.mochyy.mochymusic.ui.theme.LookTheme.noBlur) return false
    val (elementBlur) = rememberPreference(ElementBlurKey, defaultValue = true)
    return elementBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

// what a big cover does as the list scrolls it away: rides up, zooms, blurs, dims, dissolves from the bottom and fades; passing fadeColor paints the dissolve directly without offscreen layers
@Composable
fun ScrollAwayCover(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    // extra travel as a share of its height: about -0.8 for a backdrop pinned behind a list, +0.2 for an item that already scrolls
    follow: Float = 0f,
    // holds the blur back until this much progress, for content that is still moving at rest
    softFrom: Float = 0f,
    // when the cover sits over a solid page background, fading to that colour skips offscreen buffers completely
    fadeColor: (() -> Color)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val frameBlur = rememberElementBlurAvailable()
    val highQuality = LocalBlurQuality.current == BlurQuality.HIGH
    val frame = rememberGraphicsLayer()
    val needsBlurLayer by remember(frameBlur, softFrom) {
        derivedStateOf {
            if (!frameBlur) false else {
                val p = progress()
                p > softFrom && p < CoverFadeTo
            }
        }
    }

    // outer layer only scales, translates and fades without offscreen allocation so scrolling never creates dozens of scaled render targets
    Box(
        modifier = modifier
            .graphicsLayer {
                val p = progress()
                translationY = p * size.height * follow
                val zoom = 1f + p * CoverZoom
                scaleX = zoom
                scaleY = zoom
                transformOrigin = TransformOrigin(0.5f, 0.35f)
                if (fadeColor == null) {
                    alpha = 1f - smoothstep(CoverFadeFrom, CoverFadeTo, p)
                }
            },
    ) {
        // inner box keeps unscaled bounds for the optional dst-in dissolve when no solid fadeColor is given
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (fadeColor == null) {
                        Modifier.graphicsLayer {
                            val p = progress()
                            compositingStrategy = if (p > 0f && p < CoverFadeTo) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        }
                    } else {
                        Modifier
                    }
                )
                .drawWithContent {
                    drawContent()
                    val p = progress()
                    if (p > 0f) {
                        if (p < CoverFadeTo) {
                            drawRect(Color.Black.copy(alpha = CoverDim * p))
                            val clear = 0.1f + 0.45f * smoothstep(0f, 0.8f, p)
                            val top = size.height * (1f - clear)
                            val bg = fadeColor?.invoke()
                            if (bg != null) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to bg,
                                        startY = top,
                                        endY = size.height,
                                    ),
                                    topLeft = Offset(0f, top),
                                    size = Size(size.width, size.height - top),
                                )
                            } else {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f to Color.Transparent,
                                        startY = top,
                                        endY = size.height,
                                    ),
                                    topLeft = Offset(0f, top),
                                    size = Size(size.width, size.height - top),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                        val bg = fadeColor?.invoke()
                        if (bg != null) {
                            val fade = smoothstep(CoverFadeFrom, CoverFadeTo, p)
                            if (fade > 0f) drawRect(bg.copy(alpha = fade))
                        }
                    }
                },
        ) {
            // only record into the blur source layer while the scroll blur is actively showing so opening morphs and idle covers do zero extra recording
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (frameBlur) {
                            Modifier.drawWithContent {
                                val p = progress()
                                if (p > softFrom && p < CoverFadeTo) {
                                    frame.record { this@drawWithContent.drawContent() }
                                    drawLayer(frame)
                                } else {
                                    drawContent()
                                }
                            }
                        } else {
                            Modifier
                        }
                    ),
                content = content,
            )
            if (needsBlurLayer && highQuality) {
                // high quality: the same recording blurred more as it scrolls; fading a fixed blur over the sharp frame made its text bloom
                DownscaledBlur(
                    radius = {
                        val p = progress()
                        if (p <= softFrom || p >= CoverFadeTo) 0f else CoverSoftRadius * smoothstep(softFrom, CoverSoftBy, p)
                    },
                    tileMode = Shader.TileMode.CLAMP,
                    mask = null,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val p = progress()
                            alpha = if (p > softFrom && p < CoverFadeTo) 1f else 0f
                        },
                ) {
                    drawLayer(frame)
                }
            } else if (needsBlurLayer) {
                // low quality: one fixed blur at downscaled resolution faded in, saving 4x pixels over a full-res cover blur
                DownscaledBlur(
                    radius = {
                        val p = progress()
                        if (p > softFrom && p < CoverFadeTo) CoverSoftRadius else 0f
                    },
                    tileMode = Shader.TileMode.CLAMP,
                    mask = null,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val p = progress()
                            alpha = if (p > softFrom && p < CoverFadeTo) smoothstep(softFrom, CoverSoftBy, p) else 0f
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                ) {
                    drawLayer(frame)
                }
            }
        }
    }
}
