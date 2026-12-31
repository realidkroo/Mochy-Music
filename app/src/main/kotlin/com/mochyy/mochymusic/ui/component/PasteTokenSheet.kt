// the token from the page discord's sign-in ends on, typed or pasted in for a phone that didn't open mochy from that page; the store and socials both use it

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import kotlinx.coroutines.launch

/** [redeem] answers null once signed in, or what went wrong, said the way the sheet shows it */
fun PopupSheetState.showPasteTokenSheet(redeem: suspend (String) -> String?) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        PasteTokenContent(redeem, onDone = { sheet?.dismiss() })
    }
}

@Composable
private fun PasteTokenContent(redeem: suspend (String) -> String?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var token by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun send() {
        if (busy || token.isBlank()) return
        keyboard?.hide()
        busy = true
        problem = null
        scope.launch {
            val result = redeem(token.trim())
            busy = false
            if (result == null) onDone() else problem = result
        }
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(stringResource(R.string.paste_token_title), color = SearchColors.Primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        SheetTextField(
            value = token,
            onValueChange = {
                token = it
                problem = null
            },
            placeholder = stringResource(R.string.paste_token_hint),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { send() }),
        )
        problem?.let {
            Text(it, color = ProblemRed, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
        }
        Spacer(Modifier.height(14.dp))
        SheetPillButton(
            text = stringResource(if (busy) R.string.paste_token_checking else R.string.paste_token_sign_in),
            onClick = { send() },
            enabled = token.isNotBlank() && !busy,
        )
    }
}

private val ProblemRed = Color(0xFFFF8A80)
