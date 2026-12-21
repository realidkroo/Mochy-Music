// a module's sign-in in a sheet over its page: the library import's own browser bar, web view and apple scripts

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.account.AccountService
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.modules.security.SignInAuthority
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.screens.settings.importsync.CaptureWebContent
import com.mochyy.mochymusic.ui.screens.settings.importsync.onSignInTick
import com.mochyy.mochymusic.ui.screens.settings.importsync.passCookiesByOrigin
import com.mochyy.mochymusic.ui.screens.settings.importsync.showBrowserSignInSheet
import com.mochyy.mochymusic.ui.screens.settings.importsync.spotifySignedInCookie
import com.mochyy.mochymusic.ui.screens.setup.onboarding.ProviderSquircle
import com.mochyy.mochymusic.viewmodels.ModulesViewModel

/** opens the module's sign-in; [onDone] hears how it went once the account is in, the sheet closes itself */
fun PopupSheetState.showModuleSignInSheet(module: MochyModule, viewModel: ModulesViewModel, onDone: (AccountState) -> Unit) {
    val id = module.info.id
    val trusted = (id == ServiceIds.APPLE_MUSIC || id == ServiceIds.SPOTIFY) && viewModel.isOfficialOrBuiltIn(id)
    val initial = viewModel.authorizeLiveSignIn(module, trusted)
    if (initial == null) {
        onDone(AccountState.Expired(com.mochyy.mochymusic.App.string(R.string.s3_sign_in_blocked)))
        return
    }
    val validated = initial.authorization.spec
    val importService = if (trusted) when (id) {
        ServiceIds.APPLE_MUSIC -> AccountService.APPLE_MUSIC
        ServiceIds.SPOTIFY -> AccountService.SPOTIFY
        else -> null
    } else null
    val apple = importService == AccountService.APPLE_MUSIC
    val startUrl = if (apple) requireNotNull(AccountService.APPLE_MUSIC.loginUrl) else validated.startUrl
    val moduleIcon = viewModel.entries.value.firstOrNull { it.id == id }?.icon
    showBrowserSignInSheet(
        title = { stringResource(R.string.module_sign_in_to, module.info.name) },
        icon = {
            if (importService != null) ProviderSquircle(importService, size = 38.dp) else ModuleLogo(id, module.info.name, size = 38, art = moduleIcon)
        },
        startUrl = startUrl,
    ) { onUrlChange, close, modifier ->
        val context = LocalContext.current
        val finish: (AccountState) -> Unit = { state ->
            close()
            onDone(state)
        }
        var denied = false
        fun deny() {
            if (denied) return
            denied = true
            finish(AccountState.Expired(com.mochyy.mochymusic.App.string(R.string.s3_sign_in_blocked)))
        }
        // every delivery rechecks the exact live module instance and current approval before touching its headers
        fun deliverHeader(name: String, value: String, url: String) {
            if (denied) return
            if (!viewModel.onSignInHeader(module, trusted, validated, name, value, url, finish)) deny()
        }
        fun deliverCookies() {
            if (denied) return
            val live = viewModel.authorizeLiveSignIn(module, trusted, validated)
            if (live == null) {
                deny()
                return
            }
            val authorization = live.authorization
            val authority = authorization.authority
            passCookiesByOrigin(
                authorization.spec,
                authorization.trusted,
                allowedDomains = (authority as? SignInAuthority.CommunityPack)?.hosts.orEmpty(),
                reservedHosts = viewModel.signInReservedHosts(id),
                consented = true,
                requireDeclaredHosts = authority is SignInAuthority.CommunityPack,
            ).forEach { handoff ->
                if (!denied) deliverHeader("cookie", handoff.cookies, handoff.origin)
            }
        }
        DisposableEffect(Unit) {
            viewModel.resetSignIn()
            onDispose { }
        }
        CaptureWebContent(
            startUrl = startUrl,
            playerOrigins = validated.sessionOrigins,
            apiHosts = importService?.apiHosts.orEmpty(),
            desktopSite = apple || validated.desktopSite,
            onHeader = { name, value, url -> deliverHeader(name, value, url) },
            onTick = { view ->
                importService?.onSignInTick(
                    context,
                    view,
                    onHeader = { name, value, url -> deliverHeader(name, value, url) },
                    onApplePageProbe = { raw ->
                        if (!viewModel.onApplePageProbe(module, trusted, validated, raw, finish)) deny()
                    },
                    onCookies = { cookies ->
                        if (!viewModel.onAppleCookies(module, trusted, validated, cookies, finish)) deny()
                    },
                )
                if (!denied && importService == AccountService.SPOTIFY) {
                    spotifySignedInCookie()?.let { spDc ->
                        deliverHeader(ServiceHeaders.SPOTIFY_COOKIE, spDc, "https://open.spotify.com/")
                    }
                }
                if (!denied && validated.cookieOrigins.isNotEmpty()) deliverCookies()
            },
            onExit = close,
            onUrlChange = onUrlChange,
            modifier = modifier,
        )
    }
}
