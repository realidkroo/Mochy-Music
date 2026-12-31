package com.mochyy.mochymusic.modules.web

import com.mochyy.mochymusic.module.HttpResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.EmptyCoroutineContext

internal class ProviderRequests {
    private class Flight(val work: Deferred<HttpResponse>, var readers: Int = 0)
    private val active = mutableMapOf<String, Flight>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    suspend fun get(url: String, fetch: () -> HttpResponse): HttpResponse {
        currentCoroutineContext().ensureActive()
        val flight = synchronized(active) {
            active.getOrPut(url) {
                Flight(scope.async(start = CoroutineStart.LAZY) {
                    suspendCancellableCoroutine { result ->
                        val cancel = CancelToken()
                        result.invokeOnCancellation { cancel.stop() }
                        Dispatchers.IO.dispatch(EmptyCoroutineContext) {
                            if (!result.isActive) return@dispatch
                            token.set(cancel)
                            try {
                                result.resumeWith(runCatching(fetch))
                            } finally {
                                token.remove()
                            }
                        }
                    }
                })
            }.also { it.readers++ }
        }
        try {
            return flight.work.await()
        } finally {
            synchronized(active) {
                if (--flight.readers == 0) {
                    active.remove(url)
                    flight.work.cancel()
                }
            }
        }
    }

    private class CancelToken {
        private var stopped = false
        private var current: okhttp3.Call? = null
        @Synchronized fun watch(call: okhttp3.Call) {
            if (stopped) call.cancel() else current = call
        }
        @Synchronized fun stop() {
            stopped = true
            current?.cancel()
        }
    }

    companion object {
        private val token = ThreadLocal<CancelToken>()
        fun watch(call: okhttp3.Call) { token.get()?.watch(call) }
    }
}

internal fun <T> providerCache(limit: Int = 128): MutableMap<String, T> =
    java.util.Collections.synchronizedMap(object : LinkedHashMap<String, T>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>?) = size > limit
    })
