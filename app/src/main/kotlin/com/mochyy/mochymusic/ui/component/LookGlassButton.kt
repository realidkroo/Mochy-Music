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
import androidx.compose.ui.graphics.SolidColor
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
    val touch = if (glass != null) rememberLiquidTouch() else null
    val fill = if (active) SolidColor(Color.White.copy(alpha = 0.18f)) else null
    val button = if (onClick != null) rememberPopupButton(touch, fill) else null
    if (glass == null || under == null || touch == null) {
        Box(
            modifier = Modifier
                .growsMenu(button)
                .then(modifier)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (active) 0.24f else 0.14f))
                .border(0.6.dp, Color.White.copy(alpha = 0.19f), CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.lendsIcon(button), contentAlignment = Alignment.Center, content = content) }
        return
    }
    Box(
        modifier = Modifier
            .growsMenu(button)
            .liquidPress(touch)
            .then(modifier)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = null, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        LiquidSurface(under, glass, ChromeSurface.Button, Modifier.matchParentSize(), touch = touch)
        if (fill != null) Box(Modifier.matchParentSize().background(fill))
        Box(Modifier.lendsIcon(button), contentAlignment = Alignment.Center, content = content)
    }
}
