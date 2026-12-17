// duration and per-install consent for isolated zip code

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState

/** asks twice before code signed by someone else may run: how long for, then a typed yes; [onAllowed] gets whether it ends after a week */
internal fun PopupSheetState.showAllowUnverifiedSheet(onAllowed: (forAWeek: Boolean) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        AllowUnverifiedContent(
            onAllowed = { forAWeek ->
                sheet?.dismiss()
                onAllowed(forAWeek)
            },
            onCancel = { sheet?.dismiss() },
        )
    }
}

/** shown every time a module with someone else's code is added, even with the bypass on; [onAccepted] runs once the sentence is typed */
internal fun PopupSheetState.showUnverifiedModuleSheet(moduleName: String, author: String?, onAccepted: () -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        val name = listOfNotNull(moduleName, author).joinToString(" · ") { it.forPhrase() }
        val phrase = stringResource(R.string.module_accept_risk)
        TypedWarningContent(
            title = stringResource(R.string.unverified_add_title),
            body = stringResource(R.string.module_untrusted_detail, name),
            prompt = stringResource(R.string.warning_type_this, phrase),
            phrase = phrase,
            onMatched = {
                sheet?.dismiss()
                onAccepted()
            },
            onGoBack = { sheet?.dismiss() },
        )
    }
}

@Composable
private fun AllowUnverifiedContent(onAllowed: (Boolean) -> Unit, onCancel: () -> Unit) {
    // null while choosing, then whether the person picked the week
    var forAWeek by remember { mutableStateOf<Boolean?>(null) }
    BackHandler(enabled = forAWeek != null) { forAWeek = null }
    AnimatedContent(
        targetState = forAWeek,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "allowUnverified",
    ) { picked ->
        if (picked == null) {
            ChoiceWarningContent(
                title = stringResource(R.string.unverified_sure_title),
                body = stringResource(R.string.module_isolated_warning),
                choices = listOf(
                    WarningChoice(R.drawable.ic_module_plug, stringResource(R.string.unverified_for_a_week)) { forAWeek = true },
                    WarningChoice(R.drawable.ic_module_plug, stringResource(R.string.module_until_disabled)) { forAWeek = false },
                ),
                onGoBack = onCancel,
            )
        } else {
            val phrase = stringResource(R.string.module_allow_scripts)
            TypedWarningContent(
                title = stringResource(R.string.unverified_sure_title),
                body = stringResource(if (picked) R.string.module_grant_week else R.string.module_grant_ongoing),
                prompt = stringResource(R.string.warning_type_this, phrase),
                phrase = phrase,
                onMatched = { onAllowed(picked) },
                onGoBack = { forAWeek = null },
            )
        }
    }
}

// a name from a manifest made easy to type: one line, no control characters, not endless
private fun String.forPhrase(): String = filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.replace(Regex("\\s+"), " ").trim().take(40).trim()
