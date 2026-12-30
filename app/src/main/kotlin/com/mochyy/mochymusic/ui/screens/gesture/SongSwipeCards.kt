// the song swipe on the customise page: a live row per side, and what each of its buttons does

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SwipeLeftActionKey
import com.mochyy.mochymusic.constants.SwipeRightActionKey
import com.mochyy.mochymusic.constants.SwipeRightSecondActionKey
import com.mochyy.mochymusic.ui.component.DefaultSwipeLeft
import com.mochyy.mochymusic.ui.component.DefaultSwipeRight
import com.mochyy.mochymusic.ui.component.DefaultSwipeRightSecond
import com.mochyy.mochymusic.ui.component.SongSwipeAction
import com.mochyy.mochymusic.ui.component.bleedHorizontally
import com.mochyy.mochymusic.ui.component.secondSwipe
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.LabCard
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.audiolab.LabSelect
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.utils.rememberEnumPreference

private val CardPadding = 20.dp

// as tall as the closed select beside it
private val BadgeHeight = 44.dp

/** the two buttons on the left; picking what the other one already does swaps them */
@Composable
internal fun SwipeRightCard() {
    val (outer, setOuter) = rememberEnumPreference(SwipeRightActionKey, defaultValue = DefaultSwipeRight)
    val (saved, setSecond) = rememberEnumPreference(SwipeRightSecondActionKey, defaultValue = DefaultSwipeRightSecond)
    val second = secondSwipe(outer, saved)
    SwipeCard(stringResource(R.string.customise_swipe_right), listOf(outer, second), toRight = true) {
        ButtonPicker(stringResource(R.string.customise_swipe_full), outer) { picked ->
            if (picked == second) setSecond(outer)
            setOuter(picked)
        }
        Spacer(Modifier.height(14.dp))
        ButtonPicker(stringResource(R.string.customise_swipe_second), second) { picked ->
            if (picked == outer) setOuter(second)
            setSecond(picked)
        }
    }
}

@Composable
internal fun SwipeLeftCard() {
    val (action, setAction) = rememberEnumPreference(SwipeLeftActionKey, defaultValue = DefaultSwipeLeft)
    SwipeCard(stringResource(R.string.customise_swipe_left), listOf(action), toRight = false) {
        ButtonPicker(stringResource(R.string.customise_swipe_full), action, setAction)
    }
}

@Composable
private fun SwipeCard(title: String, actions: List<SongSwipeAction>, toRight: Boolean, pickers: @Composable () -> Unit) {
    LabCard(padding = CardPadding) {
        Text(
            title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = (-0.02).em,
            color = LabColors.Primary,
        )
        Spacer(Modifier.height(18.dp))
        // edge to edge, so the row slides off the card's side like it does off the screen's
        SwipePreview(actions, toRight, Modifier.bleedHorizontally(CardPadding))
        Spacer(Modifier.height(20.dp))
        pickers()
    }
}

// the button itself, then a select with everything it can do
@Composable
private fun ButtonPicker(label: String, action: SongSwipeAction, onPick: (SongSwipeAction) -> Unit) {
    val options = SongSwipeAction.entries.map { stringResource(it.title) }
    Text(
        label,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = LabColors.Secondary,
        modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
    )
    Row {
        ButtonBadge(action)
        Spacer(Modifier.width(10.dp))
        LabSelect(
            options = options,
            selectedIndex = action.ordinal,
            onSelect = { onPick(SongSwipeAction.entries[it]) },
            contentDescription = label,
            modifier = Modifier.weight(1f),
            mutedIndex = -1,
        )
    }
}

@Composable
private fun ButtonBadge(action: SongSwipeAction) {
    val color = animateColorAsState(action.color, tween(220), label = "swipeBadge")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = BadgeHeight * 1.25f, height = BadgeHeight)
            .drawBehind { drawRoundRect(color.value, cornerRadius = CornerRadius(LookShapes.pill(size.height))) },
    ) {
        Icon(painterResource(action.icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
