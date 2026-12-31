package com.mochyy.mochymusic.modules

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Keep the configured order, but only give slower, higher-ranked sources a head start
 * once a playable alternative exists. The caller owns and cancels the outstanding jobs. */
internal suspend fun <T, R : Any> firstPlayable(
    answers: Map<String, Deferred<T>>,
    deadlineMs: Long,
    graceMs: Long,
    validate: (String, T) -> R?,
): R? {
    val pending = answers.entries.toMutableList()
    var best: R? = null
    val started = System.nanoTime()
    fun elapsed() = (System.nanoTime() - started) / 1_000_000L
    var until = deadlineMs
    while (pending.isNotEmpty()) {
        val (index, result) = withTimeoutOrNull(until - elapsed()) {
            select<Pair<Int, T>> {
                pending.forEachIndexed { i, entry -> entry.value.onAwait { i to it } }
            }
        } ?: break
        val id = pending.removeAt(index).key
        val usable = validate(id, result) ?: continue
        best = usable
        until = minOf(until, elapsed() + graceMs)
        pending.subList(index, pending.size).clear()
    }
    return best
}
