// before the first sign in to a service that syncs the library, when other platforms already brought music in: sync those imports too, or keep them out

package com.mochyy.mochymusic.ui.screens.settings.integrations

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.ServiceSyncEngine
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.screens.settings.modules.ChoiceWarningContent
import com.mochyy.mochymusic.ui.screens.settings.modules.TypedWarningContent
import com.mochyy.mochymusic.ui.screens.settings.modules.WarningChoice
import kotlinx.coroutines.launch

/** gives back a function that runs its [onGo] once the import question for that service has its answer, or straight away when there's nothing to ask */
@Composable
internal fun rememberImportSyncGuard(): (serviceId: String, serviceName: String, onGo: () -> Unit) -> Unit {
    val context = LocalContext.current
    val overlay = LocalZoomOutOverlayState.current
    val scope = rememberCoroutineScope()
    return remember(context, overlay, scope) {
        { serviceId, serviceName, onGo ->
            scope.launch {
                val engine = ServiceSyncEngine.from(context)
                if (engine == null || !engine.needsImportChoice(serviceId)) return@launch onGo()
                overlay.showImportSyncWarningSheet(serviceName) { keepOut ->
                    scope.launch {
                        engine.setImportChoice(serviceId, keepOut)
                        onGo()
                    }
                }
            }
        }
    }
}

// the warning, then the typed yes for whichever way the person picked; [onChosen] gets whether they keep other imports out
private fun PopupSheetState.showImportSyncWarningSheet(serviceName: String, onChosen: (keepOut: Boolean) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        ImportSyncWarningContent(
            serviceName = serviceName,
            onChosen = { keepOut ->
                sheet?.dismiss()
                onChosen(keepOut)
            },
            onCancel = { sheet?.dismiss() },
        )
    }
}

@Composable
private fun ImportSyncWarningContent(serviceName: String, onChosen: (Boolean) -> Unit, onCancel: () -> Unit) {
    // null while choosing, then whether the person keeps other imports out
    var keepOut by remember { mutableStateOf<Boolean?>(null) }
    BackHandler(enabled = keepOut != null) { keepOut = null }
    AnimatedContent(
        targetState = keepOut,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "importSyncWarning",
    ) { picked ->
        if (picked == null) {
            ChoiceWarningContent(
                title = stringResource(R.string.import_sync_warn_title),
                body = stringResource(R.string.import_sync_warn_body, serviceName),
                choices = listOf(
                    WarningChoice(R.drawable.ic_module_plug, stringResource(R.string.import_sync_accept)) { keepOut = false },
                    WarningChoice(R.drawable.ic_module_plug, stringResource(R.string.import_sync_keep_out)) { keepOut = true },
                ),
                note = stringResource(R.string.import_sync_keep_out_note),
                onGoBack = onCancel,
            )
        } else {
            val phrase = stringResource(if (picked) R.string.import_sync_keep_out_phrase else R.string.import_sync_accept_phrase)
            TypedWarningContent(
                title = stringResource(R.string.import_sync_sure_title),
                body = if (picked) stringResource(R.string.import_sync_keep_out_body) else stringResource(R.string.import_sync_accept_body, serviceName),
                prompt = stringResource(R.string.warning_type_this, phrase),
                phrase = phrase,
                onMatched = { onChosen(picked) },
                onGoBack = { keepOut = null },
            )
        }
    }
}
