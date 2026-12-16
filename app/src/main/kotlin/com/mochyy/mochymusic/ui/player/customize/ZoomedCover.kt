// ZoomedCover.kt

package com.mochyy.mochymusic.ui.player.customize

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import kotlin.math.max
import kotlin.math.min

// drawn fitted and scaled up in the layer, so zoom 0 shows the whole picture inside the visible cover box, 1 crops to fill, and it can move every frame
@Composable
fun ZoomedCover(
    model: Any?,
    zoom: () -> Float,
    modifier: Modifier = Modifier,
    visibleBox: ((Size) -> Size)? = null,
) {
    var picture by remember(model) { mutableStateOf(Size.Unspecified) }
    Box(modifier = modifier.clipToBounds()) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { picture = it.painter.intrinsicSize },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val visible = visibleBox?.invoke(size) ?: size
                    val scale = zoomScale(picture, size, visible, zoom())
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

/** how much bigger the cropped picture is than the fitted one, 1 when it can't be known yet */
internal fun fillScale(picture: Size, box: Size): Float {
    if (!picture.isSpecified || picture.width <= 0f || picture.height <= 0f) return 1f
    if (box.width <= 0f || box.height <= 0f) return 1f
    val fit = min(box.width / picture.width, box.height / picture.height)
    val crop = max(box.width / picture.width, box.height / picture.height)
    return crop / fit
}

/** layer scale that fits [picture] inside [visible] at zoom 0 and fills [visible] at zoom 1, when AsyncImage draws ContentScale.Fit inside [layer] */
internal fun zoomScale(picture: Size, layer: Size, visible: Size, zoom: Float): Float {
    if (!picture.isSpecified || picture.width <= 0f || picture.height <= 0f) return 1f
    if (layer.width <= 0f || layer.height <= 0f) return 1f
    if (visible.width <= 0f || visible.height <= 0f) return 1f
    val layerFit = min(layer.width / picture.width, layer.height / picture.height)
    if (layerFit <= 0f) return 1f
    val fitScale = min(visible.width / picture.width, visible.height / picture.height) / layerFit
    val cropScale = max(visible.width / picture.width, visible.height / picture.height) / layerFit
    val z = zoom.coerceIn(0f, 1f)
    return fitScale + (cropScale - fitScale) * z
}
