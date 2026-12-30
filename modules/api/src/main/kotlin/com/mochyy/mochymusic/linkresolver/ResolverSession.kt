// ResolverSession.kt

package com.mochyy.mochymusic.linkresolver

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** What one resolver did on one attempt, kept so a total failure can say why. */
data class ResolveAttempt(val resolver: String, val kind: ResolveException.Kind, val message: String)

class ResolveFailure(val attempts: List<ResolveAttempt>) : Exception(
    if (attempts.isEmpty()) "No link resolver is enabled"
    else attempts.joinToString("; ") { "${it.resolver}: ${it.message}" },
)

/**
 * Resolves one source track through the user's resolvers in order, and the first good answer wins.
 * It remembers what it learned per destination. A failed provider attempt is skipped for that
 * destination during this session, without disabling Native's other provider adapters.
 */
class ResolverSession(
    private val resolvers: List<LinkResolver>,
    private val sourceUrl: String,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val fallbackDelayMs: Long = DEFAULT_FALLBACK_DELAY_MS,
    private val allowApproximateResults: Boolean = false,
    private val hint: SourceHint? = null,
) {
    private val lock = Mutex()
    private val found = mutableMapOf<StreamingPlatform, ResolvedLink>()
    private val down = mutableSetOf<Pair<Int, StreamingPlatform>>()
    private val missing = mutableSetOf<Pair<Int, StreamingPlatform>>()

    /** Drops what was learned about [target], so "Try again" really tries again. */
    suspend fun forget(target: StreamingPlatform) = lock.withLock {
        found.remove(target)
        down.removeAll { it.second == target }
        missing.removeAll { it.second == target }
        Unit
    }

    suspend fun resolve(target: StreamingPlatform): ResolvedLink = lock.withLock {
        found[target]?.let { cached ->
            if (cached.exact || cached.reported || allowApproximateResults) return@withLock cached
        }
        val failures = mutableListOf<ResolveAttempt>()
        var approximate = found[target]
        var reported: ResolvedLink? = null
        if (resolvers.isEmpty()) throw ResolveFailure(failures)

        // Strictly sequential: Mochy Native owns the first attempt. A configured fallback timeout
        // bounds that attempt; No secondary resolver runs while Native is still running.
        for (index in resolvers.indices) {
            val attemptTimeout = if (index == 0 && fallbackDelayMs > 0L) {
                fallbackDelayMs
            } else {
                timeoutMs
            }
            val link = attempt(index, target, failures, attemptTimeout) ?: continue
            if (link.exact) {
                found[target] = link
                return@withLock link
            }
            // A direct link the resolver vouches for but Mochy couldn't verify beats any search page.
            if (link.reported) {
                reported = reported ?: link
                continue
            }
            // Keep a search URL only as the final last resort. It never blocks a later exact result.
            approximate = approximate ?: link
        }
        reported?.let {
            found[target] = it
            return@withLock it
        }
        if (allowApproximateResults && approximate != null) {
            approximate
        } else {
            val reported = if (approximate != null && !allowApproximateResults) {
                failures + ResolveAttempt("Matching", ResolveException.Kind.NOT_FOUND, "No verified direct match was found; approximate results are disabled")
            } else failures
            throw ResolveFailure(reported)
        }
    }

    // null means this resolver had nothing for the target, and the reason is added to failures
    private suspend fun attempt(index: Int, target: StreamingPlatform, failures: MutableList<ResolveAttempt>, attemptTimeoutMs: Long): ResolvedLink? {
        val resolver = resolvers[index]
        if ((index to target) in down || (index to target) in missing) return null
        try {
            return withTimeout(attemptTimeoutMs.coerceAtLeast(1L)) { resolver.resolve(sourceUrl, target, hint) }
        } catch (e: TimeoutCancellationException) {
            down += index to target
            failures += ResolveAttempt(resolver.name, ResolveException.Kind.TIMEOUT, "timed out")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResolveException) {
            if (e.kind == ResolveException.Kind.NOT_FOUND) missing += index to target else down += index to target
            failures += ResolveAttempt(resolver.name, e.kind, e.message ?: e.kind.name)
        } catch (e: Exception) {
            // an unexpected payload shape: record it and stop calling this resolver
            down += index to target
            failures += ResolveAttempt(resolver.name, ResolveException.Kind.INVALID_RESPONSE, e.message ?: e.javaClass.simpleName)
        }
        return null
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
        const val DEFAULT_FALLBACK_DELAY_MS = 0L
    }
}
