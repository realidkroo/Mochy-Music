// LyricsHelper.kt

package com.mochyy.mochymusic.lyrics

import android.content.Context
import android.util.LruCache
import com.mochyy.mochymusic.constants.LyricsOrderOverrideKey
import com.mochyy.mochymusic.constants.LyricsProviderOrderKey
import com.mochyy.mochymusic.constants.PreferredLyricsProvider
import com.mochyy.mochymusic.constants.PreferredLyricsProviderKey
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.utils.NetworkConnectivityObserver
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.reportException
import com.mochyy.mochymusic.viewmodels.LyricsMenuViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

// one for the whole app, so the player, the lyrics page, the car and downloads share one lookup and one cache per song
@Singleton
class LyricsHelper
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val networkConnectivity: NetworkConnectivityObserver,
    private val moduleRegistry: dagger.Lazy<com.mochyy.mochymusic.modules.ModuleRegistry>,
) {

    private suspend fun resolveLyricsProviders(): List<LyricsProvider> {
        // lyrics unplugged in app manager: nothing is asked, the built-in sources included, and only saved lyrics show
        if (!com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Lyrics)) return emptyList()
        val preferences = context.dataStore.data.first()
        val preferred = preferences[PreferredLyricsProviderKey].toEnum(PreferredLyricsProvider.YOULYPLUS)
        return LyricsProviderRegistry.effectiveProviderOrder(preferences[LyricsProviderOrderKey].orEmpty(), preferred)
            // a source paused in the app graph keeps its place in the order but isn't asked
            .filterNot { com.mochyy.mochymusic.modules.graph.AppRoutes.isPaused(com.mochyy.mochymusic.modules.graph.Slot.Lyrics, it) }
            .mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
    }

    // the app behaviour switch that lets the saved provider order beat the feature count
    private suspend fun isOrderOverridden(): Boolean =
        context.dataStore.data.first()[LyricsOrderOverrideKey] ?: false

    private val cache = LruCache<String, List<LyricsResult>>(MAX_CACHE_SIZE)
    private val bestCache = LruCache<String, LyricsWithProvider>(BEST_CACHE_SIZE)
    private val replacementMisses = LruCache<String, Int>(REPLACEMENT_MISS_CACHE_SIZE)
    private var currentLyricsJob: Job? = null

    private val _configVersion = MutableStateFlow(0)
    val configVersion: StateFlow<Int> = _configVersion.asStateFlow()

    private class InFlightEntry(
        val job: Deferred<LyricsWithProvider>,
        val forced: Boolean,
        val waiters: AtomicInteger = AtomicInteger(0),
    )

    // the lookup running for each song, shared across concurrent callers and cancelled automatically once all callers drop out (e.g. rapid skips)
    private val inFlight = ConcurrentHashMap<String, InFlightEntry>()

    // caps concurrent online lyrics waterfalls app-wide so burst callers cannot hammer volunteer servers
    private val lookupGate = Semaphore(permits = MAX_CONCURRENT_LOOKUPS)

    private val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        lookupScope.launch {
            combine(
                LyricsProviderRegistry.version
                    .map { LyricsProviderRegistry.providerNames }
                    .distinctUntilChanged(),
                AppRoutes.plan
                    .map { it.isLive(Slot.Lyrics) to it.paused[Slot.Lyrics].orEmpty() }
                    .distinctUntilChanged(),
                context.dataStore.data
                    .map { prefs ->
                        Triple(
                            prefs[LyricsProviderOrderKey].orEmpty(),
                            prefs[LyricsOrderOverrideKey] ?: false,
                            prefs[PreferredLyricsProviderKey].orEmpty(),
                        )
                    }
                    .distinctUntilChanged(),
            ) { _, _, _ -> Unit }
                .drop(1)
                .collect { invalidateCaches() }
        }
    }

    private fun invalidateCaches() {
        bestCache.evictAll()
        cache.evictAll()
        replacementMisses.evictAll()
        for ((id, entry) in inFlight.entries.toList()) {
            if (inFlight.remove(id, entry)) {
                entry.job.cancel()
            }
        }
        _configVersion.update { it + 1 }
    }

    private fun isNetworkAvailable(): Boolean = !OfflineMode.isOn && try {
        networkConnectivity.isCurrentlyConnected()
    } catch (e: Exception) {
        true
    }

    private suspend fun awaitProvidersReady() {
        if (!LyricsProviderRegistry.hasOnlineProviders || !AppRoutes.plan.value.compiled) {
            withTimeoutOrNull(StartupWaitMs) {
                runCatching { moduleRegistry.get().awaitStartup() }
            }
        }
    }

    fun isProviderActive(providerName: String): Boolean =
        AppRoutes.isLive(Slot.Lyrics) &&
            !AppRoutes.isPaused(Slot.Lyrics, providerName) &&
            LyricsProviderRegistry.getProviderByName(providerName)?.isEnabled(context) == true

    private fun isAllowedCachedProvider(providerName: String): Boolean =
        providerName == EmbeddedLyrics.Provider ||
            providerName == LyricsMenuViewModel.USER_EDITED ||
            isProviderActive(providerName)

    // returns true only when stored lyrics come from a provider that is now disabled or paused and can be replaced online
    suspend fun shouldRefreshStored(stored: LyricsEntity): Boolean {
        if (stored.lyrics == LYRICS_NOT_FOUND) return false
        if (stored.provider == EmbeddedLyrics.Provider || stored.provider == LyricsMenuViewModel.USER_EDITED) return false
        if (!isNetworkAvailable()) return false
        awaitProvidersReady()
        if (!AppRoutes.isLive(Slot.Lyrics)) return false
        val activeProviders = resolveLyricsProviders()
        if (activeProviders.isEmpty()) return false
        if (activeProviders.any { it.name == stored.provider }) return false
        return replacementMisses.get(stored.id) != _configVersion.value
    }

    // guards Room persistence so transient failures or misses never wipe valid stored lyrics
    fun shouldPersistResult(songId: String, existing: LyricsEntity?, fresh: LyricsWithProvider): Boolean {
        if (!shouldCache(fresh)) return false
        if (existing != null && existing.lyrics != LYRICS_NOT_FOUND && fresh.lyrics == LYRICS_NOT_FOUND) {
            replacementMisses.put(songId, _configVersion.value)
            return false
        }
        replacementMisses.remove(songId)
        return true
    }

    // picks the best lyrics from the enabled providers by script, timing, features and provider order, forcerefresh skips the cache so a refetch can't get back the result it threw away
    suspend fun getLyrics(
        mediaMetadata: MediaMetadata,
        forceRefresh: Boolean = false,
    ): LyricsWithProvider {
        val id = mediaMetadata.id
        if (forceRefresh) {
            bestCache.remove(id)
        } else {
            bestCache.get(id)?.let { cached ->
                if (isAllowedCachedProvider(cached.provider)) return cached
                bestCache.remove(id)
            }
        }
        val entry = acquireEntry(id, mediaMetadata, forceRefresh)
        entry.job.start()
        return try {
            entry.job.await()
        } finally {
            if (entry.waiters.decrementAndGet() <= 0 && entry.job.isActive) {
                if (inFlight.remove(id, entry)) {
                    entry.job.cancel()
                }
            }
        }
    }

    private fun acquireEntry(id: String, mediaMetadata: MediaMetadata, forceRefresh: Boolean): InFlightEntry {
        while (true) {
            val existing = inFlight[id]
            if (existing != null && existing.job.isActive && (!forceRefresh || existing.forced)) {
                existing.waiters.incrementAndGet()
                if (inFlight[id] === existing && existing.job.isActive) return existing
                existing.waiters.decrementAndGet()
                continue
            }
            lateinit var created: InFlightEntry
            val job = lookupScope.async(start = CoroutineStart.LAZY) {
                try {
                    lookup(mediaMetadata)
                } finally {
                    inFlight.remove(id, created)
                }
            }
            created = InFlightEntry(job = job, forced = forceRefresh, waiters = AtomicInteger(1))
            val placed = if (existing == null) {
                inFlight.putIfAbsent(id, created) == null
            } else {
                inFlight.replace(id, existing, created)
            }
            if (placed) {
                if (existing != null && existing.job.isActive) existing.job.cancel()
                return created
            }
            job.cancel()
        }
    }

    private suspend fun lookup(mediaMetadata: MediaMetadata): LyricsWithProvider {
        // an imported file's own lyrics come from its tags and work offline, so they're read first and off the caller's thread since the player asks from the main one
        mediaMetadata.localUri?.let { uri ->
            withContext(Dispatchers.IO) { readEmbeddedLyrics(context, android.net.Uri.parse(uri)) }?.let { lyrics ->
                return LyricsWithProvider(lyrics, EmbeddedLyrics.Provider).also { bestCache.put(mediaMetadata.id, it) }
            }
        }

        // offline mode counts as no network: lyrics already saved for the song still show
        if (!isNetworkAvailable()) {
            // not "not found": nothing was asked, and saying so would be saved as the answer
            return LyricsWithProvider(LYRICS_NOT_FOUND, NoConnectionProvider)
        }

        // wait for preinstalled packs (mochy-essentials) and initial route plan before reading providers
        awaitProvidersReady()

        val providers = resolveLyricsProviders()
        // never return a cacheable "Unknown" when no providers are loaded or enabled, or cold-start races poison the 7-day miss cache
        if (providers.isEmpty()) return LyricsWithProvider(LYRICS_NOT_FOUND, NotReadyProvider)
        return lookupGate.withPermit {
            val orderFirst = isOrderOverridden()
            // last-resort sources (such as auto-captions from a pack) only run when nothing else answered
            val (lastResort, regular) = providers.withIndex()
                .partition { LyricsProviderRegistry.isLastResort(it.value.name) }
            // ask the top provider first and stop as soon as a synced match lands, so fast hits never hit additional volunteer servers
            var candidates = fetchIndexed(mediaMetadata, regular.take(FIRST_WAVE))
            // picking parses every candidate's lyrics, so it runs off the main thread the player calls from
            var best = withContext(Dispatchers.Default) { pickBest(mediaMetadata, candidates, providers.size, orderFirst) }
            for ((order, provider) in regular.drop(FIRST_WAVE)) {
                if (isSettled(mediaMetadata, best)) break
                val found = fetchCandidate(mediaMetadata, provider, order) ?: continue
                candidates = candidates + found
                best = withContext(Dispatchers.Default) { pickBest(mediaMetadata, candidates, providers.size, orderFirst) }
            }
            if (best == null && lastResort.isNotEmpty()) {
                candidates = candidates + fetchIndexed(mediaMetadata, lastResort)
                best = withContext(Dispatchers.Default) { pickBest(mediaMetadata, candidates, providers.size, orderFirst) }
            }
            if (best == null) return@withPermit LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
            // discard results from providers that were disabled or paused while the lookup was running
            if (!isProviderActive(best.providerName)) {
                return@withPermit LyricsWithProvider(LYRICS_NOT_FOUND, NotReadyProvider)
            }
            val result = LyricsWithProvider(best.lyrics, best.providerName)
            bestCache.put(mediaMetadata.id, result)
            result
        }
    }

    // one provider's answer graded, used by the source picker to show which providers have lyrics for this song before the user picks
    data class ProviderCandidate(
        val providerName: String,
        val lyrics: String,
        val order: Int,
        val sync: LyricsUtils.SyncKind,
        val script: LyricsUtils.Script,
        /** For Latin-script lyrics, the language when it can be told; see [LyricsUtils.latinLanguage]. */
        val language: String? = null,
        // real left/right voices, worked out once off the main thread since the source picker reads it while composing
        val hasDuet: Boolean = false,
        // backing vocals the lyrics page draws under the lead line
        val hasBackground: Boolean = false,
    )

    // asks every enabled provider at once for the source picker, which the user opens by hand to compare them all
    suspend fun fetchCandidates(
        mediaMetadata: MediaMetadata,
        providers: List<LyricsProvider>? = null,
    ): List<ProviderCandidate> =
        fetchIndexed(mediaMetadata, (providers ?: resolveLyricsProviders()).withIndex().toList())

    // providers asked at once each keeping its place in the full order, graded on a background thread since grading parses every answer and the player asks from main
    private suspend fun fetchIndexed(
        mediaMetadata: MediaMetadata,
        providers: List<IndexedValue<LyricsProvider>>,
    ): List<ProviderCandidate> = coroutineScope {
        providers.map { (order, provider) ->
            async(Dispatchers.Default) { fetchCandidate(mediaMetadata, provider, order) }
        }.awaitAll().filterNotNull()
    }

    /** The enabled providers, in the user's preferred order. */
    suspend fun orderedProviders(): List<LyricsProvider> = resolveLyricsProviders()

    fun isProviderEnabled(provider: LyricsProvider): Boolean = provider.isEnabled(context)

    /** Asks one provider. Null when it is switched off, has nothing, fails or times out. */
    suspend fun fetchCandidate(
        mediaMetadata: MediaMetadata,
        provider: LyricsProvider,
        order: Int,
    ): ProviderCandidate? {
        if (!provider.isEnabled(context) || com.mochyy.mochymusic.utils.OfflineMode.isOn) return null
        val lyrics = try {
            withTimeoutOrNull(ProviderTimeoutMs) {
                provider.getLyrics(
                    mediaMetadata.id,
                    mediaMetadata.title,
                    mediaMetadata.artists.joinToString { it.name },
                    mediaMetadata.duration,
                    mediaMetadata.album?.title,
                ).onFailure { reportException(it) }.getOrNull()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
            null
        }
        val found = !lyrics.isNullOrBlank() && lyrics != LYRICS_NOT_FOUND
        // what the lyrics slot's smart sort learns from
        com.mochyy.mochymusic.modules.graph.ProviderStats.record(com.mochyy.mochymusic.modules.graph.Slot.Lyrics, provider.name, found)
        if (lyrics.isNullOrBlank() || lyrics == LYRICS_NOT_FOUND) return null
        return ProviderCandidate(
            providerName = provider.name,
            lyrics = lyrics,
            order = order,
            sync = LyricsUtils.syncKind(lyrics),
            script = LyricsUtils.lyricsScript(lyrics),
            language = LyricsUtils.latinLanguage(lyrics),
            hasDuet = LyricsUtils.hasDistinctVoices(lyrics),
            hasBackground = LyricsUtils.hasBackgroundVocals(lyrics),
        ).takeIf { it.sync != LyricsUtils.SyncKind.NONE }
    }

    /** Remembers a source the user picked by hand, so the next lookup returns it. */
    fun rememberChoice(mediaId: String, choice: LyricsWithProvider) {
        bestCache.put(mediaId, choice)
    }

    // good enough to stop asking: timed, and in the script the song's own title is written in when that isn't latin (romanised hindi counts for a hindi song)
    private fun isSettled(mediaMetadata: MediaMetadata, best: ProviderCandidate?): Boolean {
        if (best == null || best.sync < LyricsUtils.SyncKind.LINE) return false
        val songScript = metadataScript(mediaMetadata)
        return !isNative(songScript) ||
            best.script == songScript ||
            sameLanguageFamily(best.script, songScript) ||
            (songScript == LyricsUtils.Script.DEVANAGARI && best.language == "hi-Latn")
    }

    private fun metadataScript(mediaMetadata: MediaMetadata): LyricsUtils.Script = LyricsUtils.dominantScript(
        listOfNotNull(
            mediaMetadata.title,
            mediaMetadata.artists.joinToString(" ") { it.name },
            mediaMetadata.album?.title,
        ).joinToString(" ")
    )

    // picks the lyrics most likely to be the song as sung, language first from evidence about the song, then timed over plain, then features, then provider order, and the chinese services and auto captions only get a say when better sources have nothing
    private fun pickBest(
        mediaMetadata: MediaMetadata,
        candidates: List<ProviderCandidate>,
        providerCount: Int,
        orderFirst: Boolean,
    ): ProviderCandidate? {
        val metadataScript = metadataScript(mediaMetadata)
        val referenceScript = (
            metadataScript.takeIf(::isNative)
                ?: candidates
                    .filter { it.providerName in LanguageReferenceProviders }
                    .map { it.script }
                    .firstOrNull(::isNative)
            )?.let { script ->
            // all kanji names read as han but so does a japanese credit line, and chinese sources don't put kana in chinese songs so any kana means japanese, or a chinese translation beat the japanese original
            if (script == LyricsUtils.Script.HAN && candidates.any { it.script == LyricsUtils.Script.KANA }) {
                LyricsUtils.Script.KANA
            } else {
                script
            }
        }

        val chineseSong = isChineseSong(referenceScript, candidates)
        val hindiSong = referenceScript == LyricsUtils.Script.DEVANAGARI ||
            candidates.any { it.script == LyricsUtils.Script.DEVANAGARI || it.language == "hi-Latn" }
        val songLanguage = songLanguage(referenceScript, candidates)
        val pool = eligible(candidates, chineseSong, songLanguage)
        if (pool.isEmpty()) return null

        // what most of the sources say the song is in, asked only when the song itself doesn't say
        val languages = languageKeys(pool)
        val majority = if (referenceScript == null) majorityLanguage(languages, minVotes = 2) else null

        val trustedNative: Set<LyricsUtils.Script> = if (referenceScript != null || majority != null) {
            emptySet()
        } else {
            pool.map { it.script }
                .filter(::isNative)
                .groupingBy { it }
                .eachCount()
                .filter { (script, count) ->
                    count >= 2 || script == LyricsUtils.Script.KANA || script == LyricsUtils.Script.HANGUL
                }
                .keys
        }

        return pool.withIndex().maxByOrNull { (index, c) ->
            // hindi songs come back in devanagari from youtube and in romanised hindi from apple and musixmatch; both are the real song
            val hindiMatch = hindiSong && (
                c.script == LyricsUtils.Script.DEVANAGARI ||
                    c.language == "hi-Latn" ||
                    (c.script == LyricsUtils.Script.LATIN && c.language == null)
                )
            val scriptScore = when {
                hindiMatch -> 3
                referenceScript != null -> when {
                    c.script == referenceScript -> 3
                    sameLanguageFamily(c.script, referenceScript) -> 2
                    c.script == LyricsUtils.Script.UNKNOWN -> 1
                    else -> 0
                }
                majority != null -> when {
                    languages[index] == majority -> 3
                    c.script == LyricsUtils.Script.UNKNOWN -> 1
                    else -> 0
                }
                trustedNative.isNotEmpty() -> when {
                    c.script in trustedNative -> 2
                    c.script == LyricsUtils.Script.UNKNOWN -> 1
                    else -> 0
                }
                // nothign points at a non latin original, so an untrusted non latin result is the odd one out and not the preferred one
                isNative(c.script) -> 0
                else -> 1
            }
            val timedScore = if (c.sync >= LyricsUtils.SyncKind.LINE) 1 else 0
            val base = scriptScore * ScriptWeight + timedScore * TimedWeight

            // with the override on, the user's sort comes straight after the language and the timing
            if (orderFirst) return@maxByOrNull base + providerCount - c.order

            // for hindi songs betterlyrics and lyricsplus beat youtube music whenever they have the song
            val preferredBonus = if (hindiMatch && c.providerName in PreferredHindiProviders) HindiBonus else 0

            // the chinese services are the strongest sources for chinese songs so they win a tie there and the user's order decides among them
            val orderScore = if (chineseSong && c.providerName in ChineseSources) {
                providerCount * 2 - c.order
            } else {
                providerCount - c.order
            }

            base + preferredBonus + featureScore(c) * FeatureWeight + orderScore
        }?.value
    }

    // duet 4, word timing 3, backing vocals 2: two features always beat one, and among equals the duet wins
    private fun featureScore(c: ProviderCandidate): Int {
        // syllable-split word timings show as gibberish word by word, so they don't count as word timing
        val wordTimed = c.sync == LyricsUtils.SyncKind.WORD && !LyricsUtils.isSyllableSplit(c.lyrics)
        return (if (c.hasDuet) DuetPoints else 0) +
            (if (wordTimed) WordPoints else 0) +
            (if (c.hasBackground) BackgroundPoints else 0)
    }

    // what each candidate's lyrics are compared by, the language for latin lyrics whose language could be told and the script for everything else, undetected latin lyrics take the language most others are in
    private fun languageKeys(candidates: List<ProviderCandidate>): List<String> {
        val keys = candidates.map { c ->
            if (c.script == LyricsUtils.Script.LATIN) {
                c.language?.let { LatinPrefix + it } ?: LyricsUtils.Script.LATIN.name
            } else {
                c.script.name
            }
        }
        val commonLatin = keys.filter { it.startsWith(LatinPrefix) }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        return keys.map { if (it == LyricsUtils.Script.LATIN.name && commonLatin != null) commonLatin else it }
    }

    // the language there are clearly the most of, at least the minimum votes and more than any other, null on a tie and lyrics with no letters don't vote
    private fun majorityLanguage(keys: List<String>, minVotes: Int): String? {
        val ranked = keys.filter { it != LyricsUtils.Script.UNKNOWN.name }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
        val top = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.value ?: 0
        return top.key.takeIf { top.value >= minVotes && top.value > runnerUp }
    }

    // wether the song is chinese, which decides how far the chinese services are believed, from the song's own evidence or else from what most other sources came back in with no kana, and the chinese services don't vote themselves
    private fun isChineseSong(
        referenceScript: LyricsUtils.Script?,
        candidates: List<ProviderCandidate>,
    ): Boolean =
        if (referenceScript != null) {
            referenceScript == LyricsUtils.Script.HAN
        } else {
            val others = candidates.filter { it.providerName !in ChineseSources }
            candidates.none { it.script == LyricsUtils.Script.KANA } &&
                majorityLanguage(languageKeys(others), minVotes = 1) == LyricsUtils.Script.HAN.name
        }

    // which candidates are picked from in tiers, a tier is only heard when every tier above came back empty, first the normal sources and chinese services for a chinese song, then the chinese services for other songs, then youtube's auto captions
    private fun eligible(
        candidates: List<ProviderCandidate>,
        chineseSong: Boolean,
        songLanguage: String?,
    ): List<ProviderCandidate> {
        val (chinese, rest) = candidates.partition { it.providerName in ChineseSources }
        val (captions, main) = rest.partition { LyricsProviderRegistry.isLastResort(it.providerName) }
        val mainHasTimed = main.any { it.sync >= LyricsUtils.SyncKind.LINE }
        val timedOriginals = chinese.filter { c ->
            val goodSync = c.sync == LyricsUtils.SyncKind.WORD || (!mainHasTimed && c.sync >= LyricsUtils.SyncKind.LINE)
            goodSync && c.script != LyricsUtils.Script.HAN &&
                (songLanguage == null || languageKey(c, songLanguage) == songLanguage)
        }
        return (if (chineseSong) main + chinese else main + timedOriginals)
            .ifEmpty { chinese.filter { it.script != LyricsUtils.Script.HAN } }
            .ifEmpty { captions }
    }

    // what language the song is sung in from evidence that isn't the chinese services', the title, artist or album script or youtube's lyrics, or else what most other sources came back in, null when nothing says
    private fun songLanguage(referenceScript: LyricsUtils.Script?, candidates: List<ProviderCandidate>): String? {
        if (referenceScript != null) return referenceScript.name
        val others = candidates.filter { it.providerName !in ChineseSources && !LyricsProviderRegistry.isLastResort(it.providerName) }
        return majorityLanguage(languageKeys(others), minVotes = 1)
    }

    // a candidate's language key read the way the song language is, kanji and kana count as one family and undetected latin lyrics take the song's language
    private fun languageKey(candidate: ProviderCandidate, songLanguage: String): String = when {
        candidate.script == LyricsUtils.Script.LATIN ->
            candidate.language?.let { LatinPrefix + it }
                ?: songLanguage.takeIf { it.startsWith(LatinPrefix) || it == LyricsUtils.Script.LATIN.name }
                ?: LyricsUtils.Script.LATIN.name
        candidate.script == LyricsUtils.Script.KANA && songLanguage == LyricsUtils.Script.HAN.name -> songLanguage
        else -> candidate.script.name
    }

    private fun isNative(script: LyricsUtils.Script) =
        script != LyricsUtils.Script.LATIN && script != LyricsUtils.Script.UNKNOWN

    /** Kanji-only Japanese titles read as Han; Japanese lyrics read as kana. Same song either way. */
    private fun sameLanguageFamily(a: LyricsUtils.Script, b: LyricsUtils.Script): Boolean {
        val cjk = setOf(LyricsUtils.Script.HAN, LyricsUtils.Script.KANA)
        return a in cjk && b in cjk
    }

    suspend fun getAllLyrics(
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String? = null,
        callback: (LyricsResult) -> Unit,
    ) {
        currentLyricsJob?.cancel()

        val cacheKey = "$songArtists-$songTitle".replace(" ", "")
        cache.get(cacheKey)?.let { results ->
            if (results.all { isProviderActive(it.providerName) }) {
                results.forEach {
                    callback(it)
                }
                return
            }
            cache.remove(cacheKey)
        }

        // offline mode counts as no network: lyrics already saved for the song still show
        if (!isNetworkAvailable()) {
            return
        }

        val allResult = mutableListOf<LyricsResult>()
        val providers = resolveLyricsProviders()
        val startVersion = _configVersion.value
        currentLyricsJob = CoroutineScope(SupervisorJob()).launch {
            providers.forEach { provider ->
                if (provider.isEnabled(context)) {
                    try {
                        provider.getAllLyrics(mediaId, songTitle, songArtists, duration, album) { lyrics ->
                            val result = LyricsResult(provider.name, lyrics)
                            allResult += result
                            callback(result)
                        }
                    } catch (e: Exception) {

                        reportException(e)
                    }
                }
            }
            if (_configVersion.value == startVersion) {
                cache.put(cacheKey, allResult)
            }
        }

        currentLyricsJob?.join()
    }

    fun cancelCurrentLyricsJob() {
        currentLyricsJob?.cancel()
        currentLyricsJob = null
    }

    companion object {
        private const val MAX_CACHE_SIZE = 3

        // the picked lyrics of the last songs, so going back to one doesn't ask anyone
        private const val BEST_CACHE_SIZE = 50

        // songs where active providers failed to replace lyrics from a disabled provider under the current config
        private const val REPLACEMENT_MISS_CACHE_SIZE = 100

        // ask the top provider first before touching secondary volunteer servers
        private const val FIRST_WAVE = 1

        // caps simultaneous online lyrics waterfalls across background & foreground callers
        private const val MAX_CONCURRENT_LOOKUPS = 2

        // maximum wait for ModuleRegistry startup when cold-starting playback before packs finish loading
        private const val StartupWaitMs = 8_000L

        // the provider of a lookup that couldn't go online, its not found isn't an answer and saved it would stay the song's lyrics after the network came back, so callers don't save it
        const val NoConnectionProvider = "NoConnection"

        // returned when no lyrics providers are registered/live yet so cold-start races never poison the 7-day miss cache
        const val NotReadyProvider = "NotReady"

        /** False for transient non-answers (offline or providers not loaded yet) that must never be persisted to Room. */
        fun shouldCache(result: LyricsWithProvider): Boolean =
            result.provider != NoConnectionProvider && result.provider != NotReadyProvider

        // one hung provider must not hold the whole lookup hostage, kept above the providers' own http timeouts since apple music alone allows 25s and it's the main source of duet tags
        private const val ProviderTimeoutMs = 35_000L

        // providers whose answer comes from this exact video and not a title search, so their language is the song's language
        private val LanguageReferenceProviders = setOf("YouTubeMusic", "YouTubeSubtitle")
        private val PreferredHindiProviders = setOf("BetterLyrics", "YouLyPlus")

        /** chinese lyrics providers supplied by packs: trusted first-hand only for chinese songs */
        private val ChineseSources = setOf("Kugou", "NetEase", "QQMusic")

        /** Marks a language key as a Latin-script language: "latin:en", "latin:id". */
        private const val LatinPrefix = "latin:"

        private const val DuetPoints = 4
        private const val WordPoints = 3
        private const val BackgroundPoints = 2

        // spread so language beats timing, timing beats features, and features beat provider order
        private const val FeatureWeight = 1_000
        private const val HindiBonus = 10_000
        private const val TimedWeight = 100_000
        private const val ScriptWeight = 1_000_000
    }
}

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

data class LyricsWithProvider(
    val lyrics: String,
    val provider: String,
)
