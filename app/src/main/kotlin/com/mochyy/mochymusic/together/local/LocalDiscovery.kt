// finding a room on the same wi-fi by its code: the host phone announces it over nsd, a guest looks for that name

package com.mochyy.mochymusic.together.local

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class LocalDiscovery(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)

    /** Announces the room; call the returned function to stop. */
    fun advertise(code: String, port: Int): () -> Unit {
        val info = NsdServiceInfo().apply {
            serviceName = "$NamePrefix$code"
            serviceType = ServiceType
            setPort(port)
            setAttribute("code", code)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
        return { runCatching { nsd?.unregisterService(listener) } }
    }

    /** The host phone's address and port for [code], or null when no phone on this wi-fi has it within a few seconds. */
    @Suppress("DEPRECATION")
    suspend fun find(code: String, timeoutMs: Long = 6_000): Pair<String, Int>? {
        val manager = nsd ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                var resolving = false
                lateinit var discovery: NsdManager.DiscoveryListener
                discovery = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onServiceLost(info: NsdServiceInfo) = Unit
                    override fun onServiceFound(info: NsdServiceInfo) {
                        if (resolving || info.serviceName != "$NamePrefix$code") return
                        resolving = true
                        manager.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                resolving = false
                            }

                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val host = info.host?.hostAddress ?: return
                                runCatching { manager.stopServiceDiscovery(discovery) }
                                if (continuation.isActive) continuation.resume(host to info.port)
                            }
                        })
                    }
                }
                runCatching { manager.discoverServices(ServiceType, NsdManager.PROTOCOL_DNS_SD, discovery) }
                continuation.invokeOnCancellation { runCatching { manager.stopServiceDiscovery(discovery) } }
            }
        }
    }

    private companion object {
        const val ServiceType = "_mochyl2g._tcp"
        const val NamePrefix = "Mochy room "
    }
}
