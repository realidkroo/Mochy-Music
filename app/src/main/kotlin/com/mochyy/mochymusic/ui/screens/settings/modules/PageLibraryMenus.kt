// the menus behind a library page's buttons: what can be done there, and the order its rows come in

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.ui.component.Material3MenuGroup
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.component.menuFootRoom
import com.mochyy.mochymusic.ui.component.menuSidePadding
import com.mochyy.mochymusic.ui.theme.lookIcon

/** new playlist, music from the phone, other services, settings */
internal fun openLibraryMenu(page: PageContext, tools: LibraryTools, menus: MenuState) = menus.show {
    val run = { action: () -> Unit ->
        menus.dismiss()
        action()
    }
    SmallMenu(
        listOf(
            menuItem(R.drawable.add, stringResource(R.string.create_playlist)) { run { page.onRequestSheet(SheetKind.CreatePlaylist) } },
        ) + listOf(LibraryTool.AddMusic, LibraryTool.AddFolder, LibraryTool.Rescan, LibraryTool.Import).map { tool ->
            menuItem(tool.icon, stringResource(tool.label)) { run { tools.run(tool) } }
        } + menuItem(R.drawable.settings, stringResource(R.string.settings)) { run { page.navController.navigate("mochy_settings") } },
    )
}

/** by date, name or artist, with a check on the one in use */
internal fun openSortMenu(page: PageContext, menus: MenuState) = menus.show {
    val names = mapOf(
        SubjectSort.Default to R.string.sort_by_create_date,
        SubjectSort.Title to R.string.sort_by_name,
        SubjectSort.Artist to R.string.sort_by_artist,
    )
    // the page may have a list order of its own that isn't a date, a songs page of an album for one
    val plain = if (page.library == null) R.string.module_page_sort_own else R.string.sort_by_create_date
    SmallMenu(
        SubjectSort.entries.map { sort ->
            val label = if (sort == SubjectSort.Default) plain else names.getValue(sort)
            menuItem(R.drawable.check.takeIf { sort == page.subjectSort }, stringResource(label)) {
                menus.dismiss()
                page.onSubjectSort(sort)
            }
        },
    )
}

@Composable
private fun SmallMenu(items: List<Material3MenuItemData>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = menuSidePadding(20.dp))) {
        Material3MenuGroup(items)
        Spacer(Modifier.height(menuFootRoom()))
    }
}

private fun menuItem(@DrawableRes icon: Int?, title: String, onClick: () -> Unit) = Material3MenuItemData(
    // an empty icon keeps the words of the rows without one in line with the rest
    icon = {
        if (icon != null) {
            Icon(if (icon == R.drawable.check) painterResource(icon) else lookIcon(icon), contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(20.dp))
        } else {
            Spacer(Modifier.size(20.dp))
        }
    },
    title = { Text(title) },
    onClick = onClick,
)
