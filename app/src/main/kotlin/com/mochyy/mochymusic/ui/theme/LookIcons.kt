// mochy's icons with the look's own pictures in place of the ones it swaps, by the icon's name (docs/notes/look-controls.md)

package com.mochyy.mochymusic.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.modules.skin.ActiveSkin

/** the look's picture for [id], or mochy's own icon where the look has none or its file won't open */
@Composable
internal fun lookIcon(@DrawableRes id: Int): Painter {
    val icons = ActiveSkin.theme?.icons.orEmpty()
    if (icons.isEmpty()) return painterResource(id)
    val context = LocalContext.current
    val picture = remember(id, icons) { icons[runCatching { context.resources.getResourceEntryName(id) }.getOrNull()] }
        ?: return painterResource(id)
    return rememberAsyncImagePainter(model = picture, error = painterResource(id))
}
