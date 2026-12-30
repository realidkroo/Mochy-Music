package com.mochyy.mochymusic.viewmodels

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class NavidromePage<T>(
    val items: List<T> = emptyList(),
    val more: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

/** Keep the server offset separate from the visible count, since pages may overlap. */
internal class NavidromePages<T>(
    private val scope: CoroutineScope,
    private val size: Int,
    private val id: (T) -> String,
    private val fetch: suspend (Int, Int) -> List<T>?,
) {
    private var job: Job? = null
    private var offset = 0
    private val seen = HashSet<String>()
    private val page = MutableStateFlow(NavidromePage<T>())
    val state = page.asStateFlow()

    fun start() {
        if (offset == 0 && !page.value.failed) next()
    }

    fun reset() {
        job?.cancel()
        offset = 0
        seen.clear()
        page.value = NavidromePage()
    }

    fun replace(transform: (T) -> T) {
        page.value = page.value.copy(items = page.value.items.map(transform))
    }

    fun next() {
        val before = page.value
        if (before.loading || !before.more) return
        val start = offset
        page.value = before.copy(loading = true, failed = false)
        job = scope.launch {
            val batch = withContext(Dispatchers.IO) { runCatching { fetch(start, size) }.getOrNull() }
            val current = page.value.items
            if (batch == null) {
                page.value = NavidromePage(current, failed = true)
            } else {
                offset += batch.size
                val fresh = batch.filter { seen.add(id(it)) }
                page.value = NavidromePage(current + fresh, more = batch.size >= size && fresh.isNotEmpty())
            }
        }
    }
}
