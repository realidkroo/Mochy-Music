// the library's local tab, the user's own audio files: all songs and recently added on top, then the folders they sit in, with add folder and manage folders; before anything is imported it shows the ways to bring music in

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.LocalFolderPaths
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.viewmodels.LocalFolderCard
import com.mochyy.mochymusic.viewmodels.LocalFolderTreeRow
import com.mochyy.mochymusic.viewmodels.LocalFolders
import com.mochyy.mochymusic.viewmodels.UnknownLocalFolder
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

internal fun LazyListScope.libraryLocalTab(
    data: ShelfTabData,
    folders: LocalFolders,
    view: LocalFolderView,
    onViewChange: (LocalFolderView) -> Unit,
    treeRows: List<LocalFolderTreeRow>,
    onToggleFolder: (String) -> Unit,
    hasStorageAccess: Boolean,
    onImport: () -> Unit,
    onScan: () -> Unit,
    onAddFolder: () -> Unit,
    onManage: () -> Unit,
    navController: NavController,
) {
    // nothing imported yet: the ways to bring music in, the same as before there were folders
    if (data.songs.isEmpty()) {
        libraryLocalEmpty(data, hasStorageAccess, onImport, onScan)
    } else {
        item(key = "local_top") {
            LibraryCardGrid(
                listOf(
                    LibraryCardEntry(stringResource(R.string.queue_all_songs), data.songs.size, data.songs.take(2).map { it.song.thumbnailUrl }, {
                        navController.navigate("auto_playlist/local")
                    }),
                    LibraryCardEntry(stringResource(R.string.library_recently_added), data.songs.size, data.songs.drop(2).take(2).map { it.song.thumbnailUrl }, {
                        navController.navigate("library/local/added")
                    }),
                ),
            )
        }
        item(key = "local_folders_title") {
            Spacer(modifier = Modifier.height(22.dp))
            LocalFoldersHeader(view = view, onViewChange = onViewChange)
            Spacer(modifier = Modifier.height(12.dp))
        }
        val open: (LocalFolderCard) -> Unit = { navController.navigate(localFolderRoute(it.path)) }
        when (view) {
            LocalFolderView.Folders -> item(key = "local_folders") {
                LocalFolderGrid(folders = folders.roots, onOpen = open, onAddFolder = onAddFolder)
            }
            LocalFolderView.Tree -> items(treeRows, key = { "local_tree_${it.card.path}" }, contentType = { "local_tree_row" }) { row ->
                LocalFolderTreeItem(row, onOpen = open, onToggle = onToggleFolder)
            }
            LocalFolderView.Flat -> items(folders.flat, key = { "local_flat_${it.path}" }, contentType = { "local_flat_row" }) { folder ->
                LocalFolderFlatItem(folder, onOpen = open)
            }
        }
    }

    item(key = "local_manage") {
        Spacer(modifier = Modifier.height(14.dp))
        LibraryManagePill(text = stringResource(R.string.lib_local_manage_folders), onClick = onManage)
    }
}

private fun LazyListScope.libraryLocalEmpty(
    data: ShelfTabData,
    hasStorageAccess: Boolean,
    onImport: () -> Unit,
    onScan: () -> Unit,
) {
    item(key = "local_import") {
        LocalImportCard(
            count = data.files.size,
            onClick = onImport,
            modifier = Modifier.padding(horizontal = SearchHorizontalPadding),
        )
    }

    // once Mochy may read the storage, the import card itself lists the phone's songs
    if (!hasStorageAccess) {
        item(key = "local_storage") {
            Text(
                text = stringResource(R.string.lib_local_or),
                color = SearchColors.Primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = SearchHorizontalPadding + 2.dp, vertical = 10.dp),
            )
            LocalCard(onClick = onScan, modifier = Modifier.padding(horizontal = SearchHorizontalPadding)) {
                LocalCardTitle(stringResource(R.string.lib_local_let_read))
            }
        }
    }
}

// the folder cards two to a row, the same cards as the library's categories, with add folder as the last one
@Composable
private fun LocalFolderGrid(
    folders: List<LocalFolderCard>,
    onOpen: (LocalFolderCard) -> Unit,
    onAddFolder: () -> Unit,
) {
    val tiles: List<LocalFolderCard?> = folders + null
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { folder ->
                    if (folder == null) {
                        AddFolderCard(onClick = onAddFolder, modifier = Modifier.weight(1f))
                    } else {
                        LibraryCategoryCard(
                            title = localFolderName(folder.path, folder.name),
                            count = folder.songCount,
                            covers = folder.covers,
                            onClick = { onOpen(folder) },
                            icon = if (folder.onSdCard) {
                                { SdCardMark() }
                            } else {
                                null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// a small card icon before the name, so two folders called Music on the phone and the card tell apart without more words
@Composable
private fun SdCardMark() {
    Icon(
        painter = painterResource(R.drawable.sd_card),
        contentDescription = stringResource(R.string.lib_folder_sd_card),
        tint = SearchColors.Primary,
        modifier = Modifier.size(15.dp),
    )
}

private val AddFolderDash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))

@Composable
private fun AddFolderCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(78.dp)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind {
                val inset = 1.dp.toPx()
                drawRoundRect(
                    color = AddFolderOutline,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius(15.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = AddFolderDash),
                )
            }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(28.dp).clip(CircleShape).background(AddFolderOutline),
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
                tint = SearchColors.Primary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.lib_local_add_folder),
            color = SearchColors.Primary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private val AddFolderOutline = Color(0xFF2E2E31)

/** a folder's name as people know it: the drive's own name at the top of a drive, other files for those with no known place */
@Composable
internal fun localFolderName(path: String, name: String): String = when {
    path == UnknownLocalFolder -> stringResource(R.string.lib_folder_other_files)
    name.isNotEmpty() -> name
    LocalFolderPaths.isPhone(path) -> stringResource(R.string.lib_folder_phone)
    else -> stringResource(R.string.lib_folder_sd_card)
}

/** How many files came in from the phone, in a big light number, under the way to add more. */
@Composable
private fun LocalImportCard(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    LocalCard(onClick = onClick, modifier = modifier) {
        LocalCardTitle(stringResource(R.string.lib_local_import_here))
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = count.toString(),
                color = SearchColors.Secondary,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Thin,
                    fontSize = 44.sp,
                    lineHeight = 44.sp,
                ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.lib_local_imported_from_local),
                color = SearchColors.Secondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
    }
}

@Composable
private fun LocalCard(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SearchColors.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        content()
    }
}

@Composable
private fun LocalCardTitle(text: String) {
    Text(
        text = text,
        color = SearchColors.Primary,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
        fontWeight = FontWeight.Bold,
    )
}
