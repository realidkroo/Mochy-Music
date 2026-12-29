// YourMixes.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.module.catalog.MoodAndGenres
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.utils.ListeningGenres
import com.mochyy.mochymusic.utils.isAiMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

/**
 * the moods "Your mixes" is made of. a song's mood is guessed from three things, none of them perfect
 * on their own: whether YouTube Music files it under that mood, its artist's genre, and words in its title.
 */
enum class MixMood(
    val key: String,
    @param:StringRes val titleRes: Int,
    /** the card's tint */
    val color: Long,
    /** words that name this mood's tile in YouTube Music's "Moods & genres", in English, Spanish and a few more */
    val tileWords: List<String>,
    /** how well each genre fits the mood, 0 to 1, matched as a part of the artist's genre name */
    val genres: Map<String, Double>,
    /** words in a song title that lean to this mood */
    val titleWords: List<String>,
) {
    HAPPY(
        "happy", R.string.mix_mood_happy, 0xFFF2B33D,
        listOf("feel good", "buen rollo", "buen humor", "buena onda", "good vibes", "happy", "feliz", "alegr", "bom humor"),
        mapOf(
            "disco" to 1.0, "k-pop" to 0.8, "funk" to 0.8, "ska" to 0.8, "soca" to 0.8, "tropical" to 0.8,
            "samba" to 0.8, "pop" to 0.7, "j-pop" to 0.7, "reggae" to 0.7, "afro" to 0.7, "cumbia" to 0.6,
            "country" to 0.5, "latin" to 0.5, "dance" to 0.5, "mpb" to 0.5,
        ),
        listOf("happy", "feliz", "sunshine", "smile", "sonrisa", "summer", "verano", "alegr", "good day", "buen día", "celebra"),
    ),
    ENERGY(
        "energy", R.string.mix_mood_energy, 0xFFE5533D,
        listOf("energ", "workout", "entrenamiento", "ejercicio", "gym", "fitness", "treino", "sport"),
        mapOf(
            "metal" to 1.0, "punk" to 1.0, "hard rock" to 1.0, "dubstep" to 1.0, "phonk" to 1.0, "hardstyle" to 1.0,
            "techno" to 0.9, "drum" to 0.9, "edm" to 0.9, "grime" to 0.8, "trance" to 0.8, "rock" to 0.75,
            "trap" to 0.7, "dance" to 0.7, "house" to 0.7, "rap" to 0.65, "electronic" to 0.65,
            "hip-hop" to 0.6, "hip hop" to 0.6, "reggaeton" to 0.6, "urbano" to 0.6,
        ),
        listOf("power", "fire", "fuego", "rage", "run", "corre", "fight", "warrior", "guerrer", "wild", "salvaje", "boom"),
    ),
    CHILL(
        "chill", R.string.mix_mood_chill, 0xFF4FA7B8,
        listOf("chill", "relax", "calm", "tranquil", "rilass", "détente"),
        mapOf(
            "lo-fi" to 1.0, "lofi" to 1.0, "ambient" to 1.0, "chill" to 1.0, "downtempo" to 1.0, "new age" to 1.0,
            "easy listening" to 0.9, "trip hop" to 0.9, "bossa" to 0.9, "acoustic" to 0.8, "neo-soul" to 0.8,
            "jazz" to 0.7, "folk" to 0.6, "classical" to 0.6, "soul" to 0.5, "r&b" to 0.5,
            "singer/songwriter" to 0.5, "indie" to 0.35,
        ),
        listOf("acoustic", "acústic", "lofi", "lo-fi", "chill", "unplugged", "piano", "relax", "calma", "slow", "lento", "sunset", "atardecer"),
    ),
    MELANCHOLY(
        "melancholy", R.string.mix_mood_melancholy, 0xFF5B6BC9,
        listOf("sad", "trist", "melanc", "heartbreak", "desamor"),
        mapOf(
            "emo" to 1.0, "slowcore" to 1.0, "sad" to 1.0, "blues" to 0.8, "ballad" to 0.8, "balada" to 0.8,
            "singer/songwriter" to 0.7, "shoegaze" to 0.7, "bolero" to 0.6, "dream pop" to 0.6, "indie" to 0.55,
            "alternative" to 0.55, "grunge" to 0.55, "folk" to 0.5, "soundtrack" to 0.5, "classical" to 0.45,
        ),
        listOf(
            "sad", "triste", "alone", "lonely", "soledad", "lágrima", "llorar", "llora", "cry", "goodbye", "adiós",
            "miss you", "extraño", "echo de menos", "dolor", "broken", "roto", "rota", "olvid", "lost", "perdí",
        ),
    ),
    PARTY(
        "party", R.string.mix_mood_party, 0xFFD94FA0,
        listOf("party", "fiesta", "festa", "fête"),
        mapOf(
            "reggaeton" to 1.0, "dembow" to 1.0, "dancehall" to 1.0, "merengue" to 1.0, "guaracha" to 1.0,
            "moombahton" to 1.0, "baile funk" to 1.0, "urbano" to 0.9, "dance" to 0.9, "cumbia" to 0.9,
            "edm" to 0.85, "salsa" to 0.85, "afrobeats" to 0.85, "house" to 0.8, "disco" to 0.8, "afro" to 0.7,
            "latin" to 0.65, "trap" to 0.6, "bachata" to 0.6, "electronic" to 0.55, "hip-hop" to 0.5, "funk" to 0.5,
        ),
        listOf("party", "fiesta", "perreo", "perrea", "baila", "bailar", "dance", "club", "discoteca", "noche", "tonight", "remix"),
    ),
    ROMANTIC(
        "romantic", R.string.mix_mood_romantic, 0xFFC9485B,
        listOf("romance", "romant", "love", "amor"),
        mapOf(
            "bolero" to 1.0, "bachata" to 1.0, "romant" to 1.0, "r&b" to 0.9, "kizomba" to 0.9, "ballad" to 0.8,
            "balada" to 0.8, "neo-soul" to 0.8, "soul" to 0.75, "bossa" to 0.6, "latin pop" to 0.55, "jazz" to 0.45,
            "pop" to 0.3,
        ),
        listOf("love", "amor", "corazón", "heart", "kiss", "beso", "te quiero", "te amo", "contigo", "mi vida", "darling", "querer"),
    ),
    ;

    fun genreFit(genre: String?): Double {
        val g = genre?.lowercase(Locale.ROOT) ?: return 0.0
        return genres.entries.filter { g.contains(it.key) }.maxOfOrNull { it.value } ?: 0.0
    }

    fun titleFit(title: String): Double {
        val t = title.lowercase(Locale.ROOT)
        return if (titleWords.any { t.contains(it) }) 1.0 else 0.0
    }

    /** a sad title pulls a song away from the happy and party mixes, an upbeat one away from the sad mix */
    val opposite: MixMood?
        get() = when (this) {
            HAPPY, PARTY -> MELANCHOLY
            MELANCHOLY -> HAPPY
            ENERGY -> CHILL
            CHILL -> ENERGY
            ROMANTIC -> null
        }
}

/** how long a set of mixes stays before Home makes new ones */
internal const val YOUR_MIXES_MAX_AGE_MS = 6 * 60 * 60 * 1000L

/** how often a mix kept as a weekly playlist gets new songs */
internal const val LIVE_MIX_EVERY_MS = 7 * 24 * 60 * 60 * 1000L

/** one of the "Your mixes" cards on Home */
data class HomeMix(
    val id: String,
    /** the mood of a mood mix; null for a mix of one of your styles or artists */
    val mood: MixMood?,
    /** the genre or artist a style mix is named after */
    val styleName: String? = null,
    /** the card's tint */
    val color: Long,
    /** the main artists, shown under the title */
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<MediaMetadata>,
)

/** the mixes of one build: the six mood ones and the ones grown from your styles and artists */
class BuiltMixes(val moods: List<HomeMix>, val styles: List<HomeMix>)

/** a mix kept in the library that gets the mix's newest songs every week */
data class LiveMix(val playlistId: String, val refreshedAt: Long)

/**
 * builds Home's six mood mixes (happy, energy, chill, melancholy, party, romantic) out of Mochy's own
 * library, no service sign-in needed. every song you have gets a weight: liked songs weigh the most,
 * then your library, then what you played lately, the playlists you played lately, and the artists and
 * genres you've been listening to. songs from artists you no longer play are left out, and anything you
 * skip or marked "not interested" never comes in. each mix is mostly your own songs with similar ones
 * from the catalog's radio and its mood playlists mixed in, and only two songs per artist.
 */
class YourMixesBuilder(
    private val context: Context,
    private val database: MusicDatabase,
) {
    private val gate = Semaphore(4)
    private val prefs = context.getSharedPreferences("your_mixes", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val cacheFile = File(context.filesDir, "your_mixes_v2.json")

    /** one song from your library and how much it counts */
    private class Candidate(
        val song: Song,
        var weight: Double,
        val mainArtist: String,
        var genre: String? = null,
        var stale: Boolean = false,
        /** how much you've played this song and its artist lately, 0 when not at all */
        var recent: Double = 0.0,
    )

    private class MoodPool(val songs: List<SongItem>, val ids: Set<String>, val artists: Map<String, Int>)

    // ---- cache -----------------------------------------------------------------------------------

    /** the last mixes built, so Home shows them at once on the next launch; null when there are none */
    suspend fun cached(): CachedMixes? = withContext(Dispatchers.IO) {
        runCatching {
            if (!cacheFile.exists()) return@runCatching null
            val saved = json.decodeFromString<SavedMixes>(cacheFile.readText())
            CachedMixes(saved.builtAt, BuiltMixes(saved.mixes.mapNotNull { it.toHomeMix() }, saved.styles.mapNotNull { it.toHomeMix() }))
        }.getOrNull()
    }

    private fun save(built: BuiltMixes) {
        runCatching {
            val saved = SavedMixes(System.currentTimeMillis(), built.moods.map { SavedMix.of(it) }, built.styles.map { SavedMix.of(it) })
            cacheFile.writeText(json.encodeToString(saved))
        }
    }

    class CachedMixes(val builtAt: Long, val mixes: BuiltMixes)

    // ---- mixes saved to the library ----------------------------------------------------------------

    /** the same songs in the same mix make the same mix, whenever it was built */
    fun savedKey(mix: HomeMix): String = "${mix.id}:${mix.songs.joinToString(",") { it.id }.hashCode()}"

    /** mixes saved before, as their key and the playlist they were saved as */
    fun savedMixes(): Map<String, String> =
        prefs.getStringSet(SAVED_KEY, emptySet()).orEmpty()
            .mapNotNull { entry -> entry.split('|', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap()

    fun rememberSaved(saved: Map<String, String>) {
        // only the latest few, a mix from weeks ago is never on screen again
        val kept = saved.entries.toList().takeLast(MAX_SAVED_REMEMBERED)
        prefs.edit { putStringSet(SAVED_KEY, kept.mapTo(HashSet()) { "${it.key}|${it.value}" }) }
    }

    /** the mixes kept as weekly playlists, by mix id */
    fun liveMixes(): Map<String, LiveMix> =
        prefs.getStringSet(LIVE_KEY, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val parts = entry.split('|')
                if (parts.size != 3) return@mapNotNull null
                parts[0] to LiveMix(parts[1], parts[2].toLongOrNull() ?: 0L)
            }
            .toMap()

    fun rememberLive(live: Map<String, LiveMix>) {
        prefs.edit { putStringSet(LIVE_KEY, live.entries.mapTo(HashSet()) { "${it.key}|${it.value.playlistId}|${it.value.refreshedAt}" }) }
    }

    // ---- build -----------------------------------------------------------------------------------

    suspend fun build(profile: TasteProfile, hideExplicit: Boolean, hideAi: Boolean): BuiltMixes = withContext(Dispatchers.IO) {
        val candidates = tasteCandidates(profile, hideExplicit, hideAi)
        if (candidates.isEmpty()) return@withContext BuiltMixes(emptyList(), emptyList())

        lookUpGenres(candidates)
        addGenreAffinity(candidates)

        val pools = if (CatalogBackend.isAvailable.value) moodPools(hideExplicit) else emptyMap()
        val artistGenres = candidates.values
            .filter { it.genre != null }
            .associate { it.mainArtist.normalized() to it.genre!! }

        val fits = candidates.values.associateWith { c -> MixMood.entries.associateWith { mood -> ownFit(c, mood, pools[mood]) } }
        val eligible = MixMood.entries.associateWith { mood ->
            candidates.values.filter { c -> !c.stale && (fits[c]?.get(mood) ?: 0.0) >= MIN_FIT }
        }

        // the moods with the fewest songs of yours pick first, so a rare mood isn't left with nothing
        val used = HashSet<String>()
        val built = mutableMapOf<MixMood, HomeMix>()
        for (mood in MixMood.entries.sortedBy { eligible[it]?.size ?: 0 }) {
            val own = pickOwn(mood, eligible[mood].orEmpty(), fits, used)
            val similar = similarSongs(mood, own, pools[mood], artistGenres, candidates, profile, hideExplicit, hideAi, used)
            val songs = arrange(own, similar)
            if (songs.size < MIN_SONGS) continue
            songs.forEach { used += it.id }
            built[mood] = HomeMix(
                id = "your_mix_${mood.key}",
                mood = mood,
                color = mood.color,
                subtitle = topArtists(songs),
                thumbnailUrl = own.firstOrNull()?.thumbnailUrl ?: songs.first().thumbnailUrl,
                songs = songs,
            )
        }
        // always in the same order on screen, whatever order they were built in
        val moods = MixMood.entries.mapNotNull { built[it] }
        val styles = styleMixes(candidates, artistGenres, profile, hideExplicit, hideAi)
        val result = BuiltMixes(moods, styles)
        if (moods.isNotEmpty() || styles.isNotEmpty()) save(result)
        result
    }

    private fun topArtists(songs: List<MediaMetadata>): String =
        songs.flatMap { it.artists.take(1) }.map { it.name }
            .filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .take(3)
            .joinToString(", ") { it.key }

    // ---- your styles and artists -----------------------------------------------------------------

    private class StyleGroup(val name: String, val genreKey: String?, val members: List<Candidate>)

    /**
     * a few mixes the way "daily mixes" work: the genres you have the most of, three artists at least
     * each, or when genres aren't known yet, your top artists. each is your songs of that style with
     * songs from their radio that share the style, two per artist (four for an artist's own mix)
     */
    private suspend fun styleMixes(
        candidates: Map<String, Candidate>,
        artistGenres: Map<String, String>,
        profile: TasteProfile,
        hideExplicit: Boolean,
        hideAi: Boolean,
    ): List<HomeMix> {
        val fresh = candidates.values.filter { !it.stale && it.mainArtist.isNotBlank() }
        val groups = fresh.filter { it.genre != null }
            .groupBy { it.genre!!.normalized() }
            .filter { (_, list) -> list.size >= STYLE_MIN_OWN && list.map { it.mainArtist.normalized() }.distinct().size >= 3 }
            .map { (key, list) -> StyleGroup(list.first().genre!!.trim().replaceFirstChar { it.titlecase(Locale.ROOT) }, key, list) }
            .sortedByDescending { group -> group.members.sumOf { it.weight } }
            .take(STYLE_MIXES)
            .toMutableList()
        if (groups.size < STYLE_MIXES) {
            val taken = groups.flatMap { group -> group.members.map { it.mainArtist.normalized() } }.toSet()
            fresh.groupBy { it.mainArtist.normalized() }
                .filter { (artist, list) -> artist !in taken && list.size >= 2 }
                .entries.sortedByDescending { entry -> entry.value.sumOf { it.weight } }
                .take(STYLE_MIXES - groups.size)
                .forEach { (_, list) -> groups += StyleGroup(list.first().mainArtist.trim(), null, list) }
        }

        val yourArtists = HashMap<String, Double>()
        candidates.values.forEach { yourArtists.merge(it.mainArtist.normalized(), it.weight, Double::plus) }
        val maxArtist = yourArtists.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0

        val used = HashSet<String>()
        return groups.mapIndexedNotNull { index, group ->
            val singleArtist = group.genreKey == null
            val anchorCap = if (singleArtist) ARTIST_MIX_OWN else MAX_PER_ARTIST
            val perArtist = HashMap<String, Int>()
            val own = group.members
                .filter { it.song.id !in used }
                .map { it to it.weight * (0.85 + Random.nextDouble() * 0.3) }
                .sortedByDescending { it.second }
                .map { it.first }
                .filter { c -> (perArtist.merge(c.mainArtist.normalized(), 1, Int::plus) ?: 1) <= anchorCap }
                .take(if (singleArtist) ARTIST_MIX_OWN else OWN_TARGET)
                .map { it.song.toMediaMetadata() }
            if (own.isEmpty()) return@mapIndexedNotNull null
            // from here on only the songs that made it in count toward each artist's share
            perArtist.clear()
            own.forEach { song -> song.artists.firstOrNull()?.name?.normalized()?.let { perArtist.merge(it, 1, Int::plus) } }

            val radio = radioOf(own)
            val ownIds = own.mapTo(HashSet()) { it.id }
            val similar = interleave(radio)
                .asSequence()
                .distinctBy { it.id }
                .filter { s -> s.id !in ownIds && s.id !in used && s.id !in candidates && songAllowed(s, profile, hideExplicit, hideAi) }
                .map { s ->
                    val artist = s.artists.firstOrNull()?.name?.normalized().orEmpty()
                    var fit = 0.4 + 0.5 * (yourArtists[artist] ?: 0.0) / maxArtist
                    if (group.genreKey != null) {
                        val genre = artistGenres[artist]?.normalized()
                        if (genre == group.genreKey) fit += 0.6 else if (genre != null) fit -= 0.4
                    }
                    if (s.id !in profile.heard) fit += 0.2
                    s to fit
                }
                .filter { it.second >= MIN_STYLE_FIT }
                .sortedByDescending { it.second }
                .map { it.first }
                .filter { s ->
                    val artist = s.artists.firstOrNull()?.name?.normalized() ?: return@filter true
                    (perArtist.merge(artist, 1, Int::plus) ?: 1) <= MAX_PER_ARTIST
                }
                .take((MIX_LENGTH - own.size).coerceAtLeast(SIMILAR_MIN))
                .map { it.toMediaMetadata() }
                .toList()

            val songs = arrange(own, similar)
            if (songs.size < MIN_SONGS) return@mapIndexedNotNull null
            songs.forEach { used += it.id }
            HomeMix(
                id = "style_mix_${group.genreKey ?: "artist_" + group.name.normalized()}",
                mood = null,
                styleName = group.name,
                color = STYLE_COLORS[index % STYLE_COLORS.size],
                subtitle = topArtists(songs),
                thumbnailUrl = own.first().thumbnailUrl ?: songs.first().thumbnailUrl,
                songs = songs,
            )
        }
    }

    /** the catalog radio of a mix's first few songs that are on YouTube */
    private suspend fun radioOf(own: List<MediaMetadata>): List<List<SongItem>> = coroutineScope {
        if (!CatalogBackend.isAvailable.value) return@coroutineScope emptyList()
        own.filter { it.localUri == null && !it.id.startsWith("svc:") }.take(RADIO_SEEDS).map { seed ->
            async(Dispatchers.IO) {
                gate.withPermit { CatalogBackend.next(YouTubeQueue.radioWatchEndpoint(seed.id)).getOrNull()?.items.orEmpty() }
            }
        }.awaitAll()
    }

    private fun songAllowed(s: SongItem, profile: TasteProfile, hideExplicit: Boolean, hideAi: Boolean): Boolean =
        !s.isVideoSong && !(hideExplicit && s.explicit) && !(hideAi && s.isAiMusic()) &&
            s.id !in profile.avoidSongs && s.artists.none { it.name.normalized() in profile.avoidArtists }

    // ---- what you like and listen to ---------------------------------------------------------------

    private suspend fun tasteCandidates(profile: TasteProfile, hideExplicit: Boolean, hideAi: Boolean): Map<String, Candidate> {
        val now = System.currentTimeMillis()
        val liked = runCatching { database.recentLikedSongs(MAX_LIKED) }.getOrDefault(emptyList())
        val library = runCatching { database.songsByCreateDateAsc().first().takeLast(MAX_LIBRARY) }.getOrDefault(emptyList())
        val events = runCatching { database.eventsSince(now - DAY_MS * LISTEN_DAYS) }.getOrDefault(emptyList())
        val playlists = runCatching { database.recentlyPlayedPlaylists(RECENT_PLAYLISTS).first() }.getOrDefault(emptyList())
        val playlistSongs = playlists.mapIndexed { rank, playlist ->
            val songs = runCatching { database.playlistSongs(playlist.id).first().map { it.song } }.getOrDefault(emptyList())
            // the playlist you played last counts the most
            songs.take(PLAYLIST_SONGS) to (1.0 - rank * 0.1).coerceAtLeast(0.3)
        }

        // how much you've played each artist lately, newer plays counting more
        val artistPlays = HashMap<String, Double>()
        val songPlays = HashMap<String, Double>()
        val played = HashMap<String, Song>()
        events.forEach { e ->
            val ageDays = (now - e.event.timestamp.toEpochMs()) / DAY_MS.toDouble()
            val w = exp(-ageDays.coerceAtLeast(0.0) / 21.0)
            songPlays.merge(e.song.id, w, Double::plus)
            played[e.song.id] = e.song
            e.song.artists.forEach { artistPlays.merge(it.name.normalized(), w, Double::plus) }
        }
        val maxArtist = artistPlays.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0

        val out = LinkedHashMap<String, Candidate>()
        fun add(song: Song, weight: Double) {
            if (!usable(song, profile, hideExplicit, hideAi)) return
            out.getOrPut(song.id) { Candidate(song, 0.0, song.artists.firstOrNull()?.name.orEmpty()) }.weight += weight
        }

        liked.forEach { song ->
            val ageDays = song.song.likedDate?.let { (now - it.toEpochMs()) / DAY_MS.toDouble() }
            add(song, LIKED_WEIGHT + (ageDays?.let { exp(-it / 120.0) } ?: 0.0))
        }
        library.forEach { add(it, LIBRARY_WEIGHT) }
        playlistSongs.forEach { (songs, w) -> songs.forEach { add(it, PLAYLIST_WEIGHT * w) } }
        played.values.forEach { add(it, 0.0) }

        out.values.forEach { c ->
            c.weight += min(2.0, (songPlays[c.song.id] ?: 0.0) * 0.7)
            val artistAffinity = (artistPlays[c.mainArtist.normalized()] ?: 0.0) / maxArtist
            c.weight += ARTIST_WEIGHT * artistAffinity
            c.recent = (songPlays[c.song.id] ?: 0.0) + artistAffinity

            // what you don't listen to any more: an artist you haven't played in three months, liked or saved long ago
            val heardLately = (songPlays[c.song.id] ?: 0.0) > 0.0 || artistAffinity > 0.0
            val likedAgeDays = c.song.song.likedDate?.let { (now - it.toEpochMs()) / DAY_MS.toDouble() }
            val savedAgeDays = c.song.song.inLibrary?.let { (now - it.toEpochMs()) / DAY_MS.toDouble() }
            val oldLike = c.song.song.liked && (likedAgeDays ?: Double.MAX_VALUE) > STALE_LIKE_DAYS
            val oldSave = !c.song.song.liked && (savedAgeDays ?: Double.MAX_VALUE) > STALE_SAVE_DAYS
            c.stale = !heardLately && (oldLike || oldSave)
        }
        // a small library, or one imported all at once with no plays yet, keeps everything rather than ending up empty
        if (out.values.count { !it.stale } < MIN_FRESH_SONGS) out.values.forEach { c ->
            if (c.stale) {
                c.stale = false
                c.weight *= 0.4
            }
        }
        return out
    }

    private fun usable(song: Song, profile: TasteProfile, hideExplicit: Boolean, hideAi: Boolean): Boolean =
        !song.song.isVideo &&
            !(hideExplicit && song.song.explicit) &&
            !(hideAi && song.isAiMusic()) &&
            song.id !in profile.avoidSongs &&
            song.artists.none { it.name.normalized() in profile.avoidArtists }

    // ---- genres ----------------------------------------------------------------------------------

    /** a song's genre from the file when it has one, else its artist's, kept between launches */
    private suspend fun lookUpGenres(candidates: Map<String, Candidate>) = coroutineScope {
        candidates.values.forEach { c -> c.genre = c.song.song.genre?.takeIf { it.isNotBlank() } }
        val byArtist = candidates.values
            .filter { it.genre == null && it.mainArtist.isNotBlank() }
            .groupBy { it.mainArtist.normalized() }
        val ranked = byArtist.entries.sortedByDescending { (_, list) -> list.sumOf { it.weight } }

        val now = System.currentTimeMillis()
        val toFetch = mutableListOf<String>()
        ranked.forEach { (key, list) ->
            val known = prefs.getString(GENRE_PREFIX + key, null)
            if (known != null) {
                list.forEach { it.genre = known }
            } else if (now - prefs.getLong(MISS_PREFIX + key, 0L) > DAY_MS * 7 && toFetch.size < MAX_GENRE_LOOKUPS) {
                toFetch += key
            }
        }
        val found = toFetch.map { key ->
            async(Dispatchers.IO) {
                val name = byArtist[key]?.firstOrNull()?.mainArtist ?: return@async key to null
                key to gate.withPermit {
                    withTimeoutOrNull(GENRE_TIMEOUT_MS) { runCatching { ListeningGenres.artistGenre(name) }.getOrNull() }
                }?.trim()?.takeIf { it.isNotEmpty() }
            }
        }.awaitAll()
        prefs.edit {
            found.forEach { (key, genre) ->
                if (genre != null) {
                    putString(GENRE_PREFIX + key, genre)
                    byArtist[key]?.forEach { it.genre = genre }
                } else {
                    putLong(MISS_PREFIX + key, now)
                }
            }
        }
    }

    /** the genres you've been playing lately weigh their songs up; what's liked but not played counts a little too */
    private fun addGenreAffinity(candidates: Map<String, Candidate>) {
        val byGenre = HashMap<String, Double>()
        candidates.values.forEach { c -> c.genre?.let { byGenre.merge(it.normalized(), c.recent + 0.1 * c.weight, Double::plus) } }
        val max = byGenre.values.maxOrNull()?.takeIf { it > 0 } ?: return
        candidates.values.forEach { c -> c.genre?.let { c.weight += GENRE_WEIGHT * (byGenre[it.normalized()] ?: 0.0) / max } }
    }

    // ---- moods -----------------------------------------------------------------------------------

    /** YouTube Music's own playlists for each mood, read once per build */
    private suspend fun moodPools(hideExplicit: Boolean): Map<MixMood, MoodPool> = coroutineScope {
        val tiles = CatalogBackend.moodAndGenres().getOrNull().orEmpty().flatMap(MoodAndGenres::items)
        if (tiles.isEmpty()) return@coroutineScope emptyMap()
        MixMood.entries.mapNotNull { mood ->
            val tile = tiles.firstOrNull { item -> mood.tileWords.any { item.title.lowercase(Locale.ROOT).contains(it) } }
                ?: return@mapNotNull null
            async(Dispatchers.IO) {
                val page = gate.withPermit {
                    CatalogBackend.browse(tile.endpoint.browseId, tile.endpoint.params).getOrNull()
                } ?: return@async null
                val items = page.items.flatMap { it.items }
                val direct = items.filterIsInstance<SongItem>()
                val fromPlaylists = items.filterIsInstance<PlaylistItem>().take(POOL_PLAYLISTS).map { playlist ->
                    async(Dispatchers.IO) {
                        gate.withPermit { CatalogBackend.playlist(playlist.id).getOrNull()?.songs.orEmpty().take(POOL_SONGS_PER_PLAYLIST) }
                    }
                }.awaitAll().flatten()
                val songs = (direct + fromPlaylists)
                    .filter { !it.isVideoSong && !(hideExplicit && it.explicit) }
                    .distinctBy { it.id }
                if (songs.isEmpty()) return@async null
                val artists = HashMap<String, Int>()
                songs.forEach { s -> s.artists.forEach { artists.merge(it.name.normalized(), 1, Int::plus) } }
                mood to MoodPool(songs, songs.mapTo(HashSet()) { it.id }, artists)
            }
        }.awaitAll().filterNotNull().toMap()
    }

    /** how well one of your songs fits a mood, roughly 0 to 2 */
    private fun ownFit(c: Candidate, mood: MixMood, pool: MoodPool?): Double {
        val title = c.song.title
        var fit = GENRE_FIT * mood.genreFit(c.genre) + TITLE_FIT * mood.titleFit(title)
        if (pool != null) {
            if (c.song.id in pool.ids) fit += POOL_FIT
            fit += ARTIST_POOL_FIT * min(1.0, (pool.artists[c.mainArtist.normalized()] ?: 0) / 2.0)
        }
        mood.opposite?.let { fit -= 0.3 * it.titleFit(title) }
        return fit
    }

    /** your songs for one mood: the heaviest ones that fit it best, two per artist at most */
    private fun pickOwn(
        mood: MixMood,
        eligible: List<Candidate>,
        fits: Map<Candidate, Map<MixMood, Double>>,
        used: Set<String>,
    ): List<MediaMetadata> {
        val perArtist = HashMap<String, Int>()
        return eligible
            .filter { it.song.id !in used }
            .map { c ->
                val all = fits[c].orEmpty()
                val fit = all[mood] ?: 0.0
                val best = all.values.maxOrNull()?.takeIf { it > 0 } ?: fit
                // a song that fits another mood better leans to that one
                c to c.weight * fit * (fit / best)
            }
            .sortedByDescending { it.second }
            .take(OWN_TARGET * 3)
            // a little shuffle among the strongest so the mixes aren't the same every day
            .map { (c, score) -> c to score * (0.85 + Random.nextDouble() * 0.3) }
            .sortedByDescending { it.second }
            .map { it.first }
            .filter { c ->
                val count = perArtist.merge(c.mainArtist.normalized(), 1, Int::plus) ?: 1
                count <= MAX_PER_ARTIST
            }
            .take(OWN_TARGET)
            .map { it.song.toMediaMetadata() }
    }

    /** songs you may not have: the radio of the mix's own songs and the mood's playlists, kept close to your taste */
    private suspend fun similarSongs(
        mood: MixMood,
        own: List<MediaMetadata>,
        pool: MoodPool?,
        artistGenres: Map<String, String>,
        candidates: Map<String, Candidate>,
        profile: TasteProfile,
        hideExplicit: Boolean,
        hideAi: Boolean,
        used: Set<String>,
    ): List<MediaMetadata> = coroutineScope {
        if (!CatalogBackend.isAvailable.value) return@coroutineScope emptyList()
        val radio = radioOf(own)
        val radioIds = radio.flatten().mapTo(HashSet()) { it.id }

        val yourArtists = HashMap<String, Double>()
        candidates.values.forEach { yourArtists.merge(it.mainArtist.normalized(), it.weight, Double::plus) }
        val maxArtist = yourArtists.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val ownIds = own.mapTo(HashSet()) { it.id }

        val scored = (interleave(radio) + pool?.songs.orEmpty().shuffled())
            .asSequence()
            .distinctBy { it.id }
            .filter { s ->
                s.id !in ownIds && s.id !in used && s.id !in candidates && songAllowed(s, profile, hideExplicit, hideAi)
            }
            .map { s ->
                val artist = s.artists.firstOrNull()?.name?.normalized().orEmpty()
                var fit = 0.0
                if (pool != null && s.id in pool.ids) fit += POOL_FIT
                if (s.id in radioIds) fit += 0.3
                fit += GENRE_FIT * mood.genreFit(artistGenres[artist])
                fit += TITLE_FIT * mood.titleFit(s.title)
                if (pool != null) fit += ARTIST_POOL_FIT * min(1.0, (pool.artists[artist] ?: 0) / 2.0)
                mood.opposite?.let { fit -= 0.3 * it.titleFit(s.title) }
                // close to what you listen to, and mostly songs you haven't played yet
                fit += 0.5 * (yourArtists[artist] ?: 0.0) / maxArtist
                if (s.id !in profile.heard) fit += 0.2
                s to fit
            }
            .filter { it.second >= MIN_SIMILAR_FIT }
            .sortedByDescending { it.second }
            .toList()

        // a mood you have few songs for leans more on the catalog so it still makes a mix
        val target = (MIX_LENGTH - own.size).coerceIn(SIMILAR_MIN, MIX_LENGTH)
        val perArtist = HashMap<String, Int>()
        own.forEach { m -> m.artists.firstOrNull()?.name?.normalized()?.let { perArtist.merge(it, 1, Int::plus) } }
        scored.map { it.first }
            .filter { s ->
                val artist = s.artists.firstOrNull()?.name?.normalized() ?: return@filter true
                val count = perArtist.merge(artist, 1, Int::plus) ?: 1
                count <= MAX_PER_ARTIST
            }
            .take(target)
            .map { it.toMediaMetadata() }
    }

    /**
     * two of your songs, then a similar one, so your songs weigh more but the mix still brings something
     * new; then moved around so the same artist doesn't play twice in a row when that can be helped
     */
    private fun arrange(own: List<MediaMetadata>, similar: List<MediaMetadata>): List<MediaMetadata> {
        val a = ArrayDeque(own)
        val b = ArrayDeque(similar)
        val merged = buildList {
            while (a.isNotEmpty() || b.isNotEmpty()) {
                repeat(2) { a.removeFirstOrNull()?.let(::add) }
                b.removeFirstOrNull()?.let(::add)
            }
        }.distinctBy { it.id }.take(MIX_LENGTH)

        val pending = merged.toMutableList()
        val out = mutableListOf<MediaMetadata>()
        while (pending.isNotEmpty()) {
            val last = out.lastOrNull()?.artists?.firstOrNull()?.name?.normalized()
            val next = pending.indexOfFirst { it.artists.firstOrNull()?.name?.normalized() != last }
            out += pending.removeAt(if (next >= 0) next else 0)
        }
        return out
    }

    /** takes from each radio in turn so no single song's radio fills the mix */
    private fun interleave(lists: List<List<SongItem>>): List<SongItem> = buildList {
        val max = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until max) lists.forEach { list -> list.getOrNull(i)?.let(::add) }
    }

    private fun String.normalized(): String = trim().lowercase(Locale.ROOT)

    private fun LocalDateTime.toEpochMs(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    // ---- saved form ------------------------------------------------------------------------------

    @Serializable
    private data class SavedMixes(val builtAt: Long, val mixes: List<SavedMix>, val styles: List<SavedMix> = emptyList())

    @Serializable
    private data class SavedArtist(val id: String? = null, val name: String)

    @Serializable
    private data class SavedSong(
        val id: String,
        val title: String,
        val artists: List<SavedArtist>,
        val duration: Int = -1,
        val thumbnailUrl: String? = null,
        val albumId: String? = null,
        val albumTitle: String? = null,
        val explicit: Boolean = false,
        val musicVideoType: String? = null,
        val localUri: String? = null,
    ) {
        fun toMediaMetadata() = MediaMetadata(
            id = id,
            title = title,
            artists = artists.map { MediaMetadata.Artist(it.id, it.name) },
            duration = duration,
            thumbnailUrl = thumbnailUrl,
            album = albumId?.let { MediaMetadata.Album(it, albumTitle.orEmpty()) },
            explicit = explicit,
            musicVideoType = musicVideoType,
            localUri = localUri,
        )

        companion object {
            fun of(m: MediaMetadata) = SavedSong(
                id = m.id,
                title = m.title,
                artists = m.artists.map { SavedArtist(it.id, it.name) },
                duration = m.duration,
                thumbnailUrl = m.thumbnailUrl,
                albumId = m.album?.id,
                albumTitle = m.album?.title,
                explicit = m.explicit,
                musicVideoType = m.musicVideoType,
                localUri = m.localUri,
            )
        }
    }

    @Serializable
    private data class SavedMix(
        val id: String,
        val mood: String? = null,
        val style: String? = null,
        val color: Long? = null,
        val subtitle: String,
        val thumbnailUrl: String? = null,
        val songs: List<SavedSong>,
    ) {
        fun toHomeMix(): HomeMix? {
            val mood = MixMood.entries.firstOrNull { it.key == mood }
            if (mood == null && style == null) return null
            return HomeMix(
                id = id,
                mood = mood,
                styleName = style,
                color = color ?: mood?.color ?: STYLE_COLORS.first(),
                subtitle = subtitle,
                thumbnailUrl = thumbnailUrl,
                songs = songs.map { it.toMediaMetadata() },
            )
        }

        companion object {
            fun of(mix: HomeMix) = SavedMix(
                id = mix.id,
                mood = mix.mood?.key,
                style = mix.styleName,
                color = mix.color,
                subtitle = mix.subtitle,
                thumbnailUrl = mix.thumbnailUrl,
                songs = mix.songs.map(SavedSong::of),
            )
        }
    }

    private companion object {
        // how much each thing you do counts towards a song's weight
        const val LIKED_WEIGHT = 3.0
        const val LIBRARY_WEIGHT = 1.2
        const val PLAYLIST_WEIGHT = 0.8
        const val ARTIST_WEIGHT = 1.5
        const val GENRE_WEIGHT = 1.0

        // how a mood is told apart
        const val GENRE_FIT = 0.5
        const val TITLE_FIT = 0.25
        const val POOL_FIT = 0.8
        const val ARTIST_POOL_FIT = 0.35
        const val MIN_FIT = 0.3
        const val MIN_SIMILAR_FIT = 0.45

        // the size of the mixes
        const val MIX_LENGTH = 25
        const val OWN_TARGET = 16
        const val SIMILAR_MIN = 8
        const val MIN_SONGS = 10
        const val MAX_PER_ARTIST = 2
        const val RADIO_SEEDS = 3
        const val POOL_PLAYLISTS = 2
        const val POOL_SONGS_PER_PLAYLIST = 80

        // how far back to look
        const val MAX_LIKED = 1500
        const val MAX_LIBRARY = 1500
        const val RECENT_PLAYLISTS = 8
        const val PLAYLIST_SONGS = 200
        const val LISTEN_DAYS = 90L
        const val STALE_LIKE_DAYS = 540.0
        const val STALE_SAVE_DAYS = 365.0
        const val MIN_FRESH_SONGS = 80

        const val MAX_GENRE_LOOKUPS = 60
        const val GENRE_TIMEOUT_MS = 6_000L
        const val GENRE_PREFIX = "genre_"
        const val MISS_PREFIX = "genre_miss_"
        const val DAY_MS = 86_400_000L
        const val SAVED_KEY = "saved_mixes"
        const val LIVE_KEY = "live_mixes"

        // the style and artist mixes
        const val STYLE_MIXES = 4
        const val STYLE_MIN_OWN = 8
        const val ARTIST_MIX_OWN = 4
        const val MIN_STYLE_FIT = 0.4
        val STYLE_COLORS = listOf(0xFF7A5AF8, 0xFF2E9E6E, 0xFFE07A2F, 0xFF3D7BD9)
        const val MAX_SAVED_REMEMBERED = 60
    }
}
