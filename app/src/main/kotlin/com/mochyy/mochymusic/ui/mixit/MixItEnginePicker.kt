// the transition editor's engine menu: which listener finds the beats, bars and singing it works from

package com.mochyy.mochymusic.ui.mixit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.CrossmixEngineIcon
import com.mochyy.mochymusic.ui.component.CrossmixEngineOption
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.indexOfEngine
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

/** the picked engine's icon in the editor's header, next to presets */
@Composable
internal fun MixItEngineButton(engine: CrossmixEngineOption, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.crossmix_engine_choose)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressBounce(interaction)
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        CrossmixEngineIcon(engine, 20.dp)
    }
}

internal fun PopupSheetState.showMixItEnginePicker(
    engines: List<CrossmixEngineOption>,
    currentId: String,
    onSelect: (String) -> Unit,
) {
    var selected by mutableStateOf(engines[engines.indexOfEngine(currentId)].id)
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(
        surface = MixItColors.SheetSurface,
        buttonBar = {
            MixItGoldActionButton(
                text = stringResource(R.string.mixit_select),
                onClick = {
                    onSelect(selected)
                    handle?.dismiss()
                },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.crossmix_engine_title),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = Color.White,
            )
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                engines.forEach { engine ->
                    MixItPickRow(engine.name, picked = selected == engine.id, onClick = { selected = engine.id }) {
                        CrossmixEngineIcon(engine, 32.dp)
                    }
                }
            }
        }
    }
}

/** one choice in the editor's menus: gold with a check while it's picked, with room for a picture in front */
@Composable
internal fun MixItPickRow(label: String, picked: Boolean, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (picked) MixItColors.GoldSoft else MixItColors.CardSurface)
            .border(
                width = if (picked) 1.5.dp else 1.dp,
                color = if (picked) MixItColors.Gold else Color.White.copy(alpha = 0.06f),
                shape = RoundedCornerShape(14.dp),
            )
            .selectable(selected = picked, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (leading == null) 14.dp else 11.dp),
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = if (picked) MixItColors.GoldBright else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (picked) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(22.dp).clip(CircleShape).background(MixItColors.Gold),
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = MixItColors.OnGold,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
