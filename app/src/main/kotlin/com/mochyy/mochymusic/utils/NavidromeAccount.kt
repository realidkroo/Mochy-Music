// resolves the active account identity for UI headers, profile cards, and popups: Navidrome first when signed in, Guest / Offline when signed out

package com.mochyy.mochymusic.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeModule

data class ActiveAccountSummary(
    val signedInNavidrome: Boolean,
    val displayName: String,
    val subtitle: String,
    val serverHost: String? = null,
    val serverLabel: String? = null,
)

object NavidromeAccount {
    fun current(localUsername: String = "", guestLabel: String = "Guest"): ActiveAccountSummary {
        val nav = ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule
        if (nav?.accountState() is AccountState.SignedIn) {
            val profile = nav.profile()
            val name = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: localUsername.takeIf { it.isNotBlank() }
                ?: guestLabel
            val host = profile?.handle?.takeIf { it.isNotBlank() }
            val version = profile?.planLabel?.takeIf { it.isNotBlank() }
            return ActiveAccountSummary(
                signedInNavidrome = true,
                displayName = name,
                subtitle = listOfNotNull("Navidrome", host).joinToString(" • "),
                serverHost = host,
                serverLabel = version,
            )
        }
        val cleanLocal = localUsername.trim()
        val name = cleanLocal.ifBlank { guestLabel }
        val subtitle = if (cleanLocal.isNotBlank()) "Offline • Guest" else "Offline account"
        return ActiveAccountSummary(
            signedInNavidrome = false,
            displayName = name,
            subtitle = subtitle,
        )
    }

    @Composable
    fun rememberCurrent(localUsername: String = "", guestLabel: String = "Guest"): ActiveAccountSummary {
        val version by ServiceIntegrationBackend.stateVersion.collectAsState()
        return remember(version, localUsername, guestLabel) { current(localUsername, guestLabel) }
    }
}
