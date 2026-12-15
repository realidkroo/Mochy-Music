// the music folders page behind manage folders on the local tab: the library's summary card and scan progress on top, then settings rows for which folders show in local and the ways to scan, add and take songs out

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.screens.settings.SettingsSection
import com.mochyy.mochymusic.ui.screens.settings.linkItem
import com.mochyy.mochymusic.ui.screens.settings.switchItem
import com.mochyy.mochymusic.viewmodels.LibraryImportViewModel
import com.mochyy.mochymusic.viewmodels.MusicFoldersViewModel

const val MusicFoldersRoute = "music_folders"

@Composable
fun MusicFoldersScreen(navController: NavController) {
    val viewModel: MusicFoldersViewModel = hiltViewModel()
    val importViewModel: LibraryImportViewModel = hiltViewModel()
    val folders by viewModel.folders.collectAsState()
    val hidden by viewModel.hidden.collectAsState()
    val files by viewModel.files.collectAsState()
    val localImports by importViewModel.localImports.collectAsState()
    val actions = rememberLocalImportActions(importViewModel)
    val menuState = LocalMenuState.current
    val context = LocalContext.current

    SubSettingsScaffold(title = stringResource(R.string.music_folders_title), onBack = { navController.navigateUp() }) {
        // the library's own cards on top: everything these folders hold with a few covers tucked in the corner, and the scan while one runs
        if (files.isNotEmpty()) {
            LibraryWideCard(
                title = stringResource(R.string.queue_all_songs),
                count = files.size,
                covers = folders.flatMap { it.covers }.take(4),
                onClick = { navController.navigate("auto_playlist/local") },
            )
            Spacer(Modifier.height(12.dp))
        }
        LibraryProgressCard(
            title = stringResource(TransferKind.LocalImport.title),
            batch = localImports,
            onClick = { menuState.showTransferSheet(TransferKind.LocalImport, importViewModel) },
        )
        Spacer(Modifier.height(18.dp))

        val folderRows = folders.map { folder ->
            switchItem(
                key = folder.path,
                title = localFolderName(folder.path, folder.name),
                icon = painterResource(if (folder.onSdCard) R.drawable.sd_card else R.drawable.folder),
                checked = folder.path !in hidden,
                onCheckedChange = { shown -> viewModel.setShown(folder.path, shown) },
                description = pluralStringResource(R.plurals.lib_folder_song_count, folder.songCount, folder.songCount),
            )
        }
        val addRow = linkItem(
            key = "add_folder",
            title = stringResource(R.string.lib_manage_add_folder),
            icon = painterResource(R.drawable.add),
            onClick = actions::pickFolder,
        )
        SettingsSection(stringResource(R.string.music_folders_scan_here), folderRows + addRow)

        SettingsSection(
            stringResource(R.string.music_folders_options),
            listOf(
                linkItem(
                    key = "scan_again",
                    title = stringResource(R.string.lib_manage_rescan_local),
                    icon = painterResource(R.drawable.refresh),
                    onClick = actions::rescan,
                ),
                // once mochy may read the storage, scan again already looks through the whole phone
                linkItem(
                    key = "whole_phone",
                    title = stringResource(R.string.music_folders_whole_phone),
                    icon = painterResource(R.drawable.smartphone),
                    onClick = actions::scanPhone,
                    visible = !actions.hasStorageAccess,
                ),
                linkItem(
                    key = "take_out",
                    title = stringResource(R.string.lib_manage_delete_from_list),
                    icon = painterResource(R.drawable.delete),
                    onClick = { menuState.showRemoveLocalSheet(files, importViewModel) },
                    visible = files.isNotEmpty(),
                ),
                linkItem(
                    key = "undo_import",
                    title = stringResource(R.string.lib_manage_undo_session),
                    icon = painterResource(R.drawable.undo),
                    onClick = {
                        menuState.showConfirm(
                            title = context.getString(R.string.lib_manage_undo_local_title),
                            message = context.getString(R.string.lib_manage_undo_local_msg),
                            action = context.getString(R.string.lib_manage_undo_import),
                        ) { importViewModel.undoLatestLocalImport() }
                    },
                    visible = files.isNotEmpty(),
                ),
            ),
        )
    }
}
