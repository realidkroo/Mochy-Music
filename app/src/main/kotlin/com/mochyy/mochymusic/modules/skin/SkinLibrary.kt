// the library on a look's own pages: which part of it, which slice, and how its rows and tiles are laid (docs/notes/modules.md)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** a part of the library a page can lay out */
enum class LibraryPart { Playlists, Artists, Albums, Songs, Added, Folders, Genres, Imported }

/** whose songs count: all of them, only the phone's own files, what plays offline, or whichever the opened page is about */
enum class LibrarySlice(val key: String?) { All(null), Local("local"), Cached("cached"), Downloaded("downloaded"), Page(null) }

enum class LibrarySort { Added, Title, Artist }

/** a flat row with nothing behind it: a picture or icon, the words, a thin line under them */
@Immutable
data class FlatRowLook(
    val height: Dp = 54.dp,
    val thumb: Dp = 48.dp,
    val corner: Dp = 6.dp,
    val gap: Dp = 12.dp,
    val size: Float = 17f,
    val subSize: Float = 15f,
    /** the row's words and arrow go this much further right than the page's own edge */
    val reach: Dp = 0.dp,
    /** and the line this much further still, out to the screen's edge */
    val lineOut: Dp = 0.dp,
    val lastLine: Boolean = true,
    val chevron: Boolean = true,
)

/** how the shelves on a page are set: their headings, the words under a cover and the room between them */
@Immutable
data class ShelfLook(
    val heading: Float = 21f,
    val headingWeight: FontWeight = FontWeight.Bold,
    val headingSpacing: Float = -0.25f,
    val name: Float = 14f,
    val nameWeight: FontWeight = FontWeight.SemiBold,
    val by: Float = 12f,
    /** the same two lines on a row of songs */
    val song: Float = 15f,
    val songBy: Float = 13f,
    /** lines stand as close as the letters allow */
    val tight: Boolean = false,
    /** a cover's corners, null leaves them to the block */
    val cover: Dp? = null,
    val gap: Dp = 12.dp,
    val space: Dp = 26.dp,
    /** the page's own side, filled in when it's drawn */
    val edge: Dp = 16.dp,
)

/** one part of the library in the page's own list, so a library of thousands only makes the rows on screen */
@Immutable
data class LibraryCollection(
    val part: LibraryPart,
    val slice: LibrarySlice = LibrarySlice.All,
    val grid: Boolean = false,
    val columns: Int = 2,
    val gap: Dp = 12.dp,
    val row: FlatRowLook = FlatRowLook(),
    val limit: Int = Int.MAX_VALUE,
    val sort: LibrarySort = LibrarySort.Added,
    val showCount: Boolean = true,
    val showMenu: Boolean = true,
    /** mochy's own lists on top of the playlists: liked, downloaded, top, cached, local */
    val auto: List<String> = emptyList(),
    /** the module's own picture for one of those lists */
    val art: Map<String, String> = emptyMap(),
    val labels: Map<String, String> = emptyMap(),
    /** play and shuffle over the songs */
    val actions: Boolean = false,
    /** null writes mochy's own note, an empty one nothing at all */
    val empty: String? = null,
) : PageBlock

/** one row of the library's own list: where it goes, and the module's word, icon or page for it */
@Immutable
data class LibraryRow(
    val item: String,
    val label: String? = null,
    val icon: String? = null,
    val page: String? = null,
    val condition: SkinCondition? = null,
)

internal object SkinLibraryParser {
    fun collection(o: JsonObject, labels: Map<String, String>, empty: String?): LibraryCollection? {
        val part = partOf(o.string("of") ?: o.string("part")) ?: return null
        return LibraryCollection(
            part = part,
            slice = sliceOf(o.string("from") ?: o.string("shelf")),
            grid = o.string("layout")?.lowercase() == "grid",
            columns = (o.float("columns")?.toInt() ?: 2).coerceIn(2, 4),
            gap = (o.float("gap") ?: 12f).coerceIn(0f, 40f).dp,
            row = row(o["row"] as? JsonObject ?: o),
            limit = o.float("limit")?.toInt()?.coerceIn(1, 5000) ?: Int.MAX_VALUE,
            sort = when (o.string("sort")?.lowercase()) {
                "title", "name" -> LibrarySort.Title
                "artist" -> LibrarySort.Artist
                else -> LibrarySort.Added
            },
            showCount = o.bool("showCount") ?: true,
            showMenu = o.bool("showMenu") ?: true,
            auto = words(o["auto"]).filter { it in AutoLists },
            art = (o["art"] as? JsonObject).orEmpty().mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.take(120)?.takeIf { key in AutoLists }?.let { key to it }
            }.toMap(),
            labels = labels,
            actions = o.bool("actions") ?: false,
            empty = empty,
        )
    }

    fun shelves(o: JsonObject): ShelfLook {
        val plain = ShelfLook()
        return ShelfLook(
            heading = (o.float("headingSize") ?: plain.heading).coerceIn(12f, 34f),
            headingWeight = skinWeight(o.string("headingWeight")) ?: plain.headingWeight,
            headingSpacing = (o.float("headingSpacing") ?: plain.headingSpacing).coerceIn(-2f, 3f),
            name = (o.float("size") ?: plain.name).coerceIn(10f, 22f),
            nameWeight = skinWeight(o.string("weight")) ?: plain.nameWeight,
            by = (o.float("subSize") ?: plain.by).coerceIn(9f, 20f),
            song = (o.float("songSize") ?: plain.song).coerceIn(10f, 22f),
            songBy = (o.float("songSubSize") ?: plain.songBy).coerceIn(9f, 20f),
            tight = o.bool("tight") ?: false,
            cover = o.float("corner")?.coerceIn(0f, 40f)?.dp,
            gap = (o.float("gap") ?: plain.gap.value).coerceIn(2f, 40f).dp,
            space = (o.float("space") ?: plain.space.value).coerceIn(8f, 72f).dp,
        )
    }

    fun row(o: JsonObject): FlatRowLook {
        val plain = FlatRowLook()
        return FlatRowLook(
            height = (o.float("height") ?: plain.height.value).coerceIn(40f, 140f).dp,
            thumb = (o.float("thumb") ?: plain.thumb.value).coerceIn(20f, 120f).dp,
            corner = (o.float("corner") ?: plain.corner.value).coerceIn(0f, 60f).dp,
            gap = (o.float("wordGap") ?: plain.gap.value).coerceIn(0f, 40f).dp,
            size = (o.float("size") ?: plain.size).coerceIn(11f, 26f),
            subSize = (o.float("subSize") ?: plain.subSize).coerceIn(9f, 22f),
            reach = (o.float("reach") ?: 0f).coerceIn(0f, 16f).dp,
            lineOut = (o.float("lineOut") ?: 0f).coerceIn(0f, 40f).dp,
            lastLine = o.bool("lastLine") ?: true,
            chevron = o.bool("chevron") ?: true,
        )
    }

    // "albums", or { "item": "local", "label": "On This Phone", "icon": "images/phone.png", "page": "on_phone" }
    fun rows(o: JsonObject): List<LibraryRow> = (o["items"] as? JsonArray).orEmpty().mapNotNull { el ->
        when (el) {
            is JsonPrimitive -> el.contentOrNull?.trim()?.lowercase()?.take(24)?.let { LibraryRow(it) }
            is JsonObject -> el.string("item")?.trim()?.lowercase()?.take(24)?.let {
                LibraryRow(
                    item = it,
                    label = el.string("label")?.take(40),
                    icon = el.string("icon")?.take(120),
                    page = el.string("page")?.lowercase()?.take(40),
                    condition = el.string("when")?.let(SkinAnimationParser::condition),
                )
            }
            else -> null
        }
    }.distinctBy { it.item }.take(MaxLibraryRows)

    private fun words(element: kotlinx.serialization.json.JsonElement?): List<String> =
        (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase() }.distinct().take(8)

    private fun partOf(raw: String?): LibraryPart? = when (raw?.trim()?.lowercase()) {
        "playlists" -> LibraryPart.Playlists
        "artists" -> LibraryPart.Artists
        "albums" -> LibraryPart.Albums
        "songs", "tracks" -> LibraryPart.Songs
        "added", "recent" -> LibraryPart.Added
        "folders" -> LibraryPart.Folders
        "genres" -> LibraryPart.Genres
        "imported", "services" -> LibraryPart.Imported
        else -> null
    }

    private fun sliceOf(raw: String?): LibrarySlice = when (raw?.trim()?.lowercase()) {
        "local", "phone" -> LibrarySlice.Local
        "cached" -> LibrarySlice.Cached
        "downloaded" -> LibrarySlice.Downloaded
        "page", "route" -> LibrarySlice.Page
        else -> LibrarySlice.All
    }

    private val AutoLists = setOf("liked", "downloaded", "top", "cached", "local")
    private const val MaxLibraryRows = 20
}
