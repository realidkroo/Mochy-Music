// a look's pictures for its overlay, decoded once off the main thread at about the size they're drawn

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mochyy.mochymusic.modules.skin.ModuleSkin
import com.mochyy.mochymusic.modules.skin.SkinOverlay
import com.mochyy.mochymusic.modules.skin.StackPart
import java.io.File

internal class OverlayArt(
    val pieces: List<Bitmap>,
    val ball: Bitmap?,
    val parts: List<Pair<StackPart, Bitmap>>,
)

internal fun loadOverlayArt(skin: ModuleSkin, overlay: SkinOverlay): OverlayArt = OverlayArt(
    pieces = overlay.art.mapNotNull { decodeSkinArt(skin, it, (overlay.motion.size * PxPerDp).toInt().coerceAtLeast(MinPiecePx)) },
    ball = decodeSkinArt(skin, overlay.stack?.ball, MaxStackPx),
    parts = overlay.stack?.parts.orEmpty().mapNotNull { part -> decodeSkinArt(skin, part.art, MaxStackPx)?.let { part to it } },
)

/** one of a pack's own pictures, never bigger than [maxPx] across; null when it's missing or isn't a picture */
internal fun decodeSkinArt(skin: ModuleSkin, path: String?, maxPx: Int): Bitmap? {
    val file = skin.resolve(path) as? File ?: return null
    if (!file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private const val MinPiecePx = 96
private const val MaxStackPx = 360
// the surface never draws sharper than this
private const val PxPerDp = 2.25f
