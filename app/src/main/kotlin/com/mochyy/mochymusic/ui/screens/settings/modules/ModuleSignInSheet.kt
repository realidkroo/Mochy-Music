// a module's sign-in in a sheet over its page: the library import's own browser bar, web view and apple scripts

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.modules.security.signInOriginKey
import com.mochyy.mochymusic.ui.component.DefaultDialog
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.screens.settings.importsync.CaptureWebContent
import com.mochyy.mochymusic.ui.screens.settings.importsync.onSignInTick
import com.mochyy.mochymusic.ui.screens.settings.importsync.passCookiesFor
import com.mochyy.mochymusic.ui.screens.settings.importsync.showBrowserSignInSheet
import com.mochyy.mochymusic.ui.screens.settings.importsync.spotifySignedInCookie
import com.mochyy.mochymusic.ui.screens.setup.onboarding.ProviderSquircle
import com.mochyy.mochymusic.viewmodels.ModulesViewModel

/** opens the module's sign-in; [onDone] hears how it went once the account is in, the sheet closes itself */
fun PopupSheetState.showModuleSignInSheet(module: MochyModule, viewModel: ModulesViewModel, onDone: (AccountState) -> Unit) {
    val spec = module.signIn ?: return
    val id = module.info.id
    val trusted = (id == ServiceIds.APPLE_MUSIC || id == ServiceIds.SPOTIFY) && viewModel.isOfficialOrBuiltIn(id)
    val validated = viewModel.validateSignIn(module, trusted)
    if (validated == null) {
        onDone(AccountState.Expired(com.mochyy.mochymusic.App.string(R.string.s3_sign_in_blocked)))
        return
    }
    val importService = if (trusted) when (id) {
        ServiceIds.APPLE_MUSIC -> AccountService.APPLE_MUSIC
        ServiceIds.SPOTIFY -> AccountService.SPOTIFY
        else -> null
    } else null
    val apple = importService == AccountService.APPLE_MUSIC
    val startUrl = if (apple) requireNotNull(AccountService.APPLE_MUSIC.loginUrl) else validated.startUrl
    val moduleIcon = viewModel.entries.value.firstOrNull { it.id == id }?.icon
    val consentOrigins = validated.origins.mapNotNull(::signInOriginKey).distinct()
    showBrowserSignInSheet(
        title = { stringResource(R.string.module_sign_in_to, module.info.name) },
        icon = {
            if (importService != null) ProviderSquircle(importService, size = 38.dp) else ModuleLogo(id, module.info.name, size = 38, art = moduleIcon)
        },
        startUrl = startUrl,
    ) { onUrlChange, close, modifier ->
        var consented by remember(id, consentOrigins) {
            mutableStateOf(trusted || viewModel.isSignInApproved(id, consentOrigins))
        }
        if (!trusted && !consented) {
            DefaultDialog(
                onDismiss = { close() },
                title = { Text(stringResource(R.string.module_sign_in_to, module.info.name)) },
                buttons = {
                    TextButton(onClick = { close() }) { Text(stringResource(R.string.modules_cancel)) }
                    TextButton(onClick = {
                        viewModel.approveSignIn(id, consentOrigins)
                        consented = true
                    }) { Text(stringResource(R.string.module_approve_host)) }
                },
            ) {
                Text(stringResource(R.string.module_requested_access))
                Spacer(Modifier.height(8.dp))
                consentOrigins.forEach { origin -> Text(origin) }
            }
        } else {
            val finish: (AccountState) -> Unit = { state ->
                close()
                onDone(state)
            }
            DisposableEffect(Unit) {
                viewModel.resetSignIn()
                onDispose { }
            }
            CaptureWebContent(
                startUrl = startUrl,
                playerOrigins = validated.sessionOrigins,
                apiHosts = importService?.apiHosts.orEmpty(),
                desktopSite = apple || spec.desktopSite,
                onHeader = { name, value, at -> viewModel.onSignInHeader(id, name, value, at, finish) },
                onTick = { view ->
                    importService?.onSignInTick(
                        view,
                        onHeader = { name, value, url -> viewModel.onSignInHeader(id, name, value, url, finish) },
                        onApplePageProbe = { viewModel.onApplePageProbe(id, it, finish) },
                        onCookies = { viewModel.onAppleCookies(id, it, finish) },
                    )
                    if (importService == AccountService.SPOTIFY) {
                        spotifySignedInCookie()?.let { spDc ->
                            viewModel.onSignInHeader(id, ServiceHeaders.SPOTIFY_COOKIE, spDc, "https://open.spotify.com/", finish)
                        }
                    }
                    if (validated.cookieOrigins.isNotEmpty()) {
                        passCookiesFor(
                            validated,
                            trusted,
                            viewModel.signInAllowedDomains(id),
                            viewModel.signInReservedHosts(id),
                            consented = true,
                        )?.let { cookies ->
                            viewModel.onSignInHeader(id, "cookie", cookies, validated.cookieOrigins.first(), finish)
                        }
                    }
                },
                onExit = close,
                onUrlChange = onUrlChange,
                modifier = modifier,
            )
        }
    }
}
