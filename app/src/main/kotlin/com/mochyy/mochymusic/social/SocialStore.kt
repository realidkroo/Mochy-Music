package com.mochyy.mochymusic.social

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local persistent store for Dragon UID, username, friends list, and chat/song history.
 * Saved as JSON inside app-private storage (filesDir/social/dragon_social.json) so we never
 * have to touch the Room database schema or risk corrupting music library migrations.
 */
@Singleton
class SocialStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val file: File
        get() = File(context.filesDir, "social/dragon_social.json").apply {
            parentFile?.mkdirs()
        }

    private val lock = Any()
    private val _state = MutableStateFlow(loadOrCreateInitial())
    val state: StateFlow<SocialState> = _state.asStateFlow()

    private fun loadOrCreateInitial(): SocialState {
        synchronized(lock) {
            runCatching {
                if (file.exists()) {
                    val json = JSONObject(file.readText(Charsets.UTF_8))
                    return parseState(json)
                }
            }.onFailure { err ->
                Timber.tag("SocialStore").w(err, "Failed reading social store; creating fresh profile")
            }

            val fresh = SocialState(
                profile = SocialProfile(
                    uid = generateNumericUid(),
                    username = generateDefaultUsername(),
                    displayName = "Dragon Listener",
                ),
            )
            saveStateLocked(fresh)
            return fresh
        }
    }

    suspend fun updateProfile(username: String, displayName: String, bio: String): SocialProfile =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val cleanUser = normalizeUsername(username).ifBlank { _state.value.profile.username }
                val cleanName = displayName.trim().take(36).ifBlank { cleanUser }
                val updatedProfile = _state.value.profile.copy(
                    username = cleanUser,
                    displayName = cleanName,
                    bio = bio.trim().take(120),
                )
                val updated = _state.value.copy(profile = updatedProfile)
                saveStateLocked(updated)
                _state.value = updated
                updatedProfile
            }
        }

    suspend fun setSyncServerUrl(url: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleaned = url.trim().trimEnd('/')
            val updated = _state.value.copy(syncServerUrl = cleaned)
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    suspend fun markSyncedNow() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = _state.value.copy(lastSyncedAt = System.currentTimeMillis())
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    suspend fun addOrUpdateFriend(friend: SocialFriend): SocialFriend = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val normalized = friend.copy(
                uid = friend.uid.trim().uppercase(Locale.ROOT),
                username = normalizeUsername(friend.username).ifBlank { "friend" },
                displayName = friend.displayName.trim().ifBlank { friend.username },
            )
            val existing = _state.value.friends.filterNot {
                it.uid.equals(normalized.uid, ignoreCase = true) ||
                    it.username.equals(normalized.username, ignoreCase = true)
            }
            val updated = _state.value.copy(friends = listOf(normalized) + existing)
            saveStateLocked(updated)
            _state.value = updated
            normalized
        }
    }

    suspend fun removeFriend(uid: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = _state.value.copy(
                friends = _state.value.friends.filterNot { it.uid.equals(uid, ignoreCase = true) },
                messagesByPeer = _state.value.messagesByPeer - uid,
            )
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    suspend fun addMessage(message: SocialMessage) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val peerKey = message.peerUid.trim().uppercase(Locale.ROOT)
            val current = _state.value.messagesByPeer[peerKey].orEmpty()
            if (current.any { it.id == message.id }) return@withContext
            val next = (current + message).sortedBy { it.timestamp }.takeLast(300)
            val map = _state.value.messagesByPeer.toMutableMap().apply { put(peerKey, next) }
            val updated = _state.value.copy(messagesByPeer = map)
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    suspend fun mergeMessages(peerUid: String, incoming: List<SocialMessage>) = withContext(Dispatchers.IO) {
        if (incoming.isEmpty()) return@withContext
        synchronized(lock) {
            val peerKey = peerUid.trim().uppercase(Locale.ROOT)
            val existing = _state.value.messagesByPeer[peerKey].orEmpty()
            val byId = LinkedHashMap<String, SocialMessage>()
            existing.forEach { byId[it.id] = it }
            incoming.forEach { msg ->
                val normalized = msg.copy(peerUid = peerKey, isLocalOnly = false)
                byId[normalized.id] = normalized
            }
            val sorted = byId.values.sortedBy { it.timestamp }.takeLast(300)
            val map = _state.value.messagesByPeer.toMutableMap().apply { put(peerKey, sorted) }
            val updated = _state.value.copy(messagesByPeer = map, lastSyncedAt = System.currentTimeMillis())
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    suspend fun markMessageSynced(peerUid: String, messageId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val peerKey = peerUid.trim().uppercase(Locale.ROOT)
            val current = _state.value.messagesByPeer[peerKey].orEmpty()
            val updatedList = current.map { if (it.id == messageId) it.copy(isLocalOnly = false) else it }
            val map = _state.value.messagesByPeer.toMutableMap().apply { put(peerKey, updatedList) }
            val updated = _state.value.copy(messagesByPeer = map, lastSyncedAt = System.currentTimeMillis())
            saveStateLocked(updated)
            _state.value = updated
        }
    }

    fun buildFriendShareCode(profile: SocialProfile = _state.value.profile): String {
        val u = Uri.encode(profile.username)
        val n = Uri.encode(profile.displayName)
        return "dragon://friend?uid=${Uri.encode(profile.uid)}&username=$u&name=$n"
    }

    fun parseFriendShareInput(raw: String): SocialFriend? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Case 1: dragon://friend?uid=...&username=...&name=...
        if (trimmed.contains("dragon://friend")) {
            val uriStr = trimmed.substring(trimmed.indexOf("dragon://friend")).lineSequence().first().trim()
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull()
            val uid = uri?.getQueryParameter("uid")?.trim().orEmpty()
            val username = uri?.getQueryParameter("username")?.trim().orEmpty()
            val name = uri?.getQueryParameter("name")?.trim().orEmpty()
            if (uid.isNotEmpty() || username.isNotEmpty()) {
                val cleanUser = normalizeUsername(username.ifBlank { uid })
                return SocialFriend(
                    uid = uid.ifBlank { deterministicUidForUsername(cleanUser) },
                    username = cleanUser,
                    displayName = name.ifBlank { cleanUser },
                )
            }
        }

        // Case 2: "UID: DRG-1234-5678" anywhere in pasted text
        val uidMatch = Regex("""\bDRG-\d{4}-\d{4}\b""", RegexOption.IGNORE_CASE).find(trimmed)
        val userMatch = Regex("""@([a-zA-Z0-9._-]{2,24})""").find(trimmed)

        if (uidMatch != null || userMatch != null) {
            val username = normalizeUsername(userMatch?.groupValues?.get(1) ?: trimmed.take(20))
            val uid = uidMatch?.value?.uppercase(Locale.ROOT) ?: deterministicUidForUsername(username)
            return SocialFriend(
                uid = uid,
                username = username.ifBlank { "friend" },
                displayName = username.replaceFirstChar { it.titlecase(Locale.ROOT) }.ifBlank { "Friend" },
            )
        }

        // Case 3: Plain username or numeric UID
        val cleanUser = normalizeUsername(trimmed)
        if (cleanUser.length >= 2) {
            return SocialFriend(
                uid = deterministicUidForUsername(cleanUser),
                username = cleanUser,
                displayName = cleanUser.replaceFirstChar { it.titlecase(Locale.ROOT) },
            )
        }
        return null
    }

    fun buildSongShareCode(song: SharedSongPayload, from: SocialProfile = _state.value.profile): String {
        val sb = StringBuilder("dragon://song")
            .append("?id=").append(Uri.encode(song.id))
            .append("&title=").append(Uri.encode(song.title))
            .append("&artist=").append(Uri.encode(song.artist))
            .append("&dur=").append(song.durationSeconds)
            .append("&fromUid=").append(Uri.encode(from.uid))
            .append("&fromName=").append(Uri.encode(from.displayName))
        if (!song.thumbnailUrl.isNullOrBlank()) {
            sb.append("&thumb=").append(Uri.encode(song.thumbnailUrl))
        }
        return sb.toString()
    }

    fun parseSongShareCode(raw: String): Pair<SharedSongPayload, String?>? {
        val idx = raw.indexOf("dragon://song")
        if (idx < 0) return null
        val uriStr = raw.substring(idx).lineSequence().first().trim()
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
        val id = uri.getQueryParameter("id")?.takeIf { it.isNotBlank() } ?: return null
        val title = uri.getQueryParameter("title")?.takeIf { it.isNotBlank() } ?: "Shared Song"
        val artist = uri.getQueryParameter("artist")?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val dur = uri.getQueryParameter("dur")?.toIntOrNull() ?: -1
        val thumb = uri.getQueryParameter("thumb")?.takeIf { it.isNotBlank() }
        val fromName = uri.getQueryParameter("fromName")?.takeIf { it.isNotBlank() }
        return SharedSongPayload(
            id = id,
            title = title,
            artist = artist,
            thumbnailUrl = thumb,
            durationSeconds = dur,
        ) to fromName
    }

    private fun saveStateLocked(state: SocialState) {
        runCatching {
            val json = JSONObject().apply {
                put(
                    "profile",
                    JSONObject()
                        .put("uid", state.profile.uid)
                        .put("username", state.profile.username)
                        .put("displayName", state.profile.displayName)
                        .put("bio", state.profile.bio)
                        .put("createdAt", state.profile.createdAt),
                )
                put("syncServerUrl", state.syncServerUrl)
                put("lastSyncedAt", state.lastSyncedAt)
                put(
                    "friends",
                    JSONArray().apply {
                        state.friends.forEach { f ->
                            put(
                                JSONObject()
                                    .put("uid", f.uid)
                                    .put("username", f.username)
                                    .put("displayName", f.displayName)
                                    .put("addedAt", f.addedAt)
                                    .put("note", f.note),
                            )
                        }
                    },
                )
                put(
                    "messagesByPeer",
                    JSONObject().apply {
                        state.messagesByPeer.forEach { (peerUid, list) ->
                            put(
                                peerUid,
                                JSONArray().apply {
                                    list.forEach { m ->
                                        put(
                                            JSONObject()
                                                .put("id", m.id)
                                                .put("peerUid", m.peerUid)
                                                .put("senderUid", m.senderUid)
                                                .put("senderName", m.senderName)
                                                .put("text", m.text)
                                                .put("timestamp", m.timestamp)
                                                .put("isLocalOnly", m.isLocalOnly)
                                                .apply {
                                                    m.song?.let { s ->
                                                        put(
                                                            "song",
                                                            JSONObject()
                                                                .put("id", s.id)
                                                                .put("title", s.title)
                                                                .put("artist", s.artist)
                                                                .put("album", s.album ?: "")
                                                                .put("thumbnailUrl", s.thumbnailUrl ?: "")
                                                                .put("durationSeconds", s.durationSeconds),
                                                        )
                                                    }
                                                },
                                        )
                                    }
                                },
                            )
                        }
                    },
                )
            }
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json.toString(), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(json.toString(), Charsets.UTF_8)
                temp.delete()
            }
        }.onFailure { err ->
            Timber.tag("SocialStore").e(err, "Failed saving social store")
        }
    }

    private fun parseState(json: JSONObject): SocialState {
        val profJson = json.optJSONObject("profile")
        val profile = if (profJson != null) {
            SocialProfile(
                uid = profJson.optString("uid").ifBlank { generateNumericUid() },
                username = normalizeUsername(profJson.optString("username")).ifBlank { generateDefaultUsername() },
                displayName = profJson.optString("displayName").ifBlank { "Dragon Listener" },
                bio = profJson.optString("bio"),
                createdAt = profJson.optLong("createdAt", System.currentTimeMillis()),
            )
        } else {
            SocialProfile(
                uid = generateNumericUid(),
                username = generateDefaultUsername(),
                displayName = "Dragon Listener",
            )
        }

        val friendsArr = json.optJSONArray("friends") ?: JSONArray()
        val friends = buildList {
            for (i in 0 until friendsArr.length()) {
                val obj = friendsArr.optJSONObject(i) ?: continue
                val uid = obj.optString("uid").trim()
                val username = normalizeUsername(obj.optString("username"))
                if (uid.isEmpty() && username.isEmpty()) continue
                add(
                    SocialFriend(
                        uid = uid.ifBlank { deterministicUidForUsername(username) },
                        username = username.ifBlank { "friend" },
                        displayName = obj.optString("displayName").ifBlank { username },
                        addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                        note = obj.optString("note"),
                    ),
                )
            }
        }

        val messagesObj = json.optJSONObject("messagesByPeer") ?: JSONObject()
        val messagesByPeer = mutableMapOf<String, List<SocialMessage>>()
        val keys = messagesObj.keys()
        while (keys.hasNext()) {
            val peerUid = keys.next()
            val arr = messagesObj.optJSONArray(peerUid) ?: continue
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val songObj = m.optJSONObject("song")
                    val song = songObj?.optString("id")?.takeIf { it.isNotBlank() }?.let { songId ->
                        SharedSongPayload(
                            id = songId,
                            title = songObj.optString("title", "Song"),
                            artist = songObj.optString("artist", "Unknown Artist"),
                            album = songObj.optString("album").takeIf { it.isNotBlank() },
                            thumbnailUrl = songObj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                            durationSeconds = songObj.optInt("durationSeconds", -1),
                        )
                    }
                    add(
                        SocialMessage(
                            id = m.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            peerUid = m.optString("peerUid", peerUid),
                            senderUid = m.optString("senderUid"),
                            senderName = m.optString("senderName", "Friend"),
                            text = m.optString("text"),
                            song = song,
                            timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                            isLocalOnly = m.optBoolean("isLocalOnly", true),
                        ),
                    )
                }
            }
            messagesByPeer[peerUid] = list
        }

        return SocialState(
            profile = profile,
            friends = friends,
            messagesByPeer = messagesByPeer,
            syncServerUrl = json.optString("syncServerUrl"),
            lastSyncedAt = json.optLong("lastSyncedAt", 0L),
        )
    }

    companion object {
        private val random = SecureRandom()

        fun generateNumericUid(): String {
            val a = 1000 + random.nextInt(9000)
            val b = 1000 + random.nextInt(9000)
            return "DRG-$a-$b"
        }

        private fun generateDefaultUsername(): String {
            val n = 1000 + random.nextInt(9000)
            return "dragon_$n"
        }

        fun normalizeUsername(raw: String): String =
            raw.trim()
                .removePrefix("@")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9._-]"), "")
                .take(24)

        /**
         * Stable local UID placeholder when a user adds a friend only by username offline.
         * Replaced automatically with the real UID if synced via a Sheet/server or friend code.
         */
        fun deterministicUidForUsername(username: String): String {
            val h = username.lowercase(Locale.ROOT).hashCode()
            val a = 1000 + ((h ushr 16) and 0xFFFF) % 9000
            val b = 1000 + (h and 0xFFFF) % 9000
            return "DRG-$a-$b"
        }
    }
}
