// a dialog the way a look draws it: its own width, corners and fill, lined-up buttons, and how it lands on the screen

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.modules.skin.SkinDialog
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookTheme

/** the panel every dialog sits on, easing in from the look's opening size */
@Composable
internal fun LookDialogPanel(look: SkinDialog, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, MotionGroup.SHEETS.spring(0.9f, 520f)) }
    val ink = look.ink?.let { LookControls.color(it) } ?: LookTheme.ink ?: Color.White
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .imePadding()
                .widthIn(max = look.width)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = lerp(look.openFrom, 1f, open.value)
                    scaleY = scaleX
                    alpha = open.value.coerceIn(0f, 1f)
                }
                .clip(ExactCornerShape(look.corner))
                .background(look.fill?.let { LookControls.color(it) } ?: LookTheme.cardFill(Color(0xFF1C1C1E)))
                .then(modifier),
            content = content,
        )
    }
}

@Composable
internal fun LookDialogBody(
    look: SkinDialog,
    icon: (@Composable () -> Unit)?,
    title: (@Composable () -> Unit)?,
    buttons: (@Composable RowScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val side = if (look.startAligned) Alignment.Start else Alignment.CenterHorizontally
    val ink = LocalContentColor.current
    Column(Modifier.fillMaxWidth().padding(look.padding), horizontalAlignment = side) {
        if (icon != null) {
            Box(Modifier.align(Alignment.CenterHorizontally)) { icon() }
            Spacer(Modifier.height(12.dp))
        }
        if (title != null) {
            // the callers' titles ask for a headline style, so the headline is what takes the look's size
            val style = MaterialTheme.typography.headlineSmall.merge(TextStyle(color = ink, fontSize = look.titleSize.sp, lineHeight = (look.titleSize * 1.25f).sp, fontWeight = FontWeight.Bold))
            MaterialTheme(typography = MaterialTheme.typography.copy(headlineSmall = style)) { ProvideTextStyle(style) { title() } }
            Spacer(Modifier.height(8.dp))
        }
        ProvideTextStyle(TextStyle(color = ink.copy(alpha = ink.alpha * 0.8f), fontSize = look.textSize.sp)) { content() }
        if (buttons != null) {
            Spacer(Modifier.height(18.dp))
            LookDialogButtons(look, buttons)
        }
    }
}

// the callers' own text buttons, side by side at the same width on a fill each, or at the end of a row
@Composable
private fun LookDialogButtons(look: SkinDialog, buttons: @Composable RowScope.() -> Unit) {
    val ink = look.buttonInk?.let { LookControls.color(it) } ?: LookTheme.accent ?: MaterialTheme.colorScheme.primary
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = ink)) {
        if (!look.evenButtons) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = buttons)
            return@MaterialTheme
        }
        val fill = look.buttonFill?.let { LookControls.color(it) } ?: Color.White.copy(alpha = 0.1f)
        var count by remember { mutableIntStateOf(0) }
        Layout(
            content = { LooseRowScope.buttons() },
            modifier = Modifier.fillMaxWidth().drawBehind {
                if (count == 0) return@drawBehind
                val gap = ButtonGap.toPx()
                val width = (size.width - gap * (count - 1)) / count
                val corner = CornerRadius((look.buttonCorner ?: (look.buttonHeight / 2)).toPx())
                repeat(count) { drawRoundRect(fill, Offset(it * (width + gap), 0f), Size(width, size.height), corner) }
            },
        ) { buttonsIn, constraints ->
            count = buttonsIn.size
            if (buttonsIn.isEmpty()) return@Layout layout(constraints.maxWidth, 0) {}
            val gap = ButtonGap.roundToPx()
            val height = look.buttonHeight.roundToPx()
            val width = (constraints.maxWidth - gap * (buttonsIn.size - 1)) / buttonsIn.size
            val placed = buttonsIn.map { it.measure(Constraints.fixed(width.coerceAtLeast(0), height)) }
            layout(constraints.maxWidth, height) { placed.forEachIndexed { index, button -> button.place(index * (width + gap), 0) } }
        }
    }
}

private val ButtonGap = 10.dp
