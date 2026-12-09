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
 * It remembers what it learned, and a resolver that failed for a reason that isn't about one platform
 * (timeout, network, server error) is skipped for the rest of the session, so a dead server doesn't
 * make every later tap wait for it again.
 */
class ResolverSession(
    private val resolvers: List<LinkResolver>,
    private val sourceUrl: String,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    private val lock = Mutex()
    private val found = mutableMapOf<StreamingPlatform, ResolvedLink>()
    private val down = mutableSetOf<Int>()
    private val missing = mutableSetOf<Pair<Int, StreamingPlatform>>()

    suspend fun resolve(target: StreamingPlatform): ResolvedLink = lock.withLock {
        found[target]?.takeIf { it.exact }?.let { return@withLock it }
        val failures = mutableListOf<ResolveAttempt>()
        var approximate = found[target]
        for (index in resolvers.indices) {
            val link = attempt(index, target, failures) ?: continue
            if (link.exact) {
                found[target] = link
                return@withLock link
            }
            approximate = approximate ?: link
        }
        approximate?.also { found[target] = it } ?: throw ResolveFailure(failures)
    }

    // null means this resolver had nothing for the target, and the reason is added to failures
    private suspend fun attempt(index: Int, target: StreamingPlatform, failures: MutableList<ResolveAttempt>): ResolvedLink? {
        val resolver = resolvers[index]
        if (index in down || (index to target) in missing) return null
        try {
            return withTimeout(timeoutMs) { resolver.resolve(sourceUrl, target) }
        } catch (e: TimeoutCancellationException) {
            down += index
            failures += ResolveAttempt(resolver.name, ResolveException.Kind.TIMEOUT, "timed out")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResolveException) {
            if (e.kind == ResolveException.Kind.NOT_FOUND) missing += index to target else down += index
            failures += ResolveAttempt(resolver.name, e.kind, e.message ?: e.kind.name)
        } catch (e: Exception) {
            // an unexpected payload shape: record it and stop calling this resolver
            down += index
            failures += ResolveAttempt(resolver.name, ResolveException.Kind.INVALID_RESPONSE, e.message ?: e.javaClass.simpleName)
        }
        return null
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
    }
}
