// the pieces every coral-diamond warning sheet is built from: a choice between two tiles, and a box the person has to type a sentence into

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

/** one tile of a warning's choice */
internal class WarningChoice(val iconRes: Int, val label: String, val onClick: () -> Unit)

/** a warning that asks the person to pick one of two tiles, with an optional line under them */
@Composable
internal fun ChoiceWarningContent(
    title: String,
    body: String,
    choices: List<WarningChoice>,
    onGoBack: () -> Unit,
    note: String? = null,
) {
    ModuleSheetBody(onGoBack) {
        WarningHeader(title)
        Spacer(Modifier.height(22.dp))
        WarningText(body)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            choices.forEach { choice ->
                AddSourceTile(
                    iconRes = choice.iconRes,
                    label = choice.label,
                    enabled = true,
                    onClick = choice.onClick,
                    iconRotation = 45f,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (note != null) {
            Spacer(Modifier.height(14.dp))
            WarningText(note, alpha = 0.65f, size = 13)
        }
    }
}

/** a warning that only lets the person through once they've typed [phrase] into the box; [prompt] is the line that tells them what to type */
@Composable
internal fun TypedWarningContent(
    title: String,
    body: String,
    prompt: String,
    phrase: String,
    onMatched: () -> Unit,
    onGoBack: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var typed by remember { mutableStateOf("") }
    // the yes runs once, so a letter typed after the match can't run it again
    var done by remember { mutableStateOf(false) }

    fun check(text: String) {
        if (done || text.typedForm() != phrase.typedForm()) return
        done = true
        keyboard?.hide()
        onMatched()
    }

    // the keyboard comes up on its own, so the person can start typing straight away
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    ModuleSheetBody(onGoBack) {
        WarningHeader(title)
        Spacer(Modifier.height(22.dp))
        WarningText(body)
        Spacer(Modifier.height(18.dp))
        WarningText(prompt, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(28.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .padding(horizontal = 18.dp, vertical = 13.dp),
        ) {
            BasicTextField(
                value = typed,
                onValueChange = { typed = it.take(80) },
                textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 14.sp),
                cursorBrush = SolidColor(Color.White),
                singleLine = true,
                // no autocorrect or capitals, the keyboard would otherwise change the words being typed
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { check(typed) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
        Spacer(Modifier.height(14.dp))
        SheetPillButton(
            text = stringResource(R.string.module_continue),
            enabled = !done && typed.typedForm() == phrase.typedForm(),
            onClick = { check(typed) },
        )
    }
}

// fill only the space offered by the draggable sheet, keeping back outside the scroller
@Composable
internal fun ModuleSheetBody(onGoBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().fillMaxHeight().padding(bottom = 12.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom() + 18.dp, bottom = 20.dp),
            content = content,
        )
        ModuleGoBackButton(onClick = onGoBack)
    }
}

@Composable
private fun WarningText(text: String, alpha: Float = 0.88f, size: Int = 14, weight: FontWeight = FontWeight.Medium) {
    Text(
        text = text,
        color = Color.White.copy(alpha = alpha),
        fontFamily = InterFontFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size + 6).sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

// what counts as typing the sentence right: any case, any spacing, curly quotes, a full stop at the end
private fun String.typedForm(): String =
    lowercase().replace('’', '\'').replace(Regex("\\s+"), " ").trim().removeSuffix(".")
