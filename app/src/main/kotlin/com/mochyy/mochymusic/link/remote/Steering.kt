// Steering.kt

package com.mochyy.mochymusic.link.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// which paired device this phone steers and what it plays, and which one steers it; depends on nothing, so asking never builds the phone link. only RemoteControl writes the first three, only PhoneLinkHost the last
object Steering {
    internal val targetState = MutableStateFlow<RemoteTarget?>(null)
    val target: StateFlow<RemoteTarget?> = targetState.asStateFlow()

    internal val nowState = MutableStateFlow<RemoteNow?>(null)
    val now: StateFlow<RemoteNow?> = nowState.asStateFlow()

    internal val reachableState = MutableStateFlow(true)
    val reachable: StateFlow<Boolean> = reachableState.asStateFlow()

    // the phone or tablet steering this one right now; it asks what plays here every second while its screen shows mochy
    internal val steeredByState = MutableStateFlow<RemoteTarget?>(null)
    val steeredBy: StateFlow<RemoteTarget?> = steeredByState.asStateFlow()
}
