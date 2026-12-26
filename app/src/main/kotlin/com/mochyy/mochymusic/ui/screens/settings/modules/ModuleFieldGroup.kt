// a module's settings as one card of rows, laid out like mochy's own settings pages are right now: switches, sliders, lists and lines to type in

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.FieldKind
import com.mochyy.mochymusic.module.ModuleField
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.modules.skin.SettingRow
import com.mochyy.mochymusic.modules.skin.SkinControlsParser
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.modules.skin.parseHexColor
import com.mochyy.mochymusic.modules.web.FieldRange
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.ChoiceRows
import com.mochyy.mochymusic.ui.component.DefaultPlayerSeekBarSlider
import com.mochyy.mochymusic.ui.component.LocalMenuPopups
import com.mochyy.mochymusic.ui.component.LookSettingsCard
import com.mochyy.mochymusic.ui.component.LookSettingsHeader
import com.mochyy.mochymusic.ui.component.LookSettingsRow
import com.mochyy.mochymusic.ui.component.PopupOpening
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.component.VisibleSettingsRow
import com.mochyy.mochymusic.ui.component.settingsDivider
import com.mochyy.mochymusic.ui.screens.audiolab.LabSegmented
import com.mochyy.mochymusic.ui.screens.audiolab.LabSelect
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookTheme
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

@Composable
internal fun PageSettingGroupBlock(block: PageBlock.SettingGroup, page: PageContext) =
    ModuleFieldGroup(block.title, block.rows, page.entry) { key, value -> page.onField(page.entry.id, key, value) }

@Composable
internal fun ModuleFieldGroup(title: String?, rows: List<SettingRow>, entry: ModuleEntry, onField: (key: String, value: String) -> Unit) {
    val look = LookControls.settings ?: PlainRows
    val shown = remember(rows, entry.fields) { rows.mapNotNull { row -> entry.fields.firstOrNull { it.id == row.key }?.let { row to it } } }
    if (shown.isEmpty()) return
    val first = shown.firstOrNull { (row, _) -> row.condition?.holdsFor(entry.values) != false }?.second
    Column(Modifier.fillMaxWidth()) {
        title?.let { LookSettingsHeader(look, it, Modifier.padding(top = 8.dp)) }
        LookSettingsCard(look) {
            shown.forEach { (row, field) ->
                VisibleSettingsRow(row.condition?.holdsFor(entry.values)) {
                    val value = entry.values[field.id] ?: field.default
                    FieldRow(look, field, entry.ranges[field.id], value, row.segments, line = field !== first) { onField(field.id, it) }
                }
            }
        }
    }
}

@Composable
private fun FieldRow(look: SkinSettings, field: ModuleField, range: FieldRange?, value: String, segments: Boolean, line: Boolean, onChange: (String) -> Unit) {
    when {
        range != null -> UnderTitle(look, field.label, line, value) { SliderRow(field, value, range, onChange) }
        field.kind == FieldKind.Toggle -> {
            val on = value.equals("true", ignoreCase = true)
            val item = SettingsItem(
                title = { Text(field.label) },
                trailingContent = { AppSwitch(checked = on, onCheckedChange = { onChange(it.toString()) }) },
                onClick = { onChange((!on).toString()) },
            )
            LookSettingsRow(look, item, line)
        }
        field.kind == FieldKind.Select && field.options.isNotEmpty() -> ChoiceRow(look, field, value, segments, line, onChange)
        field.kind == FieldKind.Text -> UnderTitle(look, field.label, line) { ModuleTextField(field, value, onChange) }
    }
}

// a list opens as a popup at the row where the look has popups, and folds out under its title where it doesn't
@Composable
private fun ChoiceRow(look: SkinSettings, field: ModuleField, value: String, segments: Boolean, line: Boolean, onChange: (String) -> Unit) {
    val labels = remember(field) { field.options.map { it.label } }
    val index = field.options.indexOfFirst { it.id == value }.coerceAtLeast(0)
    val pick: (Int) -> Unit = { at -> field.options.getOrNull(at)?.let { onChange(it.id) } }
    val dots = remember(field) { field.options.map { parseHexColor(it.id) } }
    val dot: (@Composable (Int) -> Unit)? = if (dots.all { it != null }) { { at -> ColorDot(dots.getOrNull(at) ?: Color.White) } } else null
    val popups = LocalMenuPopups.current
    when {
        segments -> UnderTitle(look, field.label, line) { LabSegmented(labels, index, pick) }
        popups != null && LookControls.select?.popup == true && PopupOpening.forChoices() != null -> {
            val item = SettingsItem(
                title = { Text(field.label) },
                descriptionText = labels[index],
                trailingContent = { Icon(painterResource(R.drawable.unfold), null, tint = LookControls.color(look.chevronInk), modifier = Modifier.size(17.dp)) },
                onClick = {
                    PopupOpening.forChoices()?.let { opening ->
                        popups.showPopup(opening, locked = false, onClosed = {}) {
                            ChoiceRows(labels, index, dot) { at ->
                                pick(at)
                                popups.dismiss()
                            }
                        }
                    }
                },
            )
            LookSettingsRow(look, item, line)
        }
        else -> UnderTitle(look, field.label, line) { LabSelect(labels, index, pick, field.label, leading = dot) }
    }
}

// a row whose control needs the whole width, so it sits under the title
@Composable
private fun UnderTitle(look: SkinSettings, label: String, line: Boolean, value: String? = null, content: @Composable () -> Unit) {
    val ink = look.titleInk?.let { LookControls.color(it) } ?: LookTheme.ink ?: Color.White
    Column(Modifier.fillMaxWidth().settingsDivider(look, line, look.rowPadding).padding(horizontal = look.rowPadding, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = ink, fontSize = look.titleSize.sp, fontWeight = look.titleWeight, modifier = Modifier.weight(1f))
            value?.let { Text(it, color = LookControls.color(look.valueInk), fontSize = look.valueSize.sp) }
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

// kept a moment after the finger stops, so a drag isn't a save per pixel, while the app still follows it
@OptIn(FlowPreview::class)
@Composable
private fun SliderRow(field: ModuleField, saved: String, range: FieldRange, onSave: (String) -> Unit) {
    var value by remember(field.id) { mutableFloatStateOf(saved.toFloatOrNull()?.coerceIn(range.start, range.end) ?: range.start) }
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(field.id) { snapshotFlow { value }.drop(1).debounce(80).collect { save(fieldNumber(it)) } }
    val steps = range.step?.let { (((range.end - range.start) / it).roundToInt() - 1).coerceIn(0, 200) } ?: 0
    DefaultPlayerSeekBarSlider(value = value, onValueChange = { value = it }, valueRange = range.start..range.end, steps = steps, enabled = true)
}

@Composable
private fun ColorDot(color: Color) {
    Box(Modifier.size(18.dp).clip(CircleShape).background(color).drawBehind { drawCircle(Color.White.copy(alpha = 0.25f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) })
}

// mochy's own rows for a module that groups its settings without a look restyling them
private val PlainRows: SkinSettings by lazy { SkinControlsParser.settings(JsonObject(emptyMap())) }
