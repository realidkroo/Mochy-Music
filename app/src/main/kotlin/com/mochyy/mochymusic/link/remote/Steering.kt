// Steering.kt

package com.mochyy.mochymusic.link.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// which paired device this phone steers and what it plays; depends on nothing, so asking never builds the phone link. only RemoteControl writes the state
object Steering {
    internal val targetState = MutableStateFlow<RemoteTarget?>(null)
    val target: StateFlow<RemoteTarget?> = targetState.asStateFlow()

    internal val nowState = MutableStateFlow<RemoteNow?>(null)
    val now: StateFlow<RemoteNow?> = nowState.asStateFlow()

    internal val reachableState = MutableStateFlow(true)
    val reachable: StateFlow<Boolean> = reachableState.asStateFlow()
}
