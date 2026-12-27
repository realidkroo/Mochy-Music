// the animation curves page: pick what moves, watch a little phone do it, and shape its curve by hand, with sliders or from a preset

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.MotionCurvesKey
import com.mochyy.mochymusic.ui.motion.MotionBounce
import com.mochyy.mochymusic.ui.motion.MotionCurve
import com.mochyy.mochymusic.ui.motion.MotionCurves
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.MotionSeconds
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference
import java.util.Locale
import kotlin.math.roundToInt

const val MotionCurvesRoute = "motion_curves"

// from this wide the picture sits beside the controls, under it everything stacks
private val TwoColumnsFrom = 700.dp
private val OneColumnMaxWidth = 680.dp
private val TwoColumnMaxWidth = 1080.dp

private val StageHeight = 248.dp
private val GraphHeight = 236.dp
private val CardGap = 11.dp

private val ChipShape by squarable { RoundedCornerShape(50) }

/** the page's own copy of the picked curve: a drag only changes this, and the app follows once the finger lets go */
private class CurveEditor(
    val group: MotionGroup,
    val curve: MotionCurve,
    val change: (MotionCurve) -> Unit,
    val save: (MotionCurve) -> Unit,
    val done: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotionCurvesScreen(navController: NavController) {
    val (saved, onSaved) = rememberPreference(MotionCurvesKey, defaultValue = "")
    val changed = remember(saved) { MotionCurves.decode(saved) }
    var group by rememberSaveable { mutableStateOf(MotionGroup.SHEETS) }
    var draft by remember(group, changed) { mutableStateOf(changed[group] ?: group.default) }

    val onScreen = rememberOnScreen()
    val player = rememberMotionCurvePlayer(rememberPicturesHeld(onScreen), draft)
    val save = { curve: MotionCurve ->
        val safe = group.safe(curve)
        draft = safe
        onSaved(MotionCurves.encode(changed + (group to safe)))
        player.restart()
    }
    val editor = CurveEditor(group, draft, change = { draft = group.safe(it) }, save = save, done = { save(draft) })

    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val direction = LocalLayoutDirection.current
    val sideInsets = WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).asPaddingValues()

    BoxWithConstraints(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val twoColumns = maxWidth >= TwoColumnsFrom
        Column(
            Modifier
                .widthIn(max = if (twoColumns) TwoColumnMaxWidth else OneColumnMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = sideInsets.calculateStartPadding(direction) + CustomisePageMargin,
                    end = sideInsets.calculateEndPadding(direction) + CustomisePageMargin,
                    top = statusTop + if (twoColumns) 12.dp else 18.dp,
                    bottom = bottomInset + 32.dp,
                ),
        ) {
            CurvesHeader(
                sideBySide = twoColumns,
                canReset = changed.isNotEmpty(),
                onBack = { navController.navigateUp() },
                onReset = {
                    onSaved("")
                    player.restart()
                },
            )
            GroupChips(
                selected = group,
                changed = changed.keys,
                onSelect = {
                    group = it
                    player.restart()
                },
            )
            Spacer(Modifier.height(14.dp))
            if (twoColumns) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxWidth().trackOnScreen(onScreen)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                        StageCard(editor, player)
                        CurvePresets(editor)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                        GraphCard(editor, player)
                        CurveSliders(editor)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
                    Column(Modifier.trackOnScreen(onScreen), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                        StageCard(editor, player)
                        GraphCard(editor, player)
                    }
                    CurveSliders(editor)
                    CurvePresets(editor)
                }
            }
        }
    }
}

@Composable
private fun CurvesHeader(sideBySide: Boolean, canReset: Boolean, onBack: () -> Unit, onReset: () -> Unit) {
    if (sideBySide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LabBackButton(onBack = onBack)
            Text(
                text = stringResource(R.string.motion_curves),
                style = PageTitleStyle.copy(fontSize = 26.sp, lineHeight = 30.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ResetAll(canReset, onReset)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            LabBackButton(onBack = onBack)
            Spacer(Modifier.weight(1f))
            ResetAll(canReset, onReset)
        }
        Spacer(Modifier.height(14.dp))
        Text(text = stringResource(R.string.motion_curves), style = PageTitleStyle, color = Color.White)
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ResetAll(enabled: Boolean, onReset: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Icon(
        painter = painterResource(R.drawable.refresh),
        contentDescription = stringResource(R.string.motion_reset_all),
        tint = Color.White.copy(alpha = if (enabled) 0.9f else 0.25f),
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onReset()
            }
            .padding(10.dp),
    )
}

// one chip for each kind of motion, with a dot on the ones that have a curve of their own
@Composable
private fun GroupChips(selected: MotionGroup, changed: Set<MotionGroup>, onSelect: (MotionGroup) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        MotionGroup.entries.forEach { group ->
            val picked = group == selected
            val ink = if (picked) Color.Black else Color.White
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .height(38.dp)
                    .clip(ChipShape)
                    .background(if (picked) Color.White else LabColors.Card)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(group)
                    }
                    .padding(horizontal = 16.dp),
            ) {
                Text(stringResource(group.titleRes), style = CardLabelStyle, color = ink, maxLines = 1)
                if (group in changed) Box(Modifier.size(5.dp).clip(CircleShape).background(ink))
            }
        }
    }
}

@Composable
private fun StageCard(editor: CurveEditor, player: MotionCurvePlayer) {
    Box(Modifier.fillMaxWidth().height(StageHeight).clip(CardShape).background(LabColors.Card)) {
        PreviewFrame(modifier = Modifier.align(Alignment.TopEnd), top = 18.dp, floating = true) {
            MotionCurveStage(editor.group) { player.progress }
        }
        CardTitle(
            title = stringResource(editor.group.titleRes),
            canReset = editor.curve != editor.group.default,
            onReset = { editor.save(editor.group.default) },
        )
        BasicText(
            text = secondsLabel(editor.curve.seconds),
            style = CardValueStyle,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = CardTextInset, bottom = 24.dp),
        )
    }
}

@Composable
private fun GraphCard(editor: CurveEditor, player: MotionCurvePlayer) {
    Column(Modifier.fillMaxWidth().clip(CardShape).background(LabColors.Card).padding(14.dp)) {
        MiniSegmented(
            options = listOf(stringResource(R.string.motion_spring), stringResource(R.string.motion_drawn)),
            selectedIndex = if (editor.curve.isSpring) 0 else 1,
            onSelect = { editor.save(editor.curve.copy(isSpring = it == 0)) },
            enabled = true,
            height = 34.dp,
            track = LabColors.Row,
        )
        MotionCurveGraph(
            curve = editor.curve,
            bounces = editor.group.bounces,
            played = { player.played },
            onChange = editor.change,
            onDone = editor.done,
            modifier = Modifier.fillMaxWidth().height(GraphHeight),
        )
    }
}

@Composable
private fun CurveSliders(editor: CurveEditor) {
    val haptic = LocalHapticFeedback.current
    val curve = editor.curve
    CustomiseSliderCard(
        title = stringResource(R.string.motion_length),
        valueText = secondsLabel(curve.seconds),
        startLabel = stringResource(R.string.customise_faster),
        endLabel = stringResource(R.string.customise_slower),
        fraction = MotionSeconds.fractionOf(curve.seconds),
        onFractionChange = { fraction ->
            val next = MotionSeconds.hundredthAt(fraction)
            if (next == curve.seconds) return@CustomiseSliderCard
            if (tickOf(next) != tickOf(curve.seconds)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            editor.change(curve.copy(seconds = next))
        },
        onDone = editor.done,
    )
    if (!curve.isSpring || !editor.group.bounces) return
    CustomiseSliderCard(
        title = stringResource(R.string.motion_bounce),
        valueText = stringResource(R.string.motion_percent, (curve.bounce * 100f).roundToInt()),
        startLabel = stringResource(R.string.motion_calm),
        endLabel = stringResource(R.string.motion_bouncy),
        fraction = MotionBounce.fractionOf(curve.bounce),
        onFractionChange = { fraction ->
            val next = MotionBounce.hundredthAt(fraction)
            if (next == curve.bounce) return@CustomiseSliderCard
            if (tickOf(next) != tickOf(curve.bounce)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            editor.change(curve.copy(bounce = next))
        },
        onDone = editor.done,
    )
}

@Composable
private fun CurvePresets(editor: CurveEditor) {
    val haptic = LocalHapticFeedback.current
    val presets = remember(editor.group) { motionPresets(editor.group) }
    Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
        presets.chunked(if (presets.size % 4 == 0) 4 else 3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                row.forEach { preset ->
                    PresetTile(preset, picked = preset.curve.looksLike(editor.curve), modifier = Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        editor.save(preset.curve)
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetTile(preset: MotionPreset, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (picked) Color.Black else Color.White
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(SliderCardShape)
            .background(if (picked) Color.White else LabColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
    ) {
        Spacer(Modifier.size(width = 44.dp, height = 34.dp).curveLine(preset.curve, ink))
        Spacer(Modifier.height(9.dp))
        Text(stringResource(preset.titleRes), style = CaptionStyle, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** the way into the page from customize, showing every curve as it is now */
@Composable
internal fun MotionCurvesCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(SliderCardShape)
            .background(LabColors.Card)
            .clickable(onClick = onClick)
            .padding(start = CardTextInset, end = 16.dp, top = 16.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.motion_curves), style = CardLabelStyle, color = Color.White, modifier = Modifier.weight(1f))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            MotionGroup.entries.forEach { group ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Spacer(Modifier.size(width = 30.dp, height = 24.dp).curveLine(MotionCurves[group], Color.White))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(group.titleRes),
                        style = SmallLabelStyle,
                        color = Color.White.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun secondsLabel(seconds: Float): String =
    stringResource(R.string.motion_seconds, String.format(Locale.getDefault(), "%.2f", seconds))

private fun ClosedFloatingPointRange<Float>.fractionOf(value: Float): Float = (value - start) / (endInclusive - start)

// whole hundredths, so the number on the card is exactly what's saved
private fun ClosedFloatingPointRange<Float>.hundredthAt(fraction: Float): Float =
    ((start + fraction * (endInclusive - start)) * 100f).roundToInt() / 100f

// a tick every five hundredths, so a drag feels like it has notches
private fun tickOf(value: Float): Int = (value * 20f).roundToInt()
