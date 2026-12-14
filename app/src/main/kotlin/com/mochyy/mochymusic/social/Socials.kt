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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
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

enum class SocialProblem { Offline, Discord, Server }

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
    }

    /** Discord's sign-in page, for when there's no discord login yet or it's from before mochy asked about server membership. */
    suspend fun discordLoginUri(): Uri {
        connectAfterDiscord = true
        _account.value = SocialAccount.Connecting
        return discord.loginUri()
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
                remember(reply.value.me, reply.value.member, reply.value.memberScope)
                scope.launch { pushListeningTime(force = true) }
            }
            is SocialReply.Refused -> _account.value = SocialAccount.Failed(if (reply.status in 401..403) SocialProblem.Discord else SocialProblem.Server)
            SocialReply.Offline -> _account.value = SocialAccount.Failed(SocialProblem.Offline)
        }
        return true
    }

    /** The newest copy of your own profile; a session the server forgot signs out here too. */
    suspend fun refreshMe() {
        val current = session ?: return
        when (val reply = api.me(current)) {
            is SocialReply.Ok -> {
                val signedIn = _account.value as? SocialAccount.SignedIn
                remember(reply.value, signedIn?.member ?: false, signedIn?.memberScope ?: true)
            }
            is SocialReply.Refused -> if (reply.status == 401) forgetSession()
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

    /** Puts a playlist, album or artist on your profile (first in its row) or takes it off; [done] hears whether it stuck. */
    fun setSharedSoon(item: SocialShare, on: Boolean, done: (Boolean) -> Unit) {
        val current = session ?: return done(false)
        val me = (_account.value as? SocialAccount.SignedIn)?.me ?: return done(false)
        scope.launch {
            val all = me.shares.playlists + me.shares.albums + me.shares.artists
            val others = all.filterNot { it.kind == item.kind && it.ref == item.ref }
            val items = buildJsonArray {
                (if (on) listOf(item) + others else others).forEach { add(api.json.encodeToJsonElement(SocialShare.serializer(), it)) }
            }
            val reply = api.setShares(current, items)
            if (reply is SocialReply.Ok) {
                val signedIn = _account.value as? SocialAccount.SignedIn
                remember(reply.value, signedIn?.member ?: false, signedIn?.memberScope ?: true)
            }
            done(reply is SocialReply.Ok)
        }
    }

    /** Sends the listening time when it changed, at most once an hour; safe to call whenever mochy comes to the front. */
    fun pushListeningTimeSoon() {
        if (session != null) scope.launch { pushListeningTime(force = false) }
    }

    // all time and this year, worked out from the play history on the phone; the server never sees what was played
    private suspend fun pushListeningTime(force: Boolean) = pushing.withLock {
        val current = session ?: return@withLock
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(TimeCheckedAtKey, 0) < HourMs) return@withLock
        prefs.edit { putLong(TimeCheckedAtKey, now) }
        val allMs = database.totalListeningTimeMs().first()
        val year = LocalDate.now(ZoneOffset.UTC).year
        val yearMs = database.listeningTimeSinceMs(LocalDateTime.of(year, 1, 1, 0, 0))
        val stamp = "$allMs|$yearMs|$year"
        if (stamp != prefs.getString(TimeSentKey, null) && api.setListeningTime(current, allMs, yearMs, year) is SocialReply.Ok) {
            prefs.edit { putString(TimeSentKey, stamp) }
        }
        syncAvatarChoice()
    }

    /** A local picture in the app means no picture on socials, so the discord one never shows up somewhere unexpected. */
    suspend fun syncAvatarChoice() {
        val me = (_account.value as? SocialAccount.SignedIn)?.me ?: return
        val hasLocal = context.dataStore.data.first()[ProfilePicUriKey] != null
        if (me.settings != null && me.settings.hideAvatar != hasLocal) edit(buildJsonObject { put("hideAvatar", hasLocal) })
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
        _session.value = null
        _account.value = SocialAccount.SignedOut
    }

    private fun readSession(): String? {
        val sealed = prefs.getString(SessionKey, null) ?: return null
        val opened = SecretVault.open(sealed, SecretVault.SocialDomain) ?: return null.also { prefs.edit { remove(SessionKey) } }
        SecretGuard.register(GuardSlot, opened)
        return opened
    }

    // the last profile the server sent, so the pages open filled in before the network answers
    private fun cachedAccount(): SocialAccount {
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
        val SignedOutReply = SocialReply.Refused(401, "signed_out")
    }
}
