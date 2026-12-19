// signing in to mochy's server with the discord login mochy already has, and everything the social pages ask of it

package com.mochyy.mochymusic.social

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.discord.DiscordAuth
import com.mochyy.mochymusic.discord.DiscordLogin
import com.mochyy.mochymusic.modules.security.SecretGuard
import com.mochyy.mochymusic.ui.screens.profile.ProfileStore
import com.mochyy.mochymusic.utils.SecretVault
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SocialAccount {
    data object SignedOut : SocialAccount

    /** discord's page is open, or mochy's server is checking the login */
    data object Connecting : SocialAccount

    /** [member] is whether they're in mochy's bar, which rooms on mochy's server need */
    data class SignedIn(val me: SocialProfile, val member: Boolean, val memberScope: Boolean) : SocialAccount

    data class Failed(val problem: SocialProblem) : SocialAccount
}

enum class SocialProblem { Offline, Discord, Server, Unofficial }

@Singleton
class Socials @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: SocialApi,
    private val discord: DiscordAuth,
    private val database: MusicDatabase,
) {
    private val prefs = context.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pushing = Mutex()
    private val _session = MutableStateFlow(readSession())
    private val _account = MutableStateFlow(cachedAccount())

    val account: StateFlow<SocialAccount> = _account.asStateFlow()
    val session: String? get() = _session.value
    val hasDiscord: Flow<Boolean> = discord.signedIn

    // set while discord's page is open for the socials page, so finishing there carries straight on to mochy's server
    @Volatile private var connectAfterDiscord = false
    @Volatile private var lastMeRefreshAt = 0L

    init {
        scope.launch {
            discord.signedIn.collect { signedIn ->
                if (signedIn && connectAfterDiscord) {
                    connectAfterDiscord = false
                    connect()
                }
            }
        }
        scope.launch {
            discord.login.collect { login ->
                if (login is DiscordLogin.Failed && connectAfterDiscord) {
                    connectAfterDiscord = false
                    _account.value = SocialAccount.Failed(SocialProblem.Discord)
                }
            }
        }
        // Keep simulated fork testing reversible: lock all social state when enabled without deleting the real session, and restore immediately when turned back off.
        scope.launch {
            context.dataStore.data
                .map { it[com.mochyy.mochymusic.constants.SimulateForkKey] ?: false }
                .distinctUntilChanged()
                .collect { simulating ->
                    if (simulating || !OfficialApp.isAllowed(context)) {
                        _account.value = SocialAccount.Failed(SocialProblem.Unofficial)
                    } else {
                        val restored = cachedAccount()
                        _account.value = restored
                        if (restored is SocialAccount.SignedIn) refreshMe()
                    }
                }
        }
    }

    /** Discord's sign-in page, for when there's no discord login yet or it's from before mochy asked about server membership. */
    suspend fun discordLoginUri(): Uri {
        connectAfterDiscord = true
        _account.value = SocialAccount.Connecting
        return discord.loginUri()
    }

    /** discord's code pasted from the page its sign-in ends on; null once connected, otherwise what went wrong */
    suspend fun pasteDiscordCode(code: String): String? {
        if (!discord.finishWithCode(code)) return context.getString(com.mochyy.mochymusic.R.string.paste_token_start_first)
        (discord.login.value as? DiscordLogin.Failed)?.let { return it.message }
        connect()
        return null
    }

    /** Back from the browser without finishing; the page goes back to its button. */
    fun cancelDiscordWait() {
        if (!connectAfterDiscord) return
        connectAfterDiscord = false
        discord.cancelWaiting()
        if (_account.value == SocialAccount.Connecting) _account.value = cachedAccount()
    }

    /** Signs in to mochy's server with the discord login; false when there isn't a discord login to use yet. */
    suspend fun connect(): Boolean {
        if (!OfficialApp.isAllowed(context)) {
            _account.value = SocialAccount.Failed(SocialProblem.Unofficial)
            return true
        }
        val token = discord.accessToken() ?: return false
        _account.value = SocialAccount.Connecting
        var reply = api.signIn(token, session)
        // discord turned the token down, so renew it once and try again
        if (reply is SocialReply.Refused && reply.code == "discord_signed_out") {
            val fresh = discord.renew(token)
            if (fresh == null) {
                _account.value = cachedAccount()
                return false
            }
            reply = api.signIn(fresh, session)
        }
        when (reply) {
            is SocialReply.Ok -> {
                reply.value.session?.let(::saveSession)
                var me = reply.value.me
                // logging into discord replaces any old local picture across the whole app with the discord avatar
                if (me.settings?.hideAvatar == true) {
                    val unhidden = api.editMe(session ?: reply.value.session.orEmpty(), buildJsonObject { put("hideAvatar", false) })
                    if (unhidden is SocialReply.Ok) me = unhidden.value
                }
                val discordAvatar = me.avatar ?: discord.profile.first()?.avatarUrl
                if (!discordAvatar.isNullOrBlank()) {
                    ProfileStore.setRemotePhoto(context, discordAvatar)
                }
                lastMeRefreshAt = System.currentTimeMillis()
                remember(me, reply.value.member, reply.value.memberScope)
                scope.launch { pushListeningTime(force = true) }
            }
            is SocialReply.Refused -> _account.value = SocialAccount.Failed(
                when {
                    reply.code == OfficialApp.UnofficialCode -> SocialProblem.Unofficial
                    reply.status in 401..403 -> SocialProblem.Discord
                    else -> SocialProblem.Server
                },
            )
            SocialReply.Offline -> _account.value = SocialAccount.Failed(SocialProblem.Offline)
        }
        return true
    }

    // refreshes your own profile with a short cooldown so reopening the screen doesn't repeat d1 queries
    suspend fun refreshMe(force: Boolean = false) {
        if (!OfficialApp.isAllowed(context)) {
            _account.value = SocialAccount.Failed(SocialProblem.Unofficial)
            return
        }
        val current = session ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastMeRefreshAt < RefreshCooldownMs && _account.value is SocialAccount.SignedIn) return
        when (val reply = api.me(current)) {
            is SocialReply.Ok -> {
                lastMeRefreshAt = now
                val signedIn = _account.value as? SocialAccount.SignedIn
                remember(reply.value, signedIn?.member ?: false, signedIn?.memberScope ?: true)
                syncAppAvatarFromDiscord(reply.value.avatar)
            }
            is SocialReply.Refused -> when {
                reply.code == OfficialApp.UnofficialCode -> {
                    _account.value = SocialAccount.Failed(SocialProblem.Unofficial)
                }
                reply.status == 401 -> forgetSession()
            }
            SocialReply.Offline -> Unit
        }
    }

    suspend fun edit(changes: JsonObject): SocialReply<SocialProfile> {
        val current = session ?: return SignedOutReply
        val reply = api.editMe(current, changes)
        if (reply is SocialReply.Ok) {
            val signedIn = _account.value as? SocialAccount.SignedIn
            remember(reply.value, signedIn?.member ?: false, signedIn?.memberScope ?: true)
        }
        return reply
    }

    /** Signs out of mochy's server only; the discord login and its status stay as they are. */
    suspend fun signOut() {
        session?.let { api.signOut(it) }
        forgetSession()
    }

    suspend fun deleteProfile(): Boolean {
        val current = session ?: return false
        if (api.deleteMe(current) !is SocialReply.Ok) return false
        forgetSession()
        return true
    }

    suspend fun profile(handle: String): SocialReply<SocialProfile> = api.user(session, handle)

    suspend fun follow(handle: String, on: Boolean): SocialReply<Unit> = session?.let { api.follow(it, handle, on) } ?: SignedOutReply

    suspend fun search(query: String): SocialReply<List<SocialPerson>> = session?.let { api.search(it, query) } ?: SignedOutReply

    suspend fun follows(handle: String, list: PeopleKind, before: Long?): SocialReply<PeoplePage> = api.follows(session, handle, list, before)

    // toggles a single item on your profile with one small request and updates cached shares locally
    fun setSharedSoon(item: SocialShare, on: Boolean, done: (Boolean) -> Unit) {
        val current = session ?: return done(false)
        val signedIn = _account.value as? SocialAccount.SignedIn ?: return done(false)
        scope.launch {
            val reply = if (on) api.upsertShare(current, item) else api.removeShare(current, item.kind, item.ref)
            if (reply is SocialReply.Ok) {
                val latest = (_account.value as? SocialAccount.SignedIn) ?: signedIn
                val updated = updateLocalShares(latest.me, item, on)
                remember(updated, latest.member, latest.memberScope)
            }
            done(reply is SocialReply.Ok)
        }
    }

    // suspend variant for workflows that first upload a local playlist and then pin it to the profile
    suspend fun setShared(item: SocialShare, on: Boolean): Boolean {
        val current = session ?: return false
        val signedIn = _account.value as? SocialAccount.SignedIn ?: return false
        val reply = if (on) api.upsertShare(current, item) else api.removeShare(current, item.kind, item.ref)
        if (reply is SocialReply.Ok) {
            val latest = (_account.value as? SocialAccount.SignedIn) ?: signedIn
            remember(updateLocalShares(latest.me, item, on), latest.member, latest.memberScope)
            return true
        }
        return false
    }

    private fun updateLocalShares(me: SocialProfile, item: SocialShare, on: Boolean): SocialProfile {
        fun editList(list: List<SocialShare>): List<SocialShare> {
            val without = list.filterNot { it.ref == item.ref }
            return if (on) (listOf(item) + without).take(30) else without
        }
        val shares = when (item.kind) {
            "playlist" -> me.shares.copy(playlists = editList(me.shares.playlists))
            "album" -> me.shares.copy(albums = editList(me.shares.albums))
            else -> me.shares.copy(artists = editList(me.shares.artists))
        }
        return me.copy(shares = shares)
    }

    /** Sends the listening time when it changed, at most once an hour; safe to call whenever mochy comes to the front. */
    fun pushListeningTimeSoon() {
        if (session != null) scope.launch { pushListeningTime(force = false) }
    }

    // rounds to whole minutes and bundles week, month, past years and hideAvatar in one d1 write
    private suspend fun pushListeningTime(force: Boolean) = pushing.withLock {
        val current = session ?: return@withLock
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(TimeCheckedAtKey, 0) < HourMs) return@withLock
        prefs.edit { putLong(TimeCheckedAtKey, now) }
        fun roundMin(ms: Long) = (ms / 60_000L) * 60_000L
        val today = LocalDate.now(ZoneOffset.UTC)
        val year = today.year
        val allMs = roundMin(database.totalListeningTimeMs().first())
        val yearMs = roundMin(database.listeningTimeSinceMs(LocalDateTime.of(year, 1, 1, 0, 0)))
        val monthMs = roundMin(database.listeningTimeSinceMs(LocalDateTime.of(year, today.monthValue, 1, 0, 0)))
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekMs = roundMin(database.listeningTimeSinceMs(weekStart.atStartOfDay()))
        val pastYears = buildMap {
            for (y in (year - 1) downTo (year - 4)) {
                val ms = roundMin(
                    database.listeningTimeBetweenMs(
                        LocalDateTime.of(y, 1, 1, 0, 0),
                        LocalDateTime.of(y + 1, 1, 1, 0, 0),
                    ),
                )
                if (ms > 0L) put(y.toString(), ms)
            }
        }
        val hasLocal = ProfileStore.isLocalPhoto(context.dataStore.data.first()[ProfilePicUriKey])
        val yearsStamp = pastYears.entries.joinToString(",") { "${it.key}:${it.value}" }
        val stamp = "$allMs|$yearMs|$year|$monthMs|$weekMs|$yearsStamp|$hasLocal"
        if (stamp != prefs.getString(TimeSentKey, null) &&
            api.setListeningTime(current, allMs, yearMs, year, weekMs, monthMs, pastYears, hasLocal) is SocialReply.Ok
        ) {
            prefs.edit { putString(TimeSentKey, stamp) }
            val signedIn = _account.value as? SocialAccount.SignedIn
            if (signedIn != null) {
                val updatedTime = ListeningTime(
                    allMs = allMs,
                    yearMs = yearMs,
                    year = year,
                    weekMs = weekMs,
                    monthMs = monthMs,
                    years = pastYears,
                    shown = signedIn.me.time?.shown ?: true,
                )
                val updatedSettings = signedIn.me.settings?.copy(hideAvatar = hasLocal)
                remember(signedIn.me.copy(time = updatedTime, settings = updatedSettings), signedIn.member, signedIn.memberScope)
            }
        }
    }

    // a local file override hides the public discord avatar; a synced discord url shows it publicly
    suspend fun syncAvatarChoice() {
        val me = (_account.value as? SocialAccount.SignedIn)?.me ?: return
        val hasLocal = ProfileStore.isLocalPhoto(context.dataStore.data.first()[ProfilePicUriKey])
        if (me.settings != null && me.settings.hideAvatar != hasLocal) edit(buildJsonObject { put("hideAvatar", hasLocal) })
    }

    // restores the discord picture publicly and across the app after removing a local picture override
    suspend fun restoreDiscordAvatar() {
        val reply = edit(buildJsonObject { put("hideAvatar", false) })
        val avatar = (reply as? SocialReply.Ok)?.value?.avatar
            ?: (_account.value as? SocialAccount.SignedIn)?.me?.avatar
            ?: discord.profile.first()?.avatarUrl
        if (!avatar.isNullOrBlank()) ProfileStore.setRemotePhoto(context, avatar)
    }

    // keeps the app-wide picture in sync with discord whenever the user has not chosen a local override
    private suspend fun syncAppAvatarFromDiscord(discordAvatar: String?) {
        if (discordAvatar.isNullOrBlank()) return
        val current = context.dataStore.data.first()[ProfilePicUriKey]
        if (!ProfileStore.isLocalPhoto(current) && current != discordAvatar) {
            ProfileStore.setRemotePhoto(context, discordAvatar)
        }
    }

    private fun remember(me: SocialProfile, member: Boolean, memberScope: Boolean) {
        _account.value = SocialAccount.SignedIn(me, member, memberScope)
        prefs.edit {
            putString(MeKey, api.json.encodeToString(SocialProfile.serializer(), me))
            putBoolean(MemberKey, member)
            putBoolean(MemberScopeKey, memberScope)
        }
    }

    private fun saveSession(value: String) {
        prefs.edit { putString(SessionKey, SecretVault.seal(value, SecretVault.SocialDomain)) }
        SecretGuard.register(GuardSlot, value)
        _session.value = value
    }

    private fun forgetSession() {
        prefs.edit {
            remove(SessionKey)
            remove(MeKey)
            remove(TimeSentKey)
        }
        SecretGuard.clear(GuardSlot)
        lastMeRefreshAt = 0L
        _session.value = null
        _account.value = SocialAccount.SignedOut
        scope.launch { ProfileStore.clearRemotePhoto(context) }
    }

    private fun readSession(): String? {
        val sealed = prefs.getString(SessionKey, null) ?: return null
        val opened = SecretVault.open(sealed, SecretVault.SocialDomain) ?: return null.also { prefs.edit { remove(SessionKey) } }
        SecretGuard.register(GuardSlot, opened)
        return opened
    }

    // the last profile the server sent, so the pages open filled in before the network answers
    private fun cachedAccount(): SocialAccount {
        if (!OfficialApp.isAllowed(context)) return SocialAccount.Failed(SocialProblem.Unofficial)
        if (prefs.getString(SessionKey, null) == null) return SocialAccount.SignedOut
        val me = prefs.getString(MeKey, null)?.let { runCatching { api.json.decodeFromString(SocialProfile.serializer(), it) }.getOrNull() }
            ?: return SocialAccount.SignedOut
        return SocialAccount.SignedIn(me, prefs.getBoolean(MemberKey, false), prefs.getBoolean(MemberScopeKey, true))
    }

    private companion object {
        const val PrefsName = "socials"
        const val SessionKey = "session"
        const val MeKey = "me"
        const val MemberKey = "member"
        const val MemberScopeKey = "member_scope"
        const val TimeSentKey = "time_sent"
        const val TimeCheckedAtKey = "time_checked_at"
        const val GuardSlot = "socials"
        const val HourMs = 60 * 60 * 1000L
        const val RefreshCooldownMs = 30_000L
        val SignedOutReply = SocialReply.Refused(401, "signed_out")
    }
}
