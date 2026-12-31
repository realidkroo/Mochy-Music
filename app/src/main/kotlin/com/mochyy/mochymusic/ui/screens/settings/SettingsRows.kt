// the pieces app behaviour, playback and now playing build their rows from

package com.mochyy.mochymusic.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.LookSettingsArrow
import com.mochyy.mochymusic.ui.component.LookSettingsHeader
import com.mochyy.mochymusic.ui.component.SettingsGroup
import com.mochyy.mochymusic.ui.component.SettingsGroupStyle
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookControls

// a section's title (if it has one) and its grouped rows, left out whole when the search hides every row
@Composable
internal fun SettingsSection(title: String?, items: List<SettingsItem>) {
    if (items.isEmpty()) return
    val look = LookControls.settings
    if (title != null && look != null) {
        LookSettingsHeader(look, title)
    } else if (title != null) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Color.White,
            modifier = Modifier.padding(bottom = 10.dp, start = 4.dp),
        )
    }
    SettingsGroup(style = SettingsGroupStyle.Grouped, items = items)
    Spacer(Modifier.height(look?.gap ?: 18.dp))
}

internal fun List<SettingsItem>.matching(query: String): List<SettingsItem> {
    if (query.isBlank()) return this
    return filter {
        it.highlightKey?.contains(query, ignoreCase = true) == true ||
            it.searchText?.contains(query, ignoreCase = true) == true ||
            it.descriptionText?.contains(query, ignoreCase = true) == true
    }
}

// a row title with its value on the right, for the rows with a slider under them
@Composable
internal fun ValueTitle(title: String, value: String) {
    val look = LookControls.settings
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title)
        Text(
            text = value,
            fontFamily = InterFontFamily,
            fontWeight = if (look == null) FontWeight.Bold else FontWeight.Normal,
            fontSize = (look?.valueSize ?: 13f).sp,
            color = look?.let { LookControls.color(it.valueInk) } ?: Color.White.copy(alpha = 0.70f),
        )
    }
}

// one switch row: key is the english name search results point at, subOptionOf tucks it under a parent that's on
@Composable
internal fun switchItem(
    key: String,
    title: String,
    icon: Painter,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subOptionOf: Boolean? = null,
    visible: Boolean? = null,
    description: String? = null,
): SettingsItem {
    val haptics = LocalMochyHaptics.current
    return SettingsItem(
        title = { Text(title) },
        highlightKey = key,
        searchText = title,
        descriptionText = description,
        icon = icon,
        iconShape = CircleShape,
        isVisible = if (subOptionOf == null) visible else visible != false && subOptionOf,
        isSubOption = subOptionOf != null,
        onClick = {
            val next = !checked
            haptics.play(if (next) HapticCue.TOGGLE_ON else HapticCue.TOGGLE_OFF)
            onCheckedChange(next)
        },
        trailingContent = {
            AppSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = subOptionOf != false)
        },
    )
}

// a row that opens another page, with the little arrow on the right and the page's current value under the title
internal fun linkItem(
    key: String,
    title: String,
    icon: Painter,
    value: String? = null,
    onClick: () -> Unit,
    visible: Boolean? = null,
    isSubOption: Boolean = false,
) = SettingsItem(
    title = { Text(title) },
    highlightKey = key,
    searchText = title,
    descriptionText = value,
    icon = icon,
    iconShape = CircleShape,
    isVisible = visible,
    isSubOption = isSubOption,
    onClick = onClick,
    trailingContent = { NextArrow() },
)

@Composable
private fun NextArrow() {
    LookControls.settings?.let {
        LookSettingsArrow(it)
        return
    }
    Icon(
        painter = painterResource(R.drawable.navigate_next),
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.5f),
        modifier = Modifier.size(20.dp),
    )
}
