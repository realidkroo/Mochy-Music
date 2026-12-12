package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.security.ScriptFinding
import com.mochyy.mochymusic.modules.security.ScriptScanResult
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.settings.devspace.openDevUrl
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable

private val WarnAccent = Color(0xFFFFB340)
private val WarnFill = Color(0x26FFB340)
private val BlockAccent = Color(0xFFFF6B63)
private val BlockDiamond = Color(0xFFC56C6C)
private val BlockFill = Color(0x26FF453A)
private val SafeAccent = Color(0xFF4CD964)
private val SafeFill = Color(0x1F30D158)
private val WarningCardShape by squarable { RoundedCornerShape(20.dp) }
private const val MochyDevUrl = "https://mochy.dev"

// pops up before running or adding a script / code module so nobody installs sketchy stuff blind
internal fun PopupSheetState.showScriptWarningSheet(
    targetName: String,
    isCodeModule: Boolean,
    scan: ScriptScanResult? = null,
    onContinue: () -> Unit,
    onCancel: () -> Unit = {},
) {
    var sheet: PopupSheetHandle? = null
    var continued = false
    sheet = showWithHandle(onClosed = { if (!continued) onCancel() }) {
        ScriptWarningContent(
            targetName = targetName,
            isCodeModule = isCodeModule,
            scan = scan,
            onContinue = {
                continued = true
                sheet?.dismiss()
                onContinue()
            },
            onCancel = { sheet?.dismiss() },
        )
    }
}

// shown when the scanner catches a script poking creds, localhost, or mochy internals
internal fun PopupSheetState.showScriptBlockedSheet(
    targetName: String,
    scan: ScriptScanResult,
) {
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        ScriptBlockedContent(
            targetName = targetName,
            findings = scan.findings.filter { it.blocked }.ifEmpty { scan.findings },
            onClose = { sheet?.dismiss() },
        )
    }
}

@Composable
private fun ScriptWarningContent(
    targetName: String,
    isCodeModule: Boolean,
    scan: ScriptScanResult?,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val warnings = scan?.findings?.filter { !it.blocked }.orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom(), bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(WarnFill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.warning), null, tint = WarnAccent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (isCodeModule) R.string.module_script_warn_code_title else R.string.module_script_warn_title),
                    color = Color.White, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                )
                Text(
                    targetName, color = SearchColors.Secondary, fontFamily = InterFontFamily, fontSize = 13.sp, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(if (isCodeModule) R.string.module_script_warn_code_body else R.string.module_script_warn_body),
            color = SearchColors.Secondary, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp,
        )

        Spacer(Modifier.height(16.dp))
        SecurityInfoCard(
            title = stringResource(R.string.module_script_sandbox_title),
            body = stringResource(R.string.module_script_sandbox_body),
            fill = SafeFill,
            titleColor = SafeAccent,
        )

        Spacer(Modifier.height(10.dp))
        SecurityInfoCard(
            title = stringResource(R.string.module_script_risks_title),
            body = stringResource(R.string.module_script_risks_body),
            fill = LabColors.Card,
            titleColor = Color.White,
        )

        if (scan != null && scan.scriptNames.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SecurityInfoCard(
                title = stringResource(R.string.module_script_files_title),
                body = scan.scriptNames.joinToString("\n") { "• $it" },
                fill = LabColors.Card,
                titleColor = Color.White,
            )
        }

        if (warnings.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SecurityInfoCard(
                title = stringResource(R.string.module_script_flags_title),
                body = warnings.joinToString("\n") { "• ${it.file}: ${it.detail}" },
                fill = WarnFill,
                titleColor = WarnAccent,
            )
        }

        Spacer(Modifier.height(20.dp))
        SheetPillButton(text = stringResource(R.string.module_script_warn_continue), onClick = onContinue)
        Text(
            stringResource(R.string.modules_cancel),
            color = SearchColors.Secondary,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onCancel)
                .padding(vertical = 10.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ScriptBlockedContent(
    targetName: String,
    findings: List<ScriptFinding>,
    onClose: () -> Unit,
) {
    BlockedModuleContent(
        reason = stringResource(R.string.module_script_blocked_body),
        creator = targetName.takeIf { it.isNotBlank() },
        detailsTitle = if (findings.isNotEmpty()) stringResource(R.string.module_script_blocked_reasons) else null,
        detailsBody = findings.takeIf { it.isNotEmpty() }?.joinToString("\n") { "• ${it.file}: ${it.detail}" },
        onGoBack = onClose,
    )
}

/** Shared "Blocked" sheet view with diamond warning badge, user/dev guidance, and go back pill. */
@Composable
internal fun BlockedModuleContent(
    reason: String,
    creator: String? = null,
    detailsTitle: String? = null,
    detailsBody: String? = null,
    note: String? = null,
    showHelp: Boolean = true,
    onGoBack: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom() + 18.dp, bottom = 12.dp),
    ) {
        WarningHeader(stringResource(R.string.modules_blocked_title))

        Spacer(Modifier.height(22.dp))
        Text(
            text = reason,
            color = Color.White.copy(alpha = 0.88f),
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        if (note != null) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = note,
                color = Color.White.copy(alpha = 0.88f),
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }

        if (!detailsTitle.isNullOrBlank() && !detailsBody.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            SecurityInfoCard(
                title = detailsTitle,
                body = detailsBody,
                fill = BlockFill,
                titleColor = BlockAccent,
            )
        }

        if (showHelp) BlockedHelp(creator, onOpenDevUrl = { context.openDevUrl(MochyDevUrl) })

        Spacer(Modifier.height(32.dp))
        ModuleGoBackButton(onClick = onGoBack)
    }
}

// what a person or the module's maker can do about a block
@Composable
private fun BlockedHelp(creator: String?, onOpenDevUrl: () -> Unit) {
    Column {
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.modules_blocked_what_you_can_do),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.modules_blocked_as_user),
            color = Color.White.copy(alpha = 0.65f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (!creator.isNullOrBlank()) {
                stringResource(R.string.modules_blocked_contact_dev_named, creator)
            } else {
                stringResource(R.string.modules_blocked_contact_dev)
            },
            color = Color.White.copy(alpha = 0.88f),
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )

        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.modules_blocked_as_dev),
            color = Color.White.copy(alpha = 0.65f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.modules_blocked_dev_update),
            color = Color.White.copy(alpha = 0.88f),
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Text(
            text = stringResource(R.string.modules_blocked_dev_url),
            color = Color.White.copy(alpha = 0.9f),
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenDevUrl)
                .padding(vertical = 2.dp),
        )
    }
}

/** the coral diamond with its exclamation mark over a big centred title, the top of every warning sheet */
@Composable
internal fun WarningHeader(title: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BlockDiamond),
            )
            Text(
                text = "!",
                color = Color(0xFF18181A),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 30.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = (-0.03).em,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ModuleGoBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.modules_go_back),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun SecurityInfoCard(title: String, body: String, fill: Color, titleColor: Color) {
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(WarningCardShape)
            .background(fill)
            .padding(16.dp),
    ) {
        Text(title, color = titleColor, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(body, color = Color.White.copy(alpha = 0.78f), fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
