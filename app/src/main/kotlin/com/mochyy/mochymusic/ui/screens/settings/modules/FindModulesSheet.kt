// "find more sources": add a module from a pasted link, a zip on the phone or mochy's catalog, after seeing what it adds

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.ModuleRegistry.LinkCheck
import com.mochyy.mochymusic.modules.pack.PreparedPack
import com.mochyy.mochymusic.modules.security.ModuleTraffic
import com.mochyy.mochymusic.modules.web.WebModuleManifest
import com.mochyy.mochymusic.pack.PackModuleEntry
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.rememberResourcePainter
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.settings.devspace.openDevUrl
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ModulesViewModel
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal val ProblemColor = Color(0xFFFF8A80)
private const val ModulesTroubleUrl = "https://mochy.fun/wiki/#modules-trouble"

// android file pickers have no mime type for custom .mochypck files, so accept all files and check magic bytes on open
internal val ZipTypes = arrayOf("*/*")

/** opens the sheet; [onAdded] gets the new module's id once it's in, to open its page */
fun PopupSheetState.showFindModulesSheet(
    viewModel: ModulesViewModel,
    onOpenStore: (() -> Unit)? = null,
    onOpenSecurity: () -> Unit,
    onAdded: (String) -> Unit,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        FindModulesContent(
            viewModel = viewModel,
            onOpenSecurity = {
                sheet?.dismiss()
                onOpenSecurity()
            },
            onOpenStore = onOpenStore?.let { open ->
                {
                    sheet?.dismiss()
                    open()
                }
            },
            onAdded = { id ->
                sheet?.dismiss()
                onAdded(id)
            },
            onDismiss = { sheet?.dismiss() },
        )
    }
}

/** a module that's already been fetched and checked, from the module browser: the same last yes a pasted link gets */
fun PopupSheetState.showAddCheckedSheet(ready: LinkCheck.Ready, viewModel: ModulesViewModel, onAdded: (String) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(onClosed = { ready.code?.delete() }) {
        AddCheckedContent(
            ready = ready,
            viewModel = viewModel,
            onAdded = { id ->
                sheet?.dismiss()
                onAdded(id)
            },
            onCancel = { sheet?.dismiss() },
        )
    }
}

/** a .mochypck from the store, already fetched and checked: the same pack sheet one picked from the phone gets */
fun PopupSheetState.showAddCheckedPackSheet(prepared: PreparedPack, viewModel: ModulesViewModel, onAdded: (String) -> Unit) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        AddCheckedPackContent(
            prepared = prepared,
            viewModel = viewModel,
            onAdded = { id ->
                sheet?.dismiss()
                onAdded(id)
            },
            onCancel = {
                prepared.stagedFile.delete()
                sheet?.dismiss()
            },
        )
    }
}

@Composable
private fun AddCheckedPackContent(prepared: PreparedPack, viewModel: ModulesViewModel, onAdded: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    ModuleSheetBody(onGoBack = { if (!adding) onCancel() }) {
        ConfirmAddPack(
            prepared = prepared,
            adding = adding,
            storeReady = viewModel.storeReady,
            isTaken = { viewModel.isTaken(prepared.index.packId, it) },
            onInstall = { chosen ->
                adding = true
                scope.launch {
                    val added = viewModel.installPack(prepared, chosen, reviewed = true)
                    val first = added?.providerIds?.firstOrNull()
                    if (first != null) return@launch onAdded(first)
                    adding = false
                    problem = context.getString(R.string.modules_code_broken)
                }
            },
        )
        problem?.let { ProblemText(it) }
    }
}

@Composable
private fun AddCheckedContent(ready: LinkCheck.Ready, viewModel: ModulesViewModel, onAdded: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val overlay = LocalZoomOutOverlayState.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun doInstall(riskAccepted: Boolean = false) {
        adding = true
        scope.launch {
            val id = viewModel.install(ready, riskAccepted, reviewed = true)
            if (id != null) {
                if (ready.code != null) viewModel.acknowledgeScriptWarning(id)
                return@launch onAdded(id)
            }
            adding = false
            problem = context.getString(R.string.modules_code_broken)
        }
    }

    ModuleSheetBody(onGoBack = { if (!adding) onCancel() }) {
        ConfirmAdd(
            ready = ready,
            adding = adding,
            onAdd = {
                when {
                    ready.unverified -> overlay.showUnverifiedModuleSheet(ready.name, ready.author) { doInstall(riskAccepted = true) }
                    ready.code != null -> overlay.showScriptWarningSheet(targetName = ready.name, isCodeModule = true, onContinue = { doInstall() })
                    else -> doInstall()
                }
            },
        )
        if (ready.localNetwork || ready.phonePort != null) {
            Text(
                stringResource(if (ready.phonePort != null) R.string.module_this_phone_added else R.string.module_local_network_added),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 10.dp, start = 4.dp),
            )
        }
        problem?.let { ProblemText(it) }
    }
}

private sealed interface AddStep {
    data object Home : AddStep
    data object ByLink : AddStep
    data class Blocked(
        val reason: String,
        val creator: String? = null,
        val returnTo: AddStep = Home,
        val note: String? = null,
        val showHelp: Boolean = true,
    ) : AddStep
}

@Composable
private fun FindModulesContent(
    viewModel: ModulesViewModel,
    onOpenStore: (() -> Unit)?,
    onOpenSecurity: () -> Unit,
    onAdded: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val overlay = LocalZoomOutOverlayState.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var step by remember { mutableStateOf<AddStep>(AddStep.Home) }
    var link by rememberSaveable { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf<LinkCheck.Ready?>(null) }
    var readyPack by remember { mutableStateOf<PreparedPack?>(null) }
    // several links or files at once, checked and waiting for one yes
    var batch by remember { mutableStateOf<List<BatchItem>?>(null) }

    fun show(result: LinkCheck, origin: AddStep) {
        when (result) {
            is LinkCheck.Ready -> ready = result
            is LinkCheck.ReadyPack -> readyPack = result.prepared
            is LinkCheck.NotSigned -> {
                step = AddStep.Blocked(
                    reason = context.getString(R.string.modules_blocked_not_signed_body),
                    creator = result.author ?: result.name,
                    returnTo = origin,
                    note = context.getString(R.string.modules_blocked_not_signed_note),
                    showHelp = false,
                )
            }
            LinkCheck.NeedsHttp -> {
                step = AddStep.Blocked(
                    reason = context.getString(R.string.modules_blocked_http_body),
                    returnTo = origin,
                )
            }
            is LinkCheck.InvalidPack -> {
                step = AddStep.Blocked(
                    reason = plainPackProblem(context, result.reason),
                    returnTo = origin,
                )
            }
            else -> problem = linkProblem(context, result)
        }
    }

    // one thing gets the usual sheet for it, several get one list with a single yes for all of them
    fun checkAll(links: List<String>, files: List<Uri>, origin: AddStep) {
        if (checking || (links.isEmpty() && files.isEmpty())) return
        keyboard?.hide()
        checking = true
        problem = null
        scope.launch {
            if (links.size + files.size == 1) {
                show(links.firstOrNull()?.let { viewModel.check(it) } ?: viewModel.checkZip(files.first()), origin)
            } else {
                batch = checkBatch(viewModel, links, files.map { it to fileLabel(context, it) })
            }
            checking = false
        }
    }

    fun check(text: String) = checkAll(linksIn(text), emptyList(), origin = AddStep.ByLink)

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        checkAll(emptyList(), uris, origin = AddStep.Home)
    }

    val checkedBatch = batch
    val confirmingPack = readyPack
    val confirming = ready
    androidx.compose.runtime.DisposableEffect(confirming, checkedBatch) {
        onDispose {
            confirming?.code?.delete()
            checkedBatch?.forEach { (it.result as? LinkCheck.Ready)?.code?.delete() }
        }
    }

    BackHandler(enabled = checkedBatch == null && confirmingPack == null && confirming == null && step != AddStep.Home) {
        problem = null
        step = when (val cur = step) {
            is AddStep.Blocked -> cur.returnTo
            AddStep.ByLink -> AddStep.Home
            AddStep.Home -> AddStep.Home
        }
    }

    if (checkedBatch != null || confirmingPack != null || confirming != null) {
        fun cancelReview() {
            if (checking) return
            checkedBatch?.dropStaged()
            confirmingPack?.stagedFile?.delete()
            confirming?.code?.delete()
            batch = null
            readyPack = null
            ready = null
        }
        BackHandler { cancelReview() }
        ModuleSheetBody(::cancelReview) {
            if (checkedBatch != null) ReviewTitle(stringResource(R.string.modules_add_new_title))
            if (checkedBatch != null) {
                ConfirmBatch(
                    items = checkedBatch,
                    adding = checking,
                    onAdd = {
                        fun addAll() {
                            checking = true
                            scope.launch {
                                val added = installBatch(context, viewModel, checkedBatch)
                                checking = false
                                when {
                                    added.ids.size == 1 && added.failed.isEmpty() -> onAdded(added.ids.first())
                                    added.failed.isEmpty() -> {
                                        TopToaster.show(context.resources.getQuantityString(R.plurals.modules_batch_added, added.ids.size, added.ids.size))
                                        onDismiss()
                                    }
                                    else -> {
                                        TopToaster.error(context.getString(R.string.modules_batch_some_failed, added.ids.size, added.failed.joinToString(", ")))
                                        onDismiss()
                                    }
                                }
                            }
                        }
                        val code = checkedBatch.mapNotNull { (it.result as? LinkCheck.Ready)?.takeIf { r -> r.code != null && !r.unverified }?.name }
                        if (code.isNotEmpty()) {
                            overlay.showScriptWarningSheet(targetName = code.joinToString(", "), isCodeModule = true, onContinue = ::addAll)
                        } else {
                            addAll()
                        }
                    },
                )
            } else if (confirmingPack != null) {
                ConfirmAddPack(
                    prepared = confirmingPack,
                    adding = checking,
                    storeReady = viewModel.storeReady,
                    isTaken = { viewModel.isTaken(confirmingPack.index.packId, it) },
                    onInstall = { chosen ->
                        checking = true
                        scope.launch {
                            val added = viewModel.installPack(confirmingPack, chosen, reviewed = true)
                            val firstId = added?.providerIds?.firstOrNull()
                            if (firstId != null) {
                                if (added.skipped.isNotEmpty()) {
                                    val lines = added.skipped.joinToString("\n") {
                                        context.getString(R.string.modules_pack_skipped, it.name, it.reason.replaceFirstChar(Char::lowercase))
                                    }
                                    Toast.makeText(context, lines, Toast.LENGTH_LONG).show()
                                }
                                return@launch onAdded(firstId)
                            }
                            checking = false
                            readyPack = null
                            step = AddStep.Blocked(
                                reason = context.getString(R.string.modules_code_broken),
                                creator = confirmingPack.index.author.takeIf { it.isNotBlank() },
                            )
                        }
                    },
                )
            } else if (confirming != null) {
                fun doInstall(riskAccepted: Boolean = false) {
                    checking = true
                    scope.launch {
                        val id = viewModel.install(confirming, riskAccepted, reviewed = true)
                        if (id != null) {
                            if (confirming.code != null) viewModel.acknowledgeScriptWarning(id)
                            return@launch onAdded(id)
                        }
                        checking = false
                        ready = null
                        step = AddStep.Blocked(
                            reason = context.getString(R.string.modules_code_broken),
                            creator = confirming.name,
                        )
                    }
                }
                ConfirmAdd(
                    ready = confirming,
                    adding = checking,
                    onAdd = {
                        when {
                            confirming.unverified -> overlay.showUnverifiedModuleSheet(confirming.name, confirming.author) { doInstall(riskAccepted = true) }
                            confirming.code != null -> overlay.showScriptWarningSheet(targetName = confirming.name, isCodeModule = true, onContinue = { doInstall() })
                            else -> doInstall()
                        }
                    },
                )
            }
        }
        return
    }

    AnimatedContent(
        targetState = step,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "addModuleStep",
    ) { current ->
        when (current) {
            AddStep.Home -> AddModuleHomeStep(
                checking = checking,
                problem = problem,
                onPickZip = {
                    problem = null
                    zipPicker.launch(ZipTypes)
                },
                onAddByLink = {
                    problem = null
                    step = AddStep.ByLink
                },
                onOpenStore = onOpenStore,
                onGoBack = onDismiss,
            )

            AddStep.ByLink -> AddModuleByLinkStep(
                link = link,
                checking = checking,
                problem = problem,
                onLinkChange = {
                    link = it
                    problem = null
                },
                onCheck = { check(link) },
                onGoBack = {
                    problem = null
                    step = AddStep.Home
                },
            )

            is AddStep.Blocked -> BlockedModuleContent(
                reason = current.reason,
                creator = current.creator,
                note = current.note,
                showHelp = current.showHelp,
                onOpenSecurity = if (!current.showHelp) onOpenSecurity else null,
                onGoBack = {
                    problem = null
                    step = current.returnTo
                },
            )
        }
    }
}

@Composable
private fun AddModuleHomeStep(
    checking: Boolean,
    problem: String?,
    onPickZip: () -> Unit,
    onAddByLink: () -> Unit,
    onOpenStore: (() -> Unit)?,
    onGoBack: () -> Unit,
) {
    ModuleSheetBody(onGoBack) {
        Text(
            text = stringResource(R.string.modules_add_new_title),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.03).em,
        )
        Spacer(Modifier.height(18.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AddSourceTile(
                iconRes = R.drawable.ic_module_zip,
                label = stringResource(R.string.modules_add_zip_tile),
                enabled = !checking,
                onClick = onPickZip,
                modifier = Modifier.weight(1f),
            )
            AddSourceTile(
                iconRes = R.drawable.ic_module_plug,
                label = stringResource(R.string.modules_add_link_tile),
                iconRotation = 45f,
                enabled = !checking,
                onClick = onAddByLink,
                modifier = Modifier.weight(1f),
            )
        }

        if (checking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 14.dp, start = 4.dp),
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.modules_link_checking),
                    color = Color.White.copy(alpha = 0.72f),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                )
            }
        }
        problem?.let { ProblemText(it) }

        if (onOpenStore != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.modules_add_or),
                color = Color.White.copy(alpha = 0.65f),
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF2B2B2F))
                    .clickable(enabled = !checking, onClick = onOpenStore)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Image(
                    painter = rememberResourcePainter(R.drawable.mochy_box),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(50.dp),
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.settings_module_store),
                    color = Color.White,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.02).em,
                )
            }
        }

    }
}

// a dark tile with an icon and a label, the add module sheet's two ways in and every warning's choices
@Composable
internal fun AddSourceTile(
    iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRotation: Float = 0f,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(70.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2B2B2F))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(26.dp)
                .rotate(iconRotation),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun AddModuleByLinkStep(
    link: String,
    checking: Boolean,
    problem: String?,
    onLinkChange: (String) -> Unit,
    onCheck: () -> Unit,
    onGoBack: () -> Unit,
) {
    val context = LocalContext.current
    val linkCount = linksIn(link).size
    ModuleSheetBody(onGoBack) {
        Text(
            text = stringResource(R.string.modules_add_new_title),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.03).em,
        )
        Spacer(Modifier.height(16.dp))

        // Rounded pill URL input matching the guideline
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.22f))
                .padding(horizontal = 18.dp, vertical = 13.dp),
        ) {
            if (link.isEmpty()) {
                Text(
                    text = stringResource(R.string.modules_link_hint),
                    color = Color.White.copy(alpha = 0.48f),
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                )
            }
            BasicTextField(
                value = link,
                onValueChange = onLinkChange,
                textStyle = TextStyle(
                    color = Color.White,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                ),
                cursorBrush = SolidColor(Color.White),
                singleLine = false,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { if (linkCount > 0 && !checking) onCheck() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        problem?.let { ProblemText(it) }

        if (linkCount > 0 || checking) {
            Spacer(Modifier.height(12.dp))
            SheetPillButton(
                text = when {
                    checking -> stringResource(R.string.modules_link_checking)
                    linkCount > 1 -> pluralStringResource(R.plurals.modules_links_check, linkCount, linkCount)
                    else -> stringResource(R.string.modules_link_check)
                },
                onClick = onCheck,
                enabled = linkCount > 0 && !checking,
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.modules_rules_heading),
            color = Color.White.copy(alpha = 0.85f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        val rules = listOf(
            R.string.modules_rule_1,
            R.string.modules_rule_2,
            R.string.modules_rule_3,
            R.string.modules_rule_4,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rules.forEach { res ->
                Text(
                    text = stringResource(res),
                    color = Color.White.copy(alpha = 0.78f),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
            Text(
                text = stringResource(R.string.modules_rule_5),
                color = Color.White.copy(alpha = 0.88f),
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { context.openDevUrl(ModulesTroubleUrl) }
                    .padding(vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.modules_rules_footnote),
            color = Color.White.copy(alpha = 0.72f),
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )

    }
}

/** why a link or a zip didn't turn into a module, in words people can act on; null when it did */
internal fun linkProblem(context: android.content.Context, result: LinkCheck): String? = when (result) {
    is LinkCheck.Ready -> null
    is LinkCheck.ReadyPack -> null
    is LinkCheck.InvalidPack -> plainPackProblem(context, result.reason)
    LinkCheck.NotALink -> context.getString(R.string.modules_link_not_a_link)
    LinkCheck.NeedsHttp -> context.getString(R.string.modules_link_needs_http)
    LinkCheck.Unreachable -> context.getString(R.string.modules_link_unreachable)
    LinkCheck.NotAModule -> context.getString(R.string.modules_link_not_a_module)
    LinkCheck.Website -> context.getString(R.string.modules_link_website)
    LinkCheck.NotAZip -> context.getString(R.string.modules_file_not_a_zip)
    LinkCheck.NeedsUrl -> context.getString(R.string.modules_file_needs_url)
    is LinkCheck.NotSigned -> context.getString(R.string.modules_file_not_signed)
    LinkCheck.NoRelease -> context.getString(R.string.modules_github_no_release)
    LinkCheck.NoModuleInRelease -> context.getString(R.string.modules_github_no_module)
}

@Composable
internal fun ProblemText(text: String) {
    Text(text, color = ProblemColor, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
}

@Composable
private fun ReviewTitle(title: String) {
    Text(title, color = Color.White, fontFamily = InterFontFamily, fontSize = 26.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.03).em)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun RequestedWebsites(hosts: Set<String>) {
    var expanded by remember(hosts) { mutableStateOf(false) }
    Spacer(Modifier.height(22.dp))
    Text(stringResource(R.string.module_requested_access), color = Color.White, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    if (hosts.isEmpty()) {
        Text(stringResource(R.string.module_no_network), color = SearchColors.Secondary, fontSize = 13.sp)
    }
    hosts.take(if (expanded) hosts.size else 3).forEach { host ->
        Text(
            host, color = Color.White, fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 6.dp)
                .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    if (!expanded && hosts.size > 3) {
        Text(
            stringResource(R.string.module_more_hosts, hosts.size - 3),
            color = Color.White, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .clickable { expanded = true }.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ConfirmAdd(ready: LinkCheck.Ready, adding: Boolean, onAdd: () -> Unit) {
    val manifest = remember(ready) { WebModuleManifest.parse(ready.manifestText) }
    val domains = remember(ready) {
        setOfNotNull(ready.base?.toHttpUrlOrNull()?.host) + ModuleTraffic.domains(manifest?.domains.orEmpty())
    }
    ReviewTitle(stringResource(if (ready.alreadyAdded) R.string.module_review_update else R.string.module_review_add))
    Row(verticalAlignment = Alignment.CenterVertically) {
        ModuleLogo(ready.from, ready.name, size = 54)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ready.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            Text(listOfNotNull(ready.author ?: manifest?.author, ready.from).joinToString(" · "),
                color = SearchColors.Secondary, fontSize = 13.sp, maxLines = 3)
        }
    }
    Spacer(Modifier.height(22.dp))
    Text(stringResource(R.string.module_kind), color = Color.White, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    FeatureChips(ready.adds)
    if (ready.needsReview) Text(stringResource(R.string.module_review_needed), color = Color.White)
    if (domains.isNotEmpty() || ready.unverified) RequestedWebsites(domains)
    if (ready.unverified) {
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.module_script_isolated), color = Color.White, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        val fingerprint = ready.signer ?: ready.approvedHash.orEmpty()
        val label = if (ready.signer == null) R.string.module_unsigned_hash else R.string.module_script_cert
        Text(stringResource(label, fingerprint), color = SearchColors.Secondary, fontSize = 12.sp, lineHeight = 17.sp)
        if (ready.keyChanged) Text(stringResource(R.string.module_identity_change), color = ProblemColor)
    } else if (ready.code != null) {
        Text(stringResource(R.string.modules_confirm_code_note), color = Color(0xFFFFB340), fontSize = 13.sp)
    }
    manifest?.support?.let { Text(it.url.take(220), color = SearchColors.Secondary) }
    Spacer(Modifier.height(18.dp))
    Text(
        stringResource(if (ready.alreadyAdded) R.string.modules_confirm_update else R.string.modules_confirm_add),
        color = SearchColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp,
    )
    Spacer(Modifier.height(16.dp))
    SheetPillButton(text = stringResource(if (adding) R.string.modules_adding else R.string.modules_add, ready.name), onClick = onAdd, enabled = !adding)
}

/** confirmation and trust consent card shown before installing any verified .mochypck pack */
@Composable
private fun ConfirmAddPack(
    prepared: PreparedPack,
    adding: Boolean,
    storeReady: Boolean,
    isTaken: (String?) -> Boolean,
    onInstall: (List<PackModuleEntry>) -> Unit,
) {
    ReviewTitle(stringResource(R.string.module_review_add))
    val index = prepared.index
    val context = LocalContext.current
    val problems = remember(prepared) { prepared.bundled.associate { it.entry to bundledProblem(context, it, storeReady, isTaken) } }
    // the pack's author picks which start on; the person can switch any of them off before adding
    var chosen by remember(prepared) {
        mutableStateOf(prepared.bundled.map { it.entry }.filter { it.selectedByDefault && problems[it] == null }.toSet())
    }
    val caps = index.capabilitySet.map { it.label }.sorted()
    val badgeBg = if (prepared.official) Color(0xFF1F3B2C) else Color(0xFF3E2D15)
    val badgeFg = if (prepared.official) Color(0xFF69F0AE) else Color(0xFFFFB340)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LabColors.Card)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModuleLogo(index.packId, index.name, size = 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(index.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (prepared.keyChanged) Text(stringResource(R.string.module_key_change, prepared.signerSha256.orEmpty()), color = badgeFg)
                Text(
                    "${prepared.fileName} · v${index.version}" + index.author.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                    color = SearchColors.Secondary,
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(badgeBg)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(if (prepared.official) R.string.modules_pack_verified else R.string.modules_pack_community),
                color = badgeFg,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (!prepared.official) RequestedWebsites(prepared.domains)
        if (index.description.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(index.description, color = SearchColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (caps.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                caps.joinToString(" · "),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.modules_pack_providers_count, index.providers.size),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        index.providers.forEach { provider ->
            Text(
                "• ${provider.name}",
                color = SearchColors.Secondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
        PackBundledList(
            bundled = prepared.bundled,
            problems = problems,
            chosen = chosen,
            onToggle = { entry, on -> chosen = if (on) chosen + entry else chosen - entry },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.modules_pack_fingerprint, prepared.packSha256.take(32) + "…"),
            color = SearchColors.Secondary,
            fontSize = 11.sp,
        )
        if (!prepared.official) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.modules_pack_trust_body),
                color = Color(0xFFFFB340),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    SheetPillButton(
        text = stringResource(if (adding) R.string.modules_adding else R.string.modules_add, index.name),
        onClick = { onInstall(prepared.bundled.map { it.entry }.filter { it in chosen && problems[it] == null }) },
        enabled = !adding,
    )
}
