// the local tab's folders, built from where each imported file sits so the tab and every folder page count alike

package com.mochyy.mochymusic.viewmodels

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.importer.LocalFolderPaths
import java.text.Collator
import java.util.Locale

// the folder files with no known place are gathered under, like a file shared in from a chat app
const val UnknownLocalFolder = ""

/** one folder as a card or a row: its name, how many songs are in it and inside it, and two covers to show */
@Immutable
data class LocalFolderCard(
    val path: String,
    val name: String,
    val onSdCard: Boolean,
    val songCount: Int,
    val covers: List<String?>,
)

/** one row of the tree view: the folder, how deep it sits, and whether it has folders to open */
@Immutable
data class LocalFolderTreeRow(
    val card: LocalFolderCard,
    val depth: Int,
    val hasFolders: Boolean,
    val isOpen: Boolean,
)

/** one step of the path above a folder page, from the drive down */
@Immutable
data class LocalFolderCrumb(val path: String, val name: String)

/** what a folder page shows: the way down to it, the folders inside it and its own songs */
@Immutable
data class LocalFolderPage(
    val path: String,
    val name: String,
    val crumbs: List<LocalFolderCrumb>,
    val folders: List<LocalFolderCard>,
    val songs: List<Song>,
    // this folder's songs then each folder inside it in the order shown, for play all
    val allSongs: List<Song>,
    val totalSeconds: Long,
)

/** what the local tab shows of its folders: the cards it opens on, every folder for the every folder view, and the tree for the tree view */
@Immutable
class LocalFolders(
    val roots: List<LocalFolderCard>,
    val flat: List<LocalFolderCard>,
    val tree: LocalFolderTree?,
) {
    companion object {
        val Empty = LocalFolders(emptyList(), emptyList(), null)
    }
}

/** the folders local files sit in, read once from a list of songs; build it off the main thread, after that it's only read */
@Stable
class LocalFolderTree(songs: List<Song>) {
    private class Node(val path: String) {
        val songs = ArrayList<Song>()
        val children = HashMap<String, Node>()
        var total = 0
        // sorted once the tree is built, so reading it later never sorts again
        var sorted: List<Node> = emptyList()
        var sortedSongs: List<Song> = emptyList()
    }

    private val nodes = HashMap<String, Node>()
    private val unknown = ArrayList<Song>()
    private val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }

    init {
        songs.forEach { song ->
            val folder = song.song.localFolder
            if (folder.isNullOrEmpty()) {
                unknown += song
                return@forEach
            }
            node(folder).songs += song
            // counted on every folder above it too, so a card shows everything inside it
            var path: String? = folder
            while (path != null) {
                node(path).total++
                path = LocalFolderPaths.parentOf(path)
            }
        }
        nodes.values.forEach { node ->
            node.sorted = node.children.values.sortedWith(compareBy(collator) { LocalFolderPaths.nameOf(it.path) })
            node.sortedSongs = node.songs.sortedWith(compareBy(collator) { it.song.title })
        }
    }

    /** every folder that holds songs itself, a to z, for the every folder view */
    fun flat(): List<LocalFolderCard> {
        val withSongs = nodes.values.filter { it.songs.isNotEmpty() }
            .sortedWith(compareBy(collator) { LocalFolderPaths.nameOf(it.path) })
            .map { card(it, it.songs.size) }
        return if (unknown.isEmpty()) withSongs else withSongs + unknownCard()
    }

    /** the tree view's visible rows; a drive starts open and the rest closed, toggled flips that for a folder */
    fun treeRows(toggled: Set<String>): List<LocalFolderTreeRow> {
        val rows = ArrayList<LocalFolderTreeRow>()
        fun add(node: Node, depth: Int) {
            val isDrive = LocalFolderPaths.parentOf(node.path) == null
            val open = isDrive != (node.path in toggled)
            val children = node.sorted.map { skipThrough(it) }
            rows += LocalFolderTreeRow(card(node), depth, children.isNotEmpty(), open && children.isNotEmpty())
            if (open) children.forEach { add(it, depth + 1) }
        }
        drives().forEach { add(it, 0) }
        if (unknown.isNotEmpty()) rows += LocalFolderTreeRow(unknownCard(), 0, hasFolders = false, isOpen = false)
        return rows
    }

    private fun drives(): List<Node> = nodes.values.filter { LocalFolderPaths.parentOf(it.path) == null }
        .sortedWith(compareBy<Node> { !LocalFolderPaths.isPhone(it.path) }.thenBy { it.path })

    private fun node(path: String): Node = nodes[path] ?: Node(path).also { created ->
        nodes[path] = created
        LocalFolderPaths.parentOf(path)?.let { node(it).children[LocalFolderPaths.nameOf(path)] = created }
    }

    /** the folders the local tab opens on: the top of each drive, with folders that only lead to one other folder skipped through */
    fun roots(): List<LocalFolderCard> {
        val cards = drives().flatMap { drive ->
            val ownSongs = if (drive.songs.isNotEmpty()) listOf(card(drive, drive.songs.size)) else emptyList()
            ownSongs + drive.sorted.map { card(skipThrough(it)) }
        }
        return if (unknown.isEmpty()) cards else cards + unknownCard()
    }

    /** one folder page, null when nothing is in that folder anymore */
    fun page(path: String): LocalFolderPage? {
        if (path == UnknownLocalFolder) {
            if (unknown.isEmpty()) return null
            val sorted = sortedSongs(unknown)
            return LocalFolderPage(path, "", emptyList(), emptyList(), sorted, sorted, sorted.sumOf { it.song.duration.coerceAtLeast(0).toLong() })
        }
        val node = nodes[path] ?: return null
        val children = node.sorted.map { skipThrough(it) }
        val songs = node.sortedSongs
        val all = ArrayList<Song>(node.total).also { collect(node, it) }
        return LocalFolderPage(
            path = path,
            // empty at the top of a drive, so the page names it phone or sd card like the card did
            name = if (LocalFolderPaths.parentOf(path) == null) "" else LocalFolderPaths.nameOf(path),
            crumbs = crumbsTo(path),
            folders = children.map { card(it) },
            songs = songs,
            allSongs = all,
            totalSeconds = all.sumOf { it.song.duration.coerceAtLeast(0).toLong() },
        )
    }

    // a folder holding nothing but one other folder opens straight into that one, like Android/media/app/Music
    private fun skipThrough(start: Node): Node {
        var node = start
        while (node.songs.isEmpty() && node.children.size == 1) node = node.children.values.first()
        return node
    }

    private fun card(node: Node, count: Int = node.total) = LocalFolderCard(
        path = node.path,
        name = if (LocalFolderPaths.parentOf(node.path) == null) "" else LocalFolderPaths.nameOf(node.path),
        onSdCard = !LocalFolderPaths.isPhone(node.path),
        songCount = count,
        covers = coversOf(node),
    )

    private fun unknownCard() = LocalFolderCard(
        path = UnknownLocalFolder,
        name = "",
        onSdCard = false,
        songCount = unknown.size,
        covers = unknown.asSequence().map { it.song.thumbnailUrl }.filterNotNull().take(2).toList(),
    )

    // the first two covers found, the folder's own songs before the folders inside it
    private fun coversOf(node: Node): List<String?> {
        val found = ArrayList<String>(2)
        val pending = ArrayDeque<Node>().apply { add(node) }
        while (pending.isNotEmpty() && found.size < 2) {
            val next = pending.removeFirst()
            next.songs.firstNotNullOfOrNull { it.song.thumbnailUrl }?.let { found += it }
            pending.addAll(next.children.values)
        }
        return found
    }

    private fun collect(node: Node, into: MutableList<Song>) {
        into += node.sortedSongs
        node.sorted.forEach { collect(it, into) }
    }

    private fun crumbsTo(path: String): List<LocalFolderCrumb> {
        val crumbs = ArrayList<LocalFolderCrumb>()
        var at: String? = path
        while (at != null) {
            val isDrive = LocalFolderPaths.parentOf(at) == null
            crumbs += LocalFolderCrumb(at, if (isDrive) "" else LocalFolderPaths.nameOf(at))
            at = LocalFolderPaths.parentOf(at)
        }
        return crumbs.asReversed()
    }

    private fun sortedSongs(songs: List<Song>): List<Song> = songs.sortedWith(compareBy(collator) { it.song.title })
}
