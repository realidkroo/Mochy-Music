// ModulesViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.media.MediaDrm
import android.media.NotProvisionedException
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.ItemListModule
import com.mochyy.mochymusic.module.ItemProblem
import com.mochyy.mochymusic.module.ItemsAdded
import com.mochyy.mochymusic.module.LyricsModule
import com.mochyy.mochymusic.module.MetadataModule
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleItem
import com.mochyy.mochymusic.module.ModuleServer
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.module.ServerListModule
import com.mochyy.mochymusic.module.ServerProblem
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.StreamDrm
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.modules.CatalogModule
import com.mochyy.mochymusic.modules.ModuleCatalog
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.pack.PackModules
import com.mochyy.mochymusic.modules.pack.PreparedPack
import com.mochyy.mochymusic.modules.security.LiveSignInBinding
import com.mochyy.mochymusic.modules.security.SignInAuthority
import com.mochyy.mochymusic.modules.security.bindLiveSignIn
import com.mochyy.mochymusic.pack.PackModuleEntry
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SongItem
import org.json.JSONObject
import com.mochyy.mochymusic.playback.custom.WidevineDrm
import com.mochyy.mochymusic.ui.screens.settings.importsync.clearModuleWebSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** the modules settings: each module's account, switch, choices and settings, its test, ordering, and adding new ones */
@HiltViewModel
class ModulesViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val modules: SourceModules,
    private val registry: ModuleRegistry,
    private val moduleCatalog: ModuleCatalog,
    private val packModules: PackModules,
) : ViewModel() {

    val entries = modules.entries

    /** installed .mochypck binary packs */
    val installedPacks = registry.installedPacks

    /** the provider order: module ids and "youtube" */
    val order = modules.order

    /** reorders only the providers a page shows, the switched-off modules it hides keep their places */
    fun setVisibleOrder(ids: List<String>) = modules.setVisibleOrder(ids)

    /** the order downloads are looked for in, apart from the one songs play in */
    val downloadOrder = modules.downloadOrder

    fun setVisibleDownloadOrder(ids: List<String>) = modules.setVisibleDownloadOrder(ids)

    /** YouTube Music's switch; it's not a module, so it isn't in [entries] */
    val youTubeEnabled = modules.youTubeEnabled

    fun isUsable(id: String): Boolean = modules.isUsable(id)

    fun nameOf(id: String): String = modules.nameOf(id)

    private val _steps = MutableStateFlow<List<DiagnosticStep>>(emptyList())
    val steps: StateFlow<List<DiagnosticStep>> = _steps.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    // true while a check-server or check-account press is waiting on the service
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val _servers = MutableStateFlow<List<ModuleServer>>(emptyList())
    val servers: StateFlow<List<ModuleServer>> = _servers.asStateFlow()

    private val _items = MutableStateFlow<List<ModuleItem>>(emptyList())
    val items: StateFlow<List<ModuleItem>> = _items.asStateFlow()

    private var testJob: Job? = null
    private val signedIn = java.util.concurrent.atomic.AtomicBoolean(false)

    // the module being updated right now, for its button's spinner
    private val _updating = MutableStateFlow<String?>(null)
    val updating: StateFlow<String?> = _updating.asStateFlow()

    // the module whose source is being asked for a newer copy by hand
    private val _checkingUpdate = MutableStateFlow<String?>(null)
    val checkingUpdate: StateFlow<String?> = _checkingUpdate.asStateFlow()

    init {
        modules.refresh()
        // a quiet look for newer copies each time the modules open; each source is only really asked a few times a day
        viewModelScope.launch { runCatching { registry.checkUpdates(force = false) } }
    }

    /** asks one module's github project or link for a newer copy right now */
    fun checkUpdate(id: String) {
        if (_checkingUpdate.value != null) return
        _checkingUpdate.value = id
        viewModelScope.launch {
            runCatching { registry.checkUpdates(force = true, only = id) }
            modules.refresh()
            _checkingUpdate.value = null
        }
    }

    /** puts the newer copy in place; gives back what the check came to, so a problem can be said */
    suspend fun update(id: String): ModuleRegistry.LinkCheck {
        _updating.value = id
        val result = runCatching { registry.update(id) }.getOrDefault(ModuleRegistry.LinkCheck.Unreachable)
        modules.refresh()
        _updating.value = null
        return result
    }

    fun setEnabled(id: String, on: Boolean) = modules.setEnabled(id, on)

    fun hasLocalNetwork(id: String): Boolean = registry.hasLocalNetwork(id)

    fun isOfficialOrBuiltIn(id: String): Boolean = registry.isOfficialOrBuiltIn(id)

    internal fun authorizeLiveSignIn(
        module: MochyModule,
        trusted: Boolean,
        expectedSpec: SignInSpec? = module.signIn,
    ): LiveSignInBinding? = bindLiveSignIn(module, expectedSpec, registry.liveModule(module)) { live ->
        registry.authorizeSignIn(live, trusted)
    }

    fun signInReservedHosts(id: String): Set<String> = registry.signInReservedHosts(id)

    fun isOnThisPhone(id: String): Boolean = registry.isOnThisPhone(id)

    fun setLocalNetwork(id: String, on: Boolean) = registry.setLocalNetwork(id, on)

    /** a server link on the home network or tailscale, for a module that isn't allowed there yet */
    suspend fun needsLocalNetwork(id: String, link: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { registry.needsLocalNetwork(id, link) }.getOrDefault(false)
    }

    fun hasAcknowledgedScriptWarning(id: String): Boolean = registry.hasAcknowledgedScriptWarning(id)

    fun acknowledgeScriptWarning(id: String) = registry.acknowledgeScriptWarning(id)

    /** puts a look above the others that are on, so what it brings wins where they meet */
    fun raise(id: String) {
        registry.raise(id)
        modules.refresh()
    }

    fun setPick(id: String, choiceId: String, optionId: String) = modules.setPick(id, choiceId, optionId)

    /** one of the module's own settings; a look that's on changes with it */
    fun setField(id: String, fieldId: String, value: String) = registry.setField(id, fieldId, value)

    /** a section of the modules page dragged into a new order; songs then play from the modules in that order too */
    fun reorder(ids: List<String>, looks: Boolean) {
        val all = entries.value
        val others = all.filter { it.id !in ids }.map { it.id }
        registry.setOrder(if (looks) others + ids else ids + others)
        modules.setVisibleOrder(ids.filter { id -> all.firstOrNull { it.id == id }?.adds(ModuleFeature.AudioSource) == true })
    }

    // ---- the test's song search ----

    private val _found = MutableStateFlow<List<SongItem>>(emptyList())
    val found: StateFlow<List<SongItem>> = _found.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var searchJob: Job? = null

    /** looks songs up on youtube music to test the module with, the latest query wins */
    fun searchSongs(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _found.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _searching.value = true
            kotlinx.coroutines.delay(350)
            val items = withContext(Dispatchers.IO) {
                CatalogBackend.search(query, com.mochyy.mochymusic.module.catalog.SearchFilter.FILTER_SONG).getOrNull()?.items.orEmpty().filterIsInstance<SongItem>().take(8)
            }
            _found.value = items
            _searching.value = false
        }
    }

    fun signOut(id: String) {
        val module = registry.module(id)
        module?.signOut()
        val trusted = (id == ServiceIds.APPLE_MUSIC || id == ServiceIds.SPOTIFY) && registry.isOfficialOrBuiltIn(id)
        if (!trusted && module?.signIn != null && registry.signInAuthority(module) is SignInAuthority.CommunityPack) {
            registry.validateSignIn(module, trusted = false)?.let { clearModuleWebSession(it.origins) }
        }
        if ((module as? SourceModule)?.worksSignedOut == true) registry.refresh() else modules.setEnabled(id, false)
        com.mochyy.mochymusic.backend.ServiceIntegrationBackend.notifyAccountChanged()
        _steps.value = emptyList()
    }

    fun verify(id: String) {
        if (_checking.value) return
        _checking.value = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { registry.module(id)?.verifyAccount() } }
            modules.refresh()
            com.mochyy.mochymusic.backend.ServiceIntegrationBackend.notifyAccountChanged()
            _checking.value = false
        }
    }

    // ---- a module's servers ----

    fun loadServers(id: String) {
        _servers.value = (registry.module(id) as? ServerListModule)?.servers.orEmpty()
    }

    /** checks the link and adds the server it finds; null once it's in, otherwise why not */
    suspend fun addServer(id: String, link: String): ServerProblem? {
        val module = registry.module(id) as? ServerListModule ?: return ServerProblem.NotAServer
        val problem = withContext(Dispatchers.IO) { runCatching { module.addServer(link) }.getOrDefault(ServerProblem.Unreachable) }
        loadServers(id)
        modules.refresh()
        return problem
    }

    fun removeServer(id: String, url: String) {
        (registry.module(id) as? ServerListModule)?.removeServer(url)
        loadServers(id)
        modules.refresh()
    }

    // ---- what people added to a module ----

    sealed interface ItemsOutcome {
        data class Added(val names: List<String>) : ItemsOutcome
        data class AddedAsModule(val name: String) : ItemsOutcome
        data class Problem(val problem: ItemProblem) : ItemsOutcome
        data class Blocked(val name: String, val scan: com.mochyy.mochymusic.modules.security.ScriptScanResult) : ItemsOutcome
    }

    internal data class PreparedItemsZip(
        val fileName: String,
        val bytes: ByteArray,
        val uri: android.net.Uri,
        val scan: com.mochyy.mochymusic.modules.security.ScriptScanResult,
    )

    fun loadItems(id: String) {
        _items.value = (registry.module(id) as? ItemListModule)?.items.orEmpty()
    }

    internal suspend fun prepareItemsZip(uri: android.net.Uri): Result<PreparedItemsZip> = withContext(Dispatchers.IO) {
        val (name, bytes) = registry.readFile(uri, MaxItemsZipBytes)
            ?: return@withContext Result.failure(IllegalArgumentException(ItemProblem.NotAZip.name))
        if (bytes.size > MaxItemsZipBytes) {
            return@withContext Result.failure(IllegalArgumentException(ItemProblem.TooBig.name))
        }
        val scan = com.mochyy.mochymusic.modules.security.ScriptSecurityScanner.scanBytes(name, bytes)
        Result.success(PreparedItemsZip(name, bytes, uri, scan))
    }

    internal suspend fun commitItemsZip(id: String, prepared: PreparedItemsZip): ItemsOutcome {
        if (prepared.scan.verdict == com.mochyy.mochymusic.modules.security.ScriptVerdict.Blocked) {
            return ItemsOutcome.Blocked(prepared.fileName, prepared.scan)
        }
        val module = registry.module(id) as? ItemListModule ?: return ItemsOutcome.Problem(ItemProblem.NothingFound)
        val added = withContext(Dispatchers.IO) {
            runCatching { module.addZip(prepared.fileName, prepared.bytes) }.getOrDefault(ItemsAdded.Problem(ItemProblem.Broken))
        }
        return settleItems(id, added, fallBackOn = setOf(ItemProblem.NothingFound)) { registry.checkZip(prepared.uri) }
    }

    suspend fun addItemsZip(id: String, uri: android.net.Uri): ItemsOutcome {
        val prepared = prepareItemsZip(uri).getOrElse { e ->
            val p = runCatching { ItemProblem.valueOf(e.message.orEmpty()) }.getOrDefault(ItemProblem.NotAZip)
            return ItemsOutcome.Problem(p)
        }
        return commitItemsZip(id, prepared)
    }

    internal fun scanItemsLink(link: String): com.mochyy.mochymusic.modules.security.ScriptScanResult =
        com.mochyy.mochymusic.modules.security.ScriptSecurityScanner.scanLink(link)

    suspend fun addItemsLink(id: String, link: String): ItemsOutcome {
        val scan = scanItemsLink(link)
        if (scan.verdict == com.mochyy.mochymusic.modules.security.ScriptVerdict.Blocked) {
            return ItemsOutcome.Blocked(link.trim(), scan)
        }
        val module = registry.module(id) as? ItemListModule ?: return ItemsOutcome.Problem(ItemProblem.NothingFound)
        val added = withContext(Dispatchers.IO) { runCatching { module.addLink(link) }.getOrDefault(ItemsAdded.Problem(ItemProblem.Unreachable)) }
        return settleItems(id, added, fallBackOn = setOf(ItemProblem.NothingFound, ItemProblem.Unreachable)) { registry.check(link) }
    }

    fun removeItem(id: String, itemId: String) {
        (registry.module(id) as? ItemListModule)?.removeItem(itemId)
        loadItems(id)
        modules.refresh()
    }

    // something that plays over plain http is a web module, so when the module found nothing it could use it goes in that way, switched off like any new module
    private suspend fun settleItems(
        id: String,
        added: ItemsAdded,
        fallBackOn: Set<ItemProblem>,
        asWebModule: suspend () -> ModuleRegistry.LinkCheck,
    ): ItemsOutcome {
        loadItems(id)
        modules.refresh()
        if (added is ItemsAdded.Added) return ItemsOutcome.Added(added.names)
        val problem = (added as ItemsAdded.Problem).problem
        if (problem !in fallBackOn) return ItemsOutcome.Problem(problem)
        val check = runCatching { asWebModule() }.getOrNull()
        if (check !is ModuleRegistry.LinkCheck.Ready || check.base == null) return ItemsOutcome.Problem(problem)
        install(check) ?: return ItemsOutcome.Problem(problem)
        return ItemsOutcome.AddedAsModule(check.name)
    }

    /** delivers a header only to the exact live module instance after rechecking current approval; false fails closed */
    fun onSignInHeader(
        module: MochyModule,
        trusted: Boolean,
        expectedSpec: SignInSpec?,
        name: String,
        value: String,
        url: String,
        onDone: (AccountState) -> Unit,
    ): Boolean {
        val bound = bindLiveSignIn(module, expectedSpec, registry.liveModule(module)) { live ->
            registry.authorizeSignIn(live, trusted)
        } ?: return false
        val live = bound.module
        if (signedIn.get() || !live.onSignInHeader(name, value, url)) return true
        if (!signedIn.compareAndSet(false, true)) return true
        viewModelScope.launch {
            val state = withContext(Dispatchers.IO) { runCatching { live.verifyAccount() }.getOrNull() } ?: live.accountState()
            // signing in is asking for it: the module plays from now on
            if (state is AccountState.SignedIn) modules.setEnabled(live.info.id, true) else modules.refresh()
            com.mochyy.mochymusic.backend.ServiceIntegrationBackend.notifyAccountChanged()
            onDone(state)
        }
        return true
    }

    fun resetSignIn() {
        signedIn.set(false)
    }

    /** submits Navidrome / OpenSubsonic server credentials through the module bridge and verifies /rest/ping.view */
    suspend fun connectNavidrome(
        serverUrl: String,
        username: String,
        password: String,
        legacyAuth: Boolean,
    ): AccountState {
        val id = com.mochyy.mochymusic.module.ServiceIds.NAVIDROME
        val module = registry.module(id) ?: return AccountState.Expired(context.getString(R.string.s3_navidrome_pack_missing))
        val payload = JSONObject().apply {
            put("url", serverUrl.trim())
            put("username", username.trim())
            put("password", password)
            put("authMode", if (legacyAuth) "legacy" else "token")
        }.toString()
        val state = withContext(Dispatchers.IO) {
            runCatching {
                module.onSignInHeader(
                    com.mochyy.mochymusic.module.ServiceHeaders.NAVIDROME_CREDENTIALS,
                    payload,
                    serverUrl.trim(),
                )
                module.verifyAccount()
            }.getOrElse { e ->
                AccountState.Expired(e.message ?: context.getString(R.string.s3_navidrome_unreachable))
            }
        }
        if (state is AccountState.SignedIn) {
            modules.setEnabled(id, true)
        } else {
            modules.refresh()
        }
        com.mochyy.mochymusic.backend.ServiceIntegrationBackend.notifyAccountChanged()
        return state
    }

    /** what the import's musickit probe read off music.apple.com: the same two tokens the web player sends as headers */
    fun onApplePageProbe(
        module: MochyModule,
        trusted: Boolean,
        expectedSpec: SignInSpec?,
        raw: String?,
        onDone: (AccountState) -> Unit,
    ): Boolean {
        if (raw.isNullOrBlank() || raw == "null") return true
        val tokens = runCatching { JSONObject(raw) }.getOrNull() ?: return true
        var delivered = true
        tokens.optString("dev").takeIf { it.length > 20 && it != "null" }?.let {
            delivered = onSignInHeader(module, trusted, expectedSpec, "authorization", "Bearer $it", AppleApi, onDone) && delivered
        }
        tokens.optString("user").takeIf { it.length > 20 && it != "null" }?.let {
            delivered = onSignInHeader(module, trusted, expectedSpec, "media-user-token", it, AppleApi, onDone) && delivered
        }
        return delivered
    }

    /** apple also keeps the user token as a cookie on music.apple.com */
    fun onAppleCookies(
        module: MochyModule,
        trusted: Boolean,
        expectedSpec: SignInSpec?,
        cookies: String?,
        onDone: (AccountState) -> Unit,
    ): Boolean {
        var delivered = true
        cookies?.split(';')?.forEach { pair ->
            if (pair.substringBefore('=').trim().equals("media-user-token", ignoreCase = true)) {
                delivered = onSignInHeader(
                    module,
                    trusted,
                    expectedSpec,
                    "media-user-token",
                    pair.substringAfter('=').trim(),
                    "https://music.apple.com/",
                    onDone,
                ) && delivered
            }
        }
        return delivered
    }

    // ---- finding and adding modules ----

    suspend fun check(link: String): ModuleRegistry.LinkCheck = registry.check(link)

    suspend fun checkZip(uri: android.net.Uri): ModuleRegistry.LinkCheck = registry.checkZip(uri)

    /** adds a checked module, switched off so nothing changes until the user turns it on; gives back its id, null when a zip's code wouldn't start; [riskAccepted] is the typed yes unverified code needs */
    suspend fun install(ready: ModuleRegistry.LinkCheck.Ready, riskAccepted: Boolean = false, reviewed: Boolean = false): String? {
        // a zip's pictures and fonts are unpacked on the way in, and its code is copied and started
        val id = withContext(Dispatchers.IO) { registry.install(ready, riskAccepted = riskAccepted, reviewed = reviewed) }
        modules.refresh()
        return id
    }

    /** installs a verified and user-approved .mochypck pack, then the modules picked from the ones it brings; null when the pack itself failed */
    suspend fun installPack(prepared: PreparedPack, chosen: List<PackModuleEntry>, reviewed: Boolean = false): PackAdded? {
        val ids = withContext(Dispatchers.IO) { registry.installPack(prepared, reviewed) } ?: return null
        val skipped = packModules.add(prepared.index.packId, chosen)
        modules.refresh()
        return PackAdded(ids, skipped)
    }

    /** store modules a pack lists can only be fetched while signed in to the store */
    val storeReady: Boolean get() = packModules.storeReady

    /** a bundled module that would replace one someone added themselves, so the sheet won't offer it */
    fun isTaken(packId: String, moduleId: String?): Boolean = packModules.isTaken(packId, moduleId)

    /** how many modules a pack added that are still here */
    fun packModuleCount(packId: String): Int = packModules.addedBy(packId).size

    /** puts a preinstalled pack away or brings it back, every provider in it together */
    fun setPackEnabled(packId: String, on: Boolean) {
        registry.setPackEnabled(packId, on)
        modules.refresh()
    }

    /** removes an installed .mochypck pack and every provider bundled inside it, and the modules it added when asked */
    fun removePack(packId: String, withModules: Boolean = false) {
        if (withModules) packModules.removeAdded(packId) else packModules.forget(packId)
        registry.removePack(packId)
        modules.refresh()
    }

    /** a module's skin (its player, font and pages), when it brings one */
    fun skinOf(id: String): com.mochyy.mochymusic.modules.skin.ModuleSkin? =
        (registry.module(id) as? com.mochyy.mochymusic.modules.skin.SkinSource)?.skin

    fun remove(id: String) {
        registry.remove(id)
        modules.refresh()
    }

    suspend fun catalog(): Result<List<CatalogModule>> = moduleCatalog.load()

    /** everything the module adds, tried with [track]: its song (with the license and a real decode), its lyrics, its song info */
    fun runTest(id: String, track: TrackQuery) {
        val any = registry.module(id) ?: return
        testJob?.cancel()
        _steps.value = emptyList()
        _testing.value = true
        testJob = viewModelScope.launch {
            if (ModuleFeature.Lyrics in any.adds && any is LyricsModule) testLyrics(any, track)
            if (ModuleFeature.Metadata in any.adds && any is MetadataModule) testMetadata(any, track)
            val module = modules.module(id)
            if (module == null) {
                _testing.value = false
                return@launch
            }
            // the picks a song really plays with, so data saver's lighter stream is what gets tested
            val result = withContext(Dispatchers.IO) {
                runCatching { module.diagnose(track, modules.playbackPicks(id, module)) { report(it) } }
                    .getOrElse { e ->
                        report(DiagnosticStep(context.getString(R.string.s3_module_step_error), false, e.message ?: e.javaClass.simpleName))
                        null
                    }
            }
            val stream = (result as? ResolveResult.Found)?.stream
            val drm = stream?.drm as? StreamDrm.Widevine
            var licensed = stream != null && drm == null
            if (drm != null) {
                val licenseStep = context.getString(R.string.s3_module_step_license)
                report(DiagnosticStep(licenseStep, null, context.getString(R.string.s3_module_test_license_asking)))
                val outcome = withContext(Dispatchers.IO) { runCatching { checkWidevine(drm) } }
                licensed = outcome.isSuccess
                report(
                    outcome.fold(
                        onSuccess = { DiagnosticStep(licenseStep, true, it) },
                        onFailure = { DiagnosticStep(licenseStep, false, it.message ?: it.javaClass.simpleName) },
                    )
                )
            }
            // a license alone isn't proof since apple's enhanced streams licensed fine and then decrypted nothing, so the test ends by really decoding the start of the song
            if (stream != null && licensed) {
                val playStep = context.getString(R.string.s3_module_step_play)
                report(DiagnosticStep(playStep, null, context.getString(R.string.s3_module_test_play_decoding)))
                val outcome = runCatching { checkPlayback(id, stream) }
                report(
                    outcome.fold(
                        onSuccess = { DiagnosticStep(playStep, true, it) },
                        onFailure = { DiagnosticStep(playStep, false, it.message ?: it.javaClass.simpleName) },
                    )
                )
            }
            modules.refresh()
            _testing.value = false
        }
    }

    private suspend fun testLyrics(module: LyricsModule, track: TrackQuery) {
        val step = context.getString(R.string.s3_module_step_lyrics)
        report(DiagnosticStep(step, null, context.getString(R.string.s3_module_test_lyrics_asking, module.info.name)))
        val lyrics = withContext(Dispatchers.IO) { runCatching { module.lyrics(track) } }
        report(
            lyrics.fold(
                onSuccess = { text ->
                    val lines = text?.lines()?.map { it.replace(LrcTime, "").trim() }?.filter { it.isNotEmpty() }.orEmpty()
                    val timed = text?.let { LrcTime.containsMatchIn(it) } == true
                    if (lines.isEmpty()) {
                        DiagnosticStep(step, false, context.getString(R.string.s3_module_test_no_lyrics, track.title))
                    } else {
                        val kind = context.getString(if (timed) R.string.s3_module_test_timed else R.string.s3_module_test_plain)
                        DiagnosticStep(step, true, context.getString(R.string.s3_module_test_lyrics_lines, lines.size, kind, lines.first()))
                    }
                },
                onFailure = { DiagnosticStep(step, false, it.message ?: it.javaClass.simpleName) },
            )
        )
    }

    private suspend fun testMetadata(module: MetadataModule, track: TrackQuery) {
        val step = context.getString(R.string.s3_module_step_info)
        report(DiagnosticStep(step, null, context.getString(R.string.s3_module_test_info_asking, module.info.name)))
        val found = withContext(Dispatchers.IO) { runCatching { module.metadata(track) } }
        report(
            found.fold(
                onSuccess = { info ->
                    if (info == null) return@fold DiagnosticStep(step, false, context.getString(R.string.s3_module_test_no_info, track.title))
                    val facts = listOfNotNull(
                        info.genres.firstOrNull(),
                        info.releaseDate,
                        info.album,
                        info.writers.takeIf { it.isNotEmpty() }?.let {
                            context.getString(R.string.s3_module_test_written_by, it.joinToString(", "))
                        },
                        info.label,
                        info.about?.let { context.getString(R.string.s3_module_test_says_about) },
                    )
                    DiagnosticStep(
                        step,
                        true,
                        facts.joinToString(" · ").ifBlank { context.getString(R.string.s3_module_test_empty_answer) },
                    )
                },
                onFailure = { DiagnosticStep(step, false, it.message ?: it.javaClass.simpleName) },
            )
        )
    }

    private fun report(step: DiagnosticStep) {
        // release builds drop Timber; this shows in `adb logcat -s ModuleTest`
        if (step.ok != null) android.util.Log.i("ModuleTest", "${if (step.ok == true) "OK" else "FAIL"} ${step.name}: ${step.detail}")
        val list = _steps.value.toMutableList()
        val at = list.indexOfFirst { it.name == step.name }
        if (at >= 0) list[at] = step else list += step
        _steps.value = list
    }

    // plays the stream in a throwaway muted player until two seconds have been decoded, the whole path playback takes with the playlist, segments, drm sessions and the decoder and nothing faked
    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun checkPlayback(id: String, stream: com.mochyy.mochymusic.module.SourceStream): String {
        val safe = com.mochyy.mochymusic.modules.security.ModuleUrlGuard.sanitizeStream(stream, registry.reachOf(id))
            ?: throw java.io.IOException(context.getString(R.string.s3_module_test_blocked_url))
        val drm = safe.drm as? StreamDrm.Widevine
        // http plus inline data: playlists (apple music hands its stream over as one), so a module still can't make exoplayer open file:// or content://; plain http on the home network goes over the lan client like playback's
        val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(false)
            .setDefaultRequestProperties(safe.headers)
        val lanOrHttp = com.mochyy.mochymusic.playback.ModuleLanRouter.Factory(httpFactory)
        val factory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(com.mochyy.mochymusic.playback.HttpOrInlineDataSource.Factory(lanOrHttp))
        if (drm != null) factory.setDrmSessionManagerProvider { WidevineDrm.sessionManager(drm.license) }
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(context).setMediaSourceFactory(factory).build()
        var error: androidx.media3.common.PlaybackException? = null
        try {
            player.volume = 0f
            player.addListener(object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                    error = e
                }
            })
            val item = androidx.media3.common.MediaItem.Builder()
                .setUri(safe.url)
                .apply {
                    if (safe.format == com.mochyy.mochymusic.module.StreamFormat.Hls) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    if (drm != null) setDrmConfiguration(
                        androidx.media3.common.MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setMultiSession(true).build()
                    )
                }
                .build()
            player.setMediaItem(item)
            player.prepare()
            player.play()
            val deadline = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < deadline) {
                error?.let { e ->
                    android.util.Log.w("ModuleTest", "Test playback failed", e)
                    throw java.io.IOException(generateSequence<Throwable>(e) { it.cause }.last().message ?: e.errorCodeName)
                }
                if (player.currentPosition >= 2_000) {
                    return context.getString(R.string.s3_module_test_play_decoded, player.currentPosition / 1000, safe.qualityLabel)
                }
                kotlinx.coroutines.delay(200)
            }
            throw java.io.IOException(context.getString(R.string.s3_module_test_play_timeout))
        } finally {
            player.release()
        }
    }

    // opens a widevine session on the device's own cdm and has every key of the stream licensed, the same exchange playback makes, without playing anything
    @androidx.annotation.OptIn(UnstableApi::class)
    private fun checkWidevine(drm: StreamDrm.Widevine): String {
        val mediaDrm = MediaDrm(C.WIDEVINE_UUID)
        var session: ByteArray? = null
        try {
            val level = runCatching { mediaDrm.getPropertyString("securityLevel") }.getOrNull()
            session = try {
                mediaDrm.openSession()
            } catch (e: NotProvisionedException) {
                val request = mediaDrm.provisionRequest
                mediaDrm.provideProvisionResponse(WidevineDrm.provision(request.defaultUrl, request.data))
                mediaDrm.openSession()
            }
            drm.initData.forEach { pssh ->
                val request = mediaDrm.getKeyRequest(session, pssh, "audio/mp4", MediaDrm.KEY_TYPE_STREAMING, null)
                mediaDrm.provideKeyResponse(session, drm.license.acquire(request.data))
            }
            return context.getString(R.string.s3_module_test_license_ok, level ?: "?", drm.initData.size)
        } finally {
            session?.let { runCatching { mediaDrm.closeSession(it) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mediaDrm.close() else @Suppress("DEPRECATION") mediaDrm.release()
        }
    }

    private companion object {
        const val AppleApi = "https://amp-api.music.apple.com/"
        val LrcTime = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?]""")
        // a zip for a module's list is read no further than this, the same ceiling the js modules put on one
        const val MaxItemsZipBytes = 25 * 1024 * 1024
    }
}

/** what adding a pack did: its providers, and the modules it brought that didn't go in */
data class PackAdded(val providerIds: List<String>, val skipped: List<PackModules.Skipped>)
