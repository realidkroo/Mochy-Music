// what every shelf on a page shares: its heading and the words under a cover, sized the way the page's look wants them

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ShelfLook
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.lookIcon

internal val LocalShelfLook = staticCompositionLocalOf { ShelfLook() }

/** the line height a look asks for, or whatever the text would have by itself */
internal fun ShelfLook.lineOf(size: Float): TextUnit = if (tight) (size * 1.2f).sp else TextUnit.Unspecified

@Composable
internal fun ShelfHeader(title: String, onChevronClick: (() -> Unit)? = null) {
    val look = LocalShelfLook.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().then(if (onChevronClick != null) Modifier.clickable(onClick = onChevronClick) else Modifier),
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily, fontWeight = look.headingWeight, fontSize = look.heading.sp, lineHeight = look.lineOf(look.heading), letterSpacing = look.headingSpacing.sp,
            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        if (onChevronClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(lookIcon(R.drawable.navigate_next), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size((look.heading - 1f).dp))
        }
    }
}

/** the name and the smaller line under a cover */
@Composable
internal fun ShelfWords(title: String, subtitle: String?, centred: Boolean = false) {
    val look = LocalShelfLook.current
    val align = if (centred) TextAlign.Center else TextAlign.Start
    Spacer(Modifier.height(6.dp))
    Text(
        text = title,
        fontFamily = InterFontFamily, fontWeight = look.nameWeight, fontSize = look.name.sp, lineHeight = look.lineOf(look.name),
        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align,
    )
    if (!subtitle.isNullOrBlank()) {
        Text(
            text = subtitle,
            fontFamily = InterFontFamily, fontSize = look.by.sp, lineHeight = look.lineOf(look.by),
            color = Color.White.copy(alpha = 0.56f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align,
        )
    }
}
