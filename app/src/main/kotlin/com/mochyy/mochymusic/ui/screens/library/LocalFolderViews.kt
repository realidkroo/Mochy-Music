// the three ways the local tab shows its folders and the pick between them: cards for the top folders, a tree to open folder by folder, or every folder that holds songs in one list

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.LocalFolderPaths
import com.mochyy.mochymusic.ui.screens.audiolab.LabSelect
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.viewmodels.LocalFolderCard
import com.mochyy.mochymusic.viewmodels.LocalFolderTreeRow
import com.mochyy.mochymusic.viewmodels.UnknownLocalFolder

/** how the local tab shows its folders, the key is what the preference keeps */
enum class LocalFolderView(val key: String, val labelRes: Int) {
    Folders("folders", R.string.lib_folder_folders),
    Tree("tree", R.string.lib_local_view_tree),
    Flat("flat", R.string.lib_local_view_every);

    companion object {
        fun fromKey(key: String?): LocalFolderView = entries.firstOrNull { it.key == key } ?: Folders
    }
}

// how far each level of the tree steps in
private val TreeIndent = 20.dp
private val TreeChevronBox = 40.dp

// your folders on the left, the view pick on the right as a pill with no outline, unrolling under itself like every other pick in mochy
@Composable
internal fun LocalFoldersHeader(view: LocalFolderView, onViewChange: (LocalFolderView) -> Unit) {
    val labels = LocalFolderView.entries.map { stringResource(it.labelRes) }
    Row(modifier = Modifier.fillMaxWidth().padding(end = SearchHorizontalPadding)) {
        LibrarySectionTitle(
            text = stringResource(R.string.lib_local_your_folders),
            modifier = Modifier.weight(1f).padding(top = 7.dp),
        )
        LabSelect(
            options = labels,
            selectedIndex = view.ordinal,
            onSelect = { onViewChange(LocalFolderView.entries[it]) },
            contentDescription = stringResource(R.string.lib_local_view_label),
            modifier = Modifier.width(160.dp),
            mutedIndex = -1,
            pill = true,
        )
    }
}

// one folder of the tree: lines down from the folders above it, the arrow opens it in place and the row opens its page
@Composable
internal fun LocalFolderTreeItem(
    row: LocalFolderTreeRow,
    onOpen: (LocalFolderCard) -> Unit,
    onToggle: (String) -> Unit,
) {
    val folder = row.card
    val name = localFolderName(folder.path, folder.name)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(role = Role.Button, onClick = { onOpen(folder) })
            .drawBehind {
                val start = SearchHorizontalPadding.toPx()
                val step = TreeIndent.toPx()
                val half = TreeChevronBox.toPx() / 2
                repeat(row.depth) { level ->
                    val x = start + level * step + half
                    drawLine(TreeGuide, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                }
            }
            .padding(start = SearchHorizontalPadding + TreeIndent * row.depth, end = SearchHorizontalPadding),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(TreeChevronBox)
                .clip(CircleShape)
                .clickable(enabled = row.hasFolders, role = Role.Button) { onToggle(folder.path) },
        ) {
            if (row.hasFolders) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = stringResource(R.string.lib_local_open_folder, name),
                    tint = SearchColors.Secondary,
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (row.isOpen) 0f else -90f },
                )
            }
        }
        LibraryGridArtwork(url = folder.covers.firstOrNull(), corner = 9.dp, modifier = Modifier.size(34.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = name,
            color = SearchColors.Primary,
            fontSize = if (row.depth == 0) 16.sp else 15.sp,
            fontWeight = if (row.depth == 0) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = folder.songCount.toString(),
            color = SearchColors.Secondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private val TreeGuide = androidx.compose.ui.graphics.Color(0xFF26262A)

// a folder in the every folder list, with where it sits so two folders called singles tell apart
@Composable
internal fun LocalFolderFlatItem(folder: LocalFolderCard, onOpen: (LocalFolderCard) -> Unit) {
    val songs = pluralStringResource(R.plurals.lib_folder_song_count, folder.songCount, folder.songCount)
    val where = localFolderWhere(folder.path)
    LibraryListRow(
        title = localFolderName(folder.path, folder.name),
        subtitle = if (where == null) songs else stringResource(R.string.lib_folder_subtitle, where, songs),
        thumbnailUrl = folder.covers.firstOrNull(),
        onClick = { onOpen(folder) },
        onLongClick = { onOpen(folder) },
    )
}

/** the folders above one, like phone / music, null when it sits at the top of a drive or nowhere known */
@Composable
internal fun localFolderWhere(path: String): String? {
    if (path == UnknownLocalFolder) return null
    val parent = LocalFolderPaths.parentOf(path) ?: return null
    val drive = if (LocalFolderPaths.isPhone(path)) stringResource(R.string.lib_folder_phone) else stringResource(R.string.lib_folder_sd_card)
    val above = LocalFolderPaths.relativeOf(parent)
    return if (above.isEmpty()) drive else "$drive / ${above.replace("/", " / ")}"
}
