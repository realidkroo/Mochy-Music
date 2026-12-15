// the audio quality page's sheets: a provider's quality picker, and the list of providers to add back to an order

package com.mochyy.mochymusic.ui.screens.audiolab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.graph.QualityView
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.StackIcon
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetIcon
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.settings.ChoiceMark
import com.mochyy.mochymusic.ui.screens.settings.appmanager.StackIconView
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableSystemBars

internal data class AddableProvider(
    val id: String,
    val name: String,
    val icon: StackIcon,
    val needsEnable: Boolean,
    val subtitle: String?,
)

internal fun buildAddableProviders(
    slotRows: List<StackRow>,
    entries: List<ModuleEntry>,
    youTubeOn: Boolean,
    signInHint: String,
    offHint: String,
): List<AddableProvider> {
    val result = mutableListOf<AddableProvider>()
    val seen = mutableSetOf<String>()

    // paused providers already belong to this slot, just hidden from the active chain
    slotRows.filter { it.paused }.forEach { row ->
        seen += row.id
        val subtitle = when {
            row.needsSignIn -> signInHint
            row.id == SourceModules.YouTubeId && !youTubeOn -> offHint
            else -> null
        }
        result += AddableProvider(
            id = row.id,
            name = row.name,
            icon = row.icon,
            needsEnable = row.id == SourceModules.YouTubeId && !youTubeOn,
            subtitle = subtitle,
        )
    }

    // installed audio modules currently toggled off can also be turned on straight from +
    entries.filter { it.adds(ModuleFeature.AudioSource) && !it.enabled && it.id !in seen }.forEach { entry ->
        seen += entry.id
        val icon = providerLogo(entry.id)?.let(StackIcon::Drawable) ?: StackIcon.Module(entry.id, entry.icon)
        result += AddableProvider(
            id = entry.id,
            name = entry.module.info.name,
            icon = icon,
            needsEnable = true,
            subtitle = offHint,
        )
    }

    return result
}

internal fun PopupSheetState.showProviderQualitySheet(
    row: StackRow,
    slot: Slot,
    qualityView: QualityView?,
    metered: Boolean,
    onPick: (String) -> Unit,
    onOpenModule: (String) -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(tag = "provider_quality_${slot.name}_${row.id}") {
        ProviderQualitySheetBody(
            row = row,
            slot = slot,
            qualityView = qualityView,
            metered = metered,
            onPick = { optionId ->
                onPick(optionId)
                sheet?.dismiss()
            },
            onOpenModule = {
                sheet?.dismiss()
                onOpenModule(row.id)
            },
            onDismiss = { sheet?.dismiss() },
        )
    }
}

@Composable
private fun ProviderQualitySheetBody(
    row: StackRow,
    slot: Slot,
    qualityView: QualityView?,
    metered: Boolean,
    onPick: (String) -> Unit,
    onOpenModule: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalMochyHaptics.current
    val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom(), bottom = 14.dp + navBottom),
    ) {
        // the provider's own icon heads its sheet
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            StackIconView(row.icon, row.name, size = 64)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = row.name,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(if (slot == Slot.Download) R.string.aq_sheet_download_sub else R.string.aq_sheet_stream_sub),
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            color = MutedText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))

        if (qualityView != null && qualityView.options.isNotEmpty()) {
            qualityView.options.forEach { option ->
                SheetOptionRow(
                    title = option.label,
                    leading = { ChoiceMark(option.id == qualityView.picked) },
                    trailing = { FormatValue(formatTags(row.id, slot, option.id, option.label, metered).filterNot { it.equals(option.label, ignoreCase = true) }) },
                    onClick = {
                        haptics.play(HapticCue.TICK)
                        onPick(option.id)
                    },
                )
            }
        } else if (row.id == MonochromeModule.Id) {
            // it has no choice to make: it always sends the best it has
            SheetOptionRow(
                title = stringResource(R.string.aq_quality_hires),
                leading = { ChoiceMark(true) },
                trailing = { FormatValue(listOf("FLAC")) },
                onClick = onDismiss,
            )
        } else {
            SheetOptionRow(
                title = stringResource(R.string.aq_quality_auto),
                leading = { ChoiceMark(true) },
                onClick = onDismiss,
            )
        }

        if (row.id != SourceModules.YouTubeId) {
            Spacer(Modifier.height(4.dp))
            SheetOptionRow(
                title = stringResource(R.string.aq_module_settings, row.name),
                subtitle = if (row.needsSignIn) stringResource(R.string.aq_status_sign_in) else null,
                leading = { SheetIcon(R.drawable.settings) },
                trailing = {
                    Icon(
                        painter = painterResource(R.drawable.navigate_next),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onOpenModule,
            )
        }
    }
}

// what a quality comes out as, small and quiet at the row's end
@Composable
private fun FormatValue(tags: List<String>) {
    Text(
        text = tags.joinToString(" · "),
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.3.sp,
        color = MutedText,
        maxLines = 1,
    )
}

internal fun PopupSheetState.showAddProviderSheet(
    slot: Slot,
    candidates: List<AddableProvider>,
    onAdd: (AddableProvider) -> Unit,
    onBrowseModules: () -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(tag = "add_provider_${slot.name}") {
        val haptics = LocalMochyHaptics.current
        val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom(), bottom = 14.dp + navBottom),
        ) {
            SheetLabel(
                text = stringResource(R.string.aq_add_provider),
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
            if (candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.aq_add_provider_empty),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = MutedText,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            } else {
                candidates.forEach { item ->
                    SheetOptionRow(
                        title = item.name,
                        subtitle = item.subtitle,
                        leading = { StackIconView(item.icon, item.name, size = 32) },
                        trailing = {
                            Icon(
                                painter = painterResource(R.drawable.add),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.70f),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            haptics.play(HapticCue.CONFIRM)
                            onAdd(item)
                            sheet?.dismiss()
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            SheetOptionRow(
                title = stringResource(R.string.aq_open_modules),
                leading = { SheetIcon(R.drawable.library_add) },
                trailing = {
                    Icon(
                        painter = painterResource(R.drawable.navigate_next),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    sheet?.dismiss()
                    onBrowseModules()
                },
            )
        }
    }
}
