// a round or pill shaped button over a page: the look's own glass when it has one for buttons, a faint white fill everywhere else

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.theme.CircleShape

/** [under] is what the glass sees, captured somewhere this button isn't part of; [modifier] gives it its size */
@Composable
internal fun LookGlassButton(
    under: GlassState?,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = if (under != null) rememberSurfaceGlass(ChromeSurface.Button) else null
    if (glass == null || under == null) {
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (active) 0.24f else 0.14f))
                .border(0.6.dp, Color.White.copy(alpha = 0.19f), CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    val touch = rememberLiquidTouch()
    Box(
        modifier = Modifier
            .liquidPress(touch)
            .then(modifier)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = null, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        LiquidSurface(under, glass, ChromeSurface.Button, Modifier.matchParentSize(), touch = touch)
        if (active) Box(Modifier.matchParentSize().background(Color.White.copy(alpha = 0.18f)))
        content()
    }
}
