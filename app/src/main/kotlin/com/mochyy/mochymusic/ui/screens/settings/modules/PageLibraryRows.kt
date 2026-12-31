// the library's own list on a module page: a row for each part of it, and for bringing music in from the phone or another service

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.LibraryCollection
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.modules.skin.SkinPage
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.menu.rememberResyncAll
import com.mochyy.mochymusic.ui.screens.library.LibraryProgressCard
import com.mochyy.mochymusic.ui.screens.library.LocalImportActions
import com.mochyy.mochymusic.ui.screens.library.MusicFoldersRoute
import com.mochyy.mochymusic.ui.screens.library.TransferKind
import com.mochyy.mochymusic.ui.screens.library.batchOf
import com.mochyy.mochymusic.ui.screens.library.rememberLocalImportActions
import com.mochyy.mochymusic.ui.screens.library.showLibraryImportSheet
import com.mochyy.mochymusic.ui.screens.library.showTransferSheet
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.lookIcon
import com.mochyy.mochymusic.viewmodels.LibraryImportViewModel

/** everything a library page can start: files from the phone, whole folders, other services' playlists */
@Stable
internal class LibraryTools(
    val importer: LibraryImportViewModel,
    private val local: LocalImportActions,
    private val menus: MenuState,
    private val resyncAll: () -> Unit,
    private val nav: NavController,
) {
    fun run(tool: LibraryTool) = when (tool) {
        LibraryTool.AddMusic -> local.importFromPhone()
        LibraryTool.AddFolder -> local.pickFolder()
        LibraryTool.Rescan -> local.rescan()
        LibraryTool.Folders -> nav.navigate(MusicFoldersRoute)
        LibraryTool.Import -> menus.showLibraryImportSheet()
        LibraryTool.Resync -> resyncAll()
    }

    fun showProgress(kind: TransferKind) = menus.showTransferSheet(kind, importer)
}

internal enum class LibraryTool(val key: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    AddMusic("addmusic", R.string.module_library_add_music, R.drawable.add),
    AddFolder("addfolder", R.string.lib_local_add_folder, R.drawable.folder),
    Rescan("rescan", R.string.lib_manage_rescan_local, R.drawable.sync),
    Folders("managefolders", R.string.lib_local_manage_folders, R.drawable.tune),
    Import("import", R.string.module_library_import, R.drawable.cloud),
    Resync("resync", R.string.lib_manage_resync_all, R.drawable.sync),
}

/** the tools, only made on a page that shows some of the library */
@Composable
internal fun rememberLibraryTools(page: SkinPage, nav: NavController): LibraryTools? {
    if (!remember(page) { page.blocks.any(::showsLibrary) }) return null
    val importer: LibraryImportViewModel = hiltViewModel()
    val local = rememberLocalImportActions(importer)
    val menus = LocalMenuState.current
    val resync = rememberResyncAll(nav)
    return remember(importer, local, menus, resync, nav) { LibraryTools(importer, local, menus, resync, nav) }
}

private fun showsLibrary(block: PageBlock): Boolean = when (block) {
    is PageBlock.Conditional -> showsLibrary(block.inner)
    is PageBlock.LibraryLinks, is LibraryCollection, PageBlock.LibraryProgress -> true
    else -> false
}

private class RowPlace(@StringRes val label: Int, @DrawableRes val icon: Int, val route: String?)

// a part of the library, alone or of one slice of it: albums, local/albums, downloaded/songs
private fun placeOf(item: String): RowPlace? {
    val part = item.substringAfter('/')
    val slice = item.substringBefore('/', missingDelimiterValue = "").takeIf { it in Slices }
    if ('/' in item && slice == null) return null
    val under = if (slice == null) "library" else "library/$slice"
    return when (part) {
        "playlists" -> RowPlace(R.string.playlists, R.drawable.queue_music, "$under/playlists")
        "artists" -> RowPlace(R.string.artists, R.drawable.artist, "$under/artists")
        "albums" -> RowPlace(R.string.albums, R.drawable.album, "$under/albums")
        "songs" -> RowPlace(R.string.songs, R.drawable.music_note, if (slice == null) "library/songs" else "auto_playlist/$slice")
        "added" -> RowPlace(R.string.library_recently_added, R.drawable.music_history, "$under/added")
        "downloaded" -> RowPlace(R.string.downloaded, R.drawable.download, "auto_playlist/downloaded")
        "cached" -> RowPlace(R.string.module_page_auto_cached, R.drawable.cached, "auto_playlist/cached")
        "liked" -> RowPlace(R.string.liked_songs, R.drawable.favorite, "auto_playlist/liked")
        "history" -> RowPlace(R.string.history, R.drawable.music_history, "history")
        // these have no page of mochy's own, so the module brings one
        "local" -> RowPlace(R.string.library_tab_local, R.drawable.smartphone, null)
        "folders" -> RowPlace(R.string.module_library_folders, R.drawable.folder, null)
        "genres" -> RowPlace(R.string.library_tab_genres, R.drawable.library_music, null)
        "imported" -> RowPlace(R.string.library_tab_imported, R.drawable.cloud, null)
        else -> null
    }
}

private val Slices = setOf("local", "cached", "downloaded")

@Composable
internal fun PageLibraryLinksBlock(block: PageBlock.LibraryLinks, page: PageContext) {
    val values = page.entry.values
    val rows = remember(block.items, values) { block.items.filter { it.condition?.holdsFor(values) != false } }
    val tint = block.iconColor?.let { LookControls.color(it) } ?: Color.White
    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            val line = index < rows.lastIndex || block.row.lastLine
            val tool = LibraryTool.entries.firstOrNull { it.key == row.item }
            if (tool != null) {
                val tools = page.library ?: return@forEachIndexed
                LibraryLinkRow(block, row.label ?: stringResource(tool.label), rowIcon(page, row.icon, tool.icon), tint, line, arrow = false) { tools.run(tool) }
                return@forEachIndexed
            }
            val place = placeOf(row.item) ?: return@forEachIndexed
            val route = row.page?.let { modulePageRoute(page.entry.id, it) } ?: place.route ?: return@forEachIndexed
            val label = row.label ?: block.labels[row.item] ?: stringResource(place.label)
            LibraryLinkRow(block, label, rowIcon(page, row.icon, place.icon), tint, line, arrow = true) { page.navController.navigate(route) }
        }
    }
}

@Composable
private fun LibraryLinkRow(block: PageBlock.LibraryLinks, label: String, icon: Painter, tint: Color, line: Boolean, arrow: Boolean, onClick: () -> Unit) {
    val look = if (arrow) block.row else remember(block.row) { block.row.copy(chevron = false) }
    FlatRow(look = look, title = label, subtitle = null, line = line, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(block.row.thumb))
    }
}

@Composable
private fun rowIcon(page: PageContext, own: String?, @DrawableRes fallback: Int): Painter {
    val picture = remember(page.skin, own) { page.skin.resolve(own) } ?: return lookIcon(fallback)
    return rememberAsyncImagePainter(model = picture, error = painterResource(fallback))
}

/** downloads and files coming in from the phone, each only there while it runs */
@Composable
internal fun PageLibraryProgressBlock(page: PageContext) {
    val tools = page.library ?: return
    Column(Modifier.fillMaxWidth()) {
        TransferKind.entries.forEach { kind ->
            val batch by remember(tools, kind) { tools.importer.batchOf(kind) }.collectAsState()
            LibraryProgressCard(stringResource(kind.title), batch, onClick = { tools.showProgress(kind) })
        }
    }
}
