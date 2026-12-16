// shared playlists: putting a playlist on mochy's server, joining or opening someone else's, and keeping every copy in step

package com.mochyy.mochymusic.social

import android.content.Context
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.completed
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import timber.log.Timber
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SharedResult {
    // playlistId is the local id on this phone, and remoteId is its shared id on mochy's server when known
    data class Ready(val playlistId: String, val remoteId: String? = null) : SharedResult
    data class Refused(val code: String) : SharedResult
    data object Offline : SharedResult
}

@Singleton
class SharedPlaylists @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val api: SocialApi,
    private val socials: Socials,
    private val database: MusicDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = SharedPlaylistStore(appContext)
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val pulledAt = ConcurrentHashMap<String, Long>()
    private val etags = ConcurrentHashMap<String, String>()
    private val started = AtomicBoolean(false)
    private var allSyncedAt = 0L

    /** Watches every shared playlist you can edit and sends your edits a couple of seconds after you make them. */
    @OptIn(FlowPreview::class)
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            database.sharedPlaylists()
                .map { list -> list.filter { it.remoteRole == Owner || it.remoteRole == Editor }.map { it.id }.toSet() }
                .distinctUntilChanged()
                .collectLatest { ids ->
                    coroutineScope {
                        for (id in ids) launch { database.songMapsFlow(id).drop(1).debounce(2_000).collect { syncLocal(id) } }
                    }
                }
        }
    }

    // checks all shared playlist versions in one request before pulling only the ones that actually changed
    fun syncAllSoon() {
        val now = System.currentTimeMillis()
        val session = socials.session ?: return
        if (now - allSyncedAt < 5 * 60_000) return
        allSyncedAt = now
        scope.launch {
            val local = database.sharedPlaylists().first()
            if (local.isEmpty()) return@launch
            val remoteVersions = (api.myPlaylists(session) as? SocialReply.Ok)?.value?.associate { it.id to it.version }
            for (playlist in local) {
                val remoteId = playlist.remoteId ?: continue
                val remoteVersion = remoteVersions?.get(remoteId)
                val needsPull = remoteVersion == null || remoteVersion > (playlist.remoteVersion ?: 0)
                val hasEdits = (playlist.remoteRole == Owner || playlist.remoteRole == Editor) && pendingOps(playlist.id).isNotEmpty()
                if (needsPull || hasEdits) sync(playlist.id)
            }
        }
    }

    // puts a playlist on mochy's server with its current songs; runs off main thread so room queries never crash
    suspend fun share(playlistId: String): SharedResult = withContext(Dispatchers.IO) {
        if (!OfficialApp.isAllowed(appContext)) return@withContext SharedResult.Refused(OfficialApp.UnofficialCode)
        val session = socials.session ?: return@withContext SharedResult.Refused("signed_out")
        val playlist = database.playlistEntity(playlistId) ?: return@withContext SharedResult.Refused("no_such_playlist")
        if (playlist.remoteId != null) return@withContext SharedResult.Ready(playlistId, playlist.remoteId)
        val rows = database.playlistSongMaps(playlistId, 0)
        val ids = rows.map { newEntryId() }
        val found = rows.map { trackOf(it.songId) }
        val tracks = buildJsonArray {
            found.forEachIndexed { i, track ->
                if (track != null) add(buildJsonObject {
                    put("entryId", ids[i])
                    put("track", api.json.encodeToJsonElement(SharedTrack.serializer(), track))
                })
            }
        }
        when (val reply = api.createPlaylist(session, playlist.name, "unlisted", tracks)) {
            is SocialReply.Ok -> {
                val remote = reply.value
                val pos = remote.tracks.associate { it.entryId to it }
                database.withTransaction {
                    update(link(playlist, remote))
                    rows.forEachIndexed { i, row -> pos[ids[i]]?.let { setRemoteEntry(row.id, it.entryId, it.pos, it.addedBy) } }
                }
                store.write(playlistId, SharedSnapshot(entries = remote.tracks.mapTo(HashSet()) { it.entryId }))
                SharedResult.Ready(playlistId, remote.id)
            }
            is SocialReply.Refused -> SharedResult.Refused(reply.code)
            SocialReply.Offline -> SharedResult.Offline
        }
    }

    // creates an hour-long invite link off the main thread, sharing the playlist first if needed
    suspend fun invite(playlistId: String): SocialReply<InviteReply> = withContext(Dispatchers.IO) {
        val shared = share(playlistId)
        if (shared !is SharedResult.Ready) return@withContext SocialReply.Refused(0, (shared as? SharedResult.Refused)?.code ?: "offline")
        val session = socials.session ?: return@withContext SocialReply.Refused(401, "signed_out")
        val remoteId = shared.remoteId ?: database.playlistEntity(playlistId)?.remoteId ?: return@withContext SocialReply.Refused(404, "no_such_playlist")
        api.invite(session, remoteId)
    }

    // opens a shared playlist link off the main thread: joins with an invite or keeps a synced copy
    suspend fun open(remoteId: String, invite: String?): SharedResult = withContext(Dispatchers.IO) {
        database.playlistByRemoteId(remoteId)?.let { known ->
            if (invite == null || known.remoteRole == Owner || known.remoteRole == Editor) {
                sync(known.id)
                return@withContext SharedResult.Ready(known.id, remoteId)
            }
        }
        val session = socials.session
        val reply = if (invite != null && session != null) api.join(session, remoteId, invite) else api.playlist(session, remoteId)
        val remote = when (reply) {
            is SocialReply.Ok -> reply.value
            is SocialReply.Refused -> return@withContext SharedResult.Refused(reply.code)
            SocialReply.Offline -> return@withContext SharedResult.Offline
        }
        val local = database.playlistByRemoteId(remoteId) ?: PlaylistEntity(name = remote.name, isEditable = remote.role != null).also { database.withTransaction { insert(it) } }
        applyWhole(local, remote)
        SharedResult.Ready(local.id, remoteId)
    }

    // uploads an unshared local playlist if needed and shows it on your social profile in one background step
    fun shareAndPinSoon(playlistId: String, title: String, cover: String?, done: (Boolean) -> Unit) {
        scope.launch {
            val shared = share(playlistId)
            val remoteId = (shared as? SharedResult.Ready)?.remoteId ?: database.playlistEntity(playlistId)?.remoteId
            val ok = remoteId != null && socials.setShared(
                SocialShare("playlist", remoteId, title, null, cover?.takeIf { it.startsWith("https://") }),
                on = true,
            )
            withContext(Dispatchers.Main) { done(ok) }
        }
    }

    // opens a shared playlist in the background and calls back on main so ui taps can jump straight into the app
    fun openSoon(remoteId: String, done: (SharedResult) -> Unit) {
        scope.launch {
            val result = open(remoteId, invite = null)
            withContext(Dispatchers.Main) { done(result) }
        }
    }

    // publishes an unshared local playlist if needed and delivers its mochy.fun link on main so closing the menu doesn't cancel it
    fun shareLinkSoon(playlistId: String, done: (url: String?, errorCode: String?) -> Unit) {
        scope.launch {
            val result = share(playlistId)
            val (url, err) = when (result) {
                is SharedResult.Ready -> {
                    val rid = result.remoteId ?: database.playlistEntity(playlistId)?.remoteId
                    if (rid != null) webUrl(rid) to null else null to "failed"
                }
                is SharedResult.Refused -> null to result.code
                SharedResult.Offline -> null to "offline"
            }
            withContext(Dispatchers.Main) { done(url, err) }
        }
    }

    // shares an online YouTube playlist on mochy's server (reusing any already-linked local copy) and delivers its mochy.fun link on main
    fun shareOnlineLinkSoon(
        title: String,
        browseId: String,
        songs: List<SongItem>,
        done: (url: String?, errorCode: String?) -> Unit,
    ) {
        scope.launch {
            val existing = database.playlistByBrowseId(browseId).first()?.playlist
            if (existing?.remoteId != null) {
                withContext(Dispatchers.Main) { done(webUrl(existing.remoteId), null) }
                return@launch
            }
            if (!OfficialApp.isAllowed(appContext)) {
                withContext(Dispatchers.Main) { done(null, OfficialApp.UnofficialCode) }
                return@launch
            }
            val session = socials.session ?: run {
                withContext(Dispatchers.Main) { done(null, "signed_out") }
                return@launch
            }
            val resolvedSongs = songs.ifEmpty {
                CatalogBackend.playlist(browseId).completed().getOrNull()?.songs.orEmpty()
            }
            val tracks = buildJsonArray {
                resolvedSongs.take(MaxOpsPerPush).forEach { song ->
                    val track = SharedTrack(
                        yt = song.id.takeIf { YouTubeId.matches(it) },
                        title = song.title,
                        artists = song.artists.map { it.name },
                        album = song.album?.name,
                        durationMs = song.duration?.takeIf { it > 0 }?.let { it * 1000L },
                        thumb = song.thumbnail.takeIf { it.startsWith("https://") },
                    )
                    add(buildJsonObject {
                        put("entryId", newEntryId())
                        put("track", api.json.encodeToJsonElement(SharedTrack.serializer(), track))
                    })
                }
            }
            val (url, err) = when (val reply = api.createPlaylist(session, title.ifBlank { "Playlist" }, "unlisted", tracks)) {
                is SocialReply.Ok -> {
                    val remote = reply.value
                    if (existing != null) {
                        database.withTransaction { update(link(existing, remote)) }
                        store.write(existing.id, SharedSnapshot(entries = remote.tracks.mapTo(HashSet()) { it.entryId }))
                    }
                    webUrl(remote.id) to null
                }
                is SocialReply.Refused -> null to reply.code
                SocialReply.Offline -> null to "offline"
            }
            withContext(Dispatchers.Main) { done(url, err) }
        }
    }

    // owners delete the shared copy, collaborators leave it, followers unlink; runs off main thread
    suspend fun stopSharing(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        val playlist = database.playlistEntity(playlistId) ?: return@withContext false
        val remoteId = playlist.remoteId ?: return@withContext true
        val session = socials.session
        val reply = when {
            session == null -> SocialReply.Ok(Unit)
            playlist.remoteRole == Owner -> api.deletePlaylist(session, remoteId)
            playlist.remoteRole == Editor -> api.leave(session, remoteId)
            else -> SocialReply.Ok(Unit)
        }
        if (reply is SocialReply.Offline || (reply is SocialReply.Refused && reply.code == OfficialApp.UnofficialCode)) return@withContext false
        unlink(playlist)
        true
    }

    fun members(playlist: PlaylistEntity): List<SharedMember> =
        playlist.remoteMembers?.let { runCatching { api.json.decodeFromString(MembersSerializer, it) }.getOrNull() }.orEmpty()

    fun syncSoon(playlistId: String) {
        scope.launch { sync(playlistId) }
    }

    // pulls deltas, sends local edits, and applies the server's push reply directly on the io dispatcher
    suspend fun sync(playlistId: String) = withContext(Dispatchers.IO) {
        lockOf(playlistId).withLock {
            runCatching {
                if (!pull(playlistId)) return@runCatching
                push(playlistId)
            }.onFailure { Timber.tag(LogTag).w(it, "syncing shared playlist $playlistId failed") }
        }
        Unit
    }

    // a local edit only needs the network when there's something to send
    private suspend fun syncLocal(playlistId: String) = lockOf(playlistId).withLock {
        runCatching {
            val playlist = database.playlistEntity(playlistId) ?: return@runCatching
            if (playlist.remoteId == null || pendingOps(playlistId).isEmpty()) return@runCatching
            if (!pull(playlistId)) return@runCatching
            push(playlistId)
        }.onFailure { Timber.tag(LogTag).w(it, "sending shared playlist edits failed") }
        Unit
    }

    // false when the playlist isn't shared any more or the server couldn't be reached
    private suspend fun pull(playlistId: String): Boolean {
        val playlist = database.playlistEntity(playlistId) ?: return false
        val remoteId = playlist.remoteId ?: return false
        val since = playlist.remoteVersion ?: 0
        val check = when (val answer = api.changesConditional(socials.session, remoteId, since, etags[playlistId])) {
            is SocialReply.Ok -> answer.value
            is SocialReply.Refused -> {
                // the owner deleted it, or made it private and you're not in it: keep the songs as an ordinary playlist
                if (answer.status == 404) unlink(playlist)
                return false
            }
            SocialReply.Offline -> return false
        }
        pulledAt[playlistId] = System.currentTimeMillis()
        check.etag?.let { etags[playlistId] = it }
        if (check.notModified) return true
        val reply = check.reply ?: return true
        if (reply.reset && reply.playlist != null) {
            applyWhole(playlist, reply.playlist)
            return true
        }
        if (reply.changes.isNotEmpty()) applyChanges(playlist, reply)
        return true
    }

    private suspend fun push(playlistId: String): Boolean {
        val playlist = database.playlistEntity(playlistId) ?: return false
        if (playlist.remoteRole != Owner && playlist.remoteRole != Editor) return false
        val session = socials.session ?: return false
        val ops = pendingOps(playlistId)
        if (ops.isEmpty()) return false
        // new rows get their entry ids before sending, so a dropped connection resends the same adds instead of doubling them
        database.withTransaction { ops.filter { it.kind == SharedOp.Kind.Add }.forEach { op -> op.rowId?.let { setRemoteEntry(it, op.entryId, null, null) } } }
        val batch = ops.take(MaxOpsPerPush)
        val songOf = database.playlistSongMaps(playlistId, 0).associate { it.id to it.songId }
        val tracks = batch.filter { it.kind == SharedOp.Kind.Add }.associate { op -> op.entryId to op.rowId?.let(songOf::get)?.let { trackOf(it) } }
        val body = buildJsonArray {
            for (op in batch) {
                val track = tracks[op.entryId]
                if (op.kind == SharedOp.Kind.Add && track == null) continue
                add(buildJsonObject {
                    put("op", op.kind.wire)
                    put("entryId", op.entryId)
                    when (val at = op.placement) {
                        Placement.Start -> put("after", JsonNull)
                        is Placement.After -> put("after", at.entryId)
                        null -> Unit
                    }
                    if (track != null) put("track", api.json.encodeToJsonElement(SharedTrack.serializer(), track))
                })
            }
        }
        if (body.isEmpty()) return false
        val pushed = api.pushChanges(session, playlist.remoteId!!, body) as? SocialReply.Ok ?: return false
        val reply = pushed.value
        val expectedVersion = (playlist.remoteVersion ?: 0) + 1
        if (reply.version == expectedVersion && reply.changes.isNotEmpty()) {
            applyChanges(playlist, reply)
            etags.remove(playlistId)
        } else if (reply.version > expectedVersion) {
            etags.remove(playlistId)
            pull(playlistId)
        }
        return true
    }

    private suspend fun pendingOps(playlistId: String): List<SharedOp> {
        val rows = database.playlistSongMaps(playlistId, 0).map { LocalRow(it.id, it.remoteEntryId, it.remotePos) }
        return diffOps(rows, store.read(playlistId), ::newEntryId)
    }

    // the server's whole copy replaces what's here, keeping songs added on this phone that haven't been sent yet
    private suspend fun applyWhole(local: PlaylistEntity, remote: SharedPlaylist) {
        val missing = HashSet<String>()
        database.withTransaction {
            val rows = playlistSongMaps(local.id, 0)
            val byEntry = rows.filter { it.remoteEntryId != null }.associateBy { it.remoteEntryId!! }
            val unsent = rows.filter { it.remoteEntryId == null }
            val serverIds = remote.tracks.mapTo(HashSet()) { it.entryId }
            rows.filter { it.remoteEntryId != null && it.remoteEntryId !in serverIds }.forEach { delete(it) }
            var position = 0
            for (entry in remote.tracks) {
                val existing = byEntry[entry.entryId]
                if (existing != null) {
                    update(existing.copy(position = position++, remotePos = entry.pos, addedBy = entry.addedBy))
                    continue
                }
                val songId = ensureSong(entry.track)
                if (songId == null) {
                    missing += entry.entryId
                    continue
                }
                insert(PlaylistSongMap(playlistId = local.id, songId = songId, position = position++, remoteEntryId = entry.entryId, remotePos = entry.pos, addedBy = entry.addedBy))
            }
            unsent.forEach { update(it.copy(position = position++)) }
            update(link(local, remote))
        }
        store.write(local.id, SharedSnapshot(entries = remote.tracks.mapTo(HashSet()) { it.entryId }, missing = missing))
    }

    // others' edits, one step at a time, each placed after the song the server has before it
    private suspend fun applyChanges(local: PlaylistEntity, reply: ChangesReply) {
        var snapshot = store.read(local.id)
        var playlist = local
        database.withTransaction {
            for (change in reply.changes) {
                val entryId = change.entryId
                when (change.op) {
                    "add" -> if (entryId != null && change.pos != null && change.track != null) {
                        snapshot = snapshot.copy(entries = snapshot.entries + entryId)
                        val rows = playlistSongMaps(local.id, 0)
                        val mine = rows.firstOrNull { it.remoteEntryId == entryId }
                        if (mine != null) {
                            setRemoteEntry(mine.id, entryId, change.pos, change.addedBy)
                        } else {
                            val songId = ensureSong(change.track)
                            if (songId == null) {
                                snapshot = snapshot.copy(missing = snapshot.missing + entryId)
                            } else {
                                val at = slotAfter(rows, change.pos)
                                shiftPositionsFrom(local.id, at)
                                insert(PlaylistSongMap(playlistId = local.id, songId = songId, position = at, remoteEntryId = entryId, remotePos = change.pos, addedBy = change.addedBy))
                            }
                        }
                    }
                    "remove" -> if (entryId != null) {
                        snapshot = snapshot.copy(entries = snapshot.entries - entryId, missing = snapshot.missing - entryId)
                        playlistSongMaps(local.id, 0).firstOrNull { it.remoteEntryId == entryId }?.let { row ->
                            delete(row)
                            closePositionGap(local.id, row.position)
                        }
                    }
                    "move" -> if (entryId != null && change.pos != null) {
                        val rows = playlistSongMaps(local.id, 0)
                        val row = rows.firstOrNull { it.remoteEntryId == entryId } ?: continue
                        setRemoteEntry(row.id, entryId, change.pos, null)
                        val others = rows.filter { it.id != row.id }
                        val target = slotAfter(others, change.pos)
                        if (target != row.position) move(local.id, row.position, target)
                    }
                    "positions" -> change.entries?.forEach { pair ->
                        val (id, pos) = pair.getOrNull(0) to pair.getOrNull(1)
                        if (id != null && pos != null) playlistSongMaps(local.id, 0).firstOrNull { it.remoteEntryId == id }?.let { setRemoteEntry(it.id, id, pos, null) }
                    }
                    "meta" -> playlist = playlist.copy(
                        name = change.name ?: playlist.name,
                        thumbnailUrl = change.cover ?: playlist.thumbnailUrl,
                    )
                }
            }
            update(playlist.copy(remoteVersion = reply.version, lastUpdateTime = LocalDateTime.now()))
        }
        store.write(local.id, snapshot)
    }

    // the local position just after the last song the server sorts before [pos]
    private fun slotAfter(rows: List<PlaylistSongMap>, pos: String): Int {
        val before = rows.filter { it.remotePos != null && it.remotePos < pos }.maxByOrNull { it.remotePos!! }
        return if (before == null) 0 else rows.indexOf(before) + 1
    }

    // a song from someone else's playlist goes into the database like any song you'd find in search; one with no youtube id can't be played here yet
    private fun MusicDatabase.ensureSong(track: SharedTrack): String? {
        val id = track.yt ?: return null
        insert(
            MediaMetadata(
                id = id,
                title = track.title,
                artists = track.artists.map { MediaMetadata.Artist(id = null, name = it) },
                duration = ((track.durationMs ?: 0) / 1000).toInt().takeIf { it > 0 } ?: -1,
                thumbnailUrl = track.thumb,
            ),
        )
        return id
    }

    private suspend fun trackOf(songId: String): SharedTrack? {
        val song = database.getSongById(songId) ?: return null
        return SharedTrack(
            yt = songId.takeIf { YouTubeId.matches(it) },
            title = song.song.title,
            artists = song.artists.map { it.name },
            album = song.album?.title ?: song.song.albumName,
            durationMs = song.song.duration.takeIf { it > 0 }?.let { it * 1000L },
            thumb = song.song.thumbnailUrl?.takeIf { it.startsWith("https://") },
        )
    }

    private fun link(playlist: PlaylistEntity, remote: SharedPlaylist) = playlist.copy(
        name = remote.name,
        remoteId = remote.id,
        remoteVersion = remote.version,
        remoteRole = remote.role ?: Follower,
        remoteMembers = api.json.encodeToString(MembersSerializer, remote.members),
        isEditable = remote.role != null,
        lastUpdateTime = LocalDateTime.now(),
    )

    private suspend fun unlink(playlist: PlaylistEntity) {
        database.withTransaction { update(playlist.copy(remoteId = null, remoteVersion = null, remoteRole = null, remoteMembers = null, isEditable = true)) }
        store.forget(playlist.id)
        etags.remove(playlist.id)
    }

    private fun lockOf(playlistId: String) = locks.getOrPut(playlistId) { Mutex() }

    private fun newEntryId(): String {
        val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val random = java.security.SecureRandom()
        return String(CharArray(16) { letters[random.nextInt(letters.length)] })
    }

    companion object {
        const val Owner = "owner"
        const val Editor = "editor"
        const val Follower = "follower"
        private const val MaxOpsPerPush = 200
        private const val LogTag = "SharedPlaylists"
        private val YouTubeId = Regex("^[A-Za-z0-9_-]{11}$")
        private val MembersSerializer = ListSerializer(SharedMember.serializer())

        fun webUrl(remoteId: String) = "${SocialServer.Official}/playlist/$remoteId"
    }
}
