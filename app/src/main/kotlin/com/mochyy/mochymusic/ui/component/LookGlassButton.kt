// a round or pill shaped button over a page: the look's own glass when it has one for buttons, a faint white fill everywhere else

package com.mochyy.mochymusic.ui.component

import com.mochyy.mochymusic.modules.skin.ActiveSkin
import androidx.compose.foundation.layout.Spacer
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
    // a pill whose taps land on what's inside it still lets a menu grow out of the whole of it
    growsMenus: Boolean = onClick != null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = if (under != null) rememberSurfaceGlass(ChromeSurface.Button) else null
    // a look can want the swell and the light even where its glass can't run
    val press = ActiveSkin.press
    val touch = if (glass != null || press != null) rememberLiquidTouch() else null
    val fill = if (active) SolidColor(Color.White.copy(alpha = 0.18f)) else null
    val button = if (growsMenus) rememberPopupButton(touch, fill) else null
    if (glass == null || under == null || touch == null) {
        Box(
            modifier = Modifier
                .growsMenu(button)
                .then(if (touch != null) Modifier.liquidPress(touch) else Modifier)
                .then(modifier)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (active) 0.24f else 0.14f))
                .border(0.6.dp, Color.White.copy(alpha = 0.19f), CircleShape)
                .then(if (touch != null) Modifier.touchLight(touch, press?.light ?: 0f) else Modifier)
                .then(
                    when {
                        onClick == null -> Modifier
                        touch != null -> Modifier.clickable(interactionSource = null, indication = null, onClick = onClick)
                        else -> Modifier.clickable(onClick = onClick)
                    },
                ),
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
        if (press != null) Spacer(Modifier.matchParentSize().touchLight(touch, press.light))
        Box(Modifier.lendsIcon(button), contentAlignment = Alignment.Center, content = content)
    }
}
