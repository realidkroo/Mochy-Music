// one shelf of the module manager: that category's modules (or packs) in one clean list, sorted the way you pick, held to reorder, swiped to remove

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.ModuleCategories
import com.mochyy.mochymusic.modules.ModuleCategory
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.ModuleOrigin
import com.mochyy.mochymusic.modules.graph.SlotCandidates
import com.mochyy.mochymusic.modules.pack.InstalledPackInfo
import com.mochyy.mochymusic.ui.component.ActionPromptDialog
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.screens.audiolab.LabChip
import com.mochyy.mochymusic.ui.screens.audiolab.LabChips
import com.mochyy.mochymusic.ui.screens.settings.integrations.integrationManageRoute
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ModulesViewModel
import kotlinx.coroutines.launch

const val ModuleCategoryRoutePattern = "modules/category/{id}"

fun moduleCategoryRoute(category: ModuleCategory) = "modules/category/${category.wire}"

/** how a shelf is sorted; your order is the one the app graph uses, so only it can be dragged */
private enum class ShelfSort { Yours, Name, Recent, Updates }

@Composable
fun ModuleCategoryScreen(navController: NavController, category: ModuleCategory, viewModel: ModulesViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsState()
    val packs by viewModel.installedPacks.collectAsState()
    val updating by viewModel.updating.collectAsState()
    val overlay = LocalZoomOutOverlayState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sort by rememberSaveable { mutableStateOf(ShelfSort.Yours) }
    var sorting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<ModuleEntry?>(null) }
    var removingPack by remember { mutableStateOf<InstalledPackInfo?>(null) }
    val findMore = { overlay.showFindModulesSheet(viewModel) { id -> navController.navigate(moduleRoute(id)) } }
    // an integration opens on its manage page, everything else on its module page
    val open: (ModuleEntry) -> Unit = { entry ->
        navController.navigate(if (SlotCandidates.integration(entry.module) != null) integrationManageRoute(entry.id) else moduleRoute(entry.id))
    }
    // match the hub's grouping so lyrics, song info and tools all show up inside sources
    val shelf = remember(entries, category) { entries.filter { ModuleCategories.of(it).onHub() == category } }
    val sorted = remember(shelf, sort) {
        when (sort) {
            ShelfSort.Yours -> shelf
            ShelfSort.Name -> shelf.sortedBy { it.module.info.name.lowercase() }
            ShelfSort.Recent -> shelf.sortedByDescending { it.installedAt ?: it.addedAt ?: 0L }
            ShelfSort.Updates -> shelf.sortedByDescending { it.update != null }
        }
    }

    SubSettingsScaffold(
        title = stringResource(category.label),
        onBack = { navController.navigateUp() },
    ) {
        BackHandler(enabled = sorting) { sorting = false }
        if (category == ModuleCategory.Packs) {
            PackShelf(packs, entries, viewModel, onOpen = open, onRemove = { removingPack = it })
            Spacer(Modifier.height(12.dp))
            DashedSlot(stringResource(R.string.byos_import_pack), onClick = findMore, compact = packs.isNotEmpty())
        } else {
            if (shelf.size > 1) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LabChips(
                        chips = listOf(
                            LabChip(ShelfSort.Yours.name, stringResource(R.string.shelf_sort_yours)),
                            LabChip(ShelfSort.Name.name, stringResource(R.string.shelf_sort_name)),
                            LabChip(ShelfSort.Recent.name, stringResource(R.string.shelf_sort_recent)),
                            LabChip(ShelfSort.Updates.name, stringResource(R.string.shelf_sort_updates)),
                        ),
                        selectedKey = sort.name,
                        onSelect = { key -> sort = ShelfSort.valueOf(key); sorting = false },
                        modifier = Modifier.weight(1f),
                    )
                    AnimatedVisibility(sorting && sort == ShelfSort.Yours, enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            stringResource(R.string.done),
                            fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Black, maxLines = 1,
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                                .clickable { sorting = false }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            if (shelf.isEmpty()) {
                DashedSlot(stringResource(R.string.shelf_empty), onClick = findMore)
            } else {
                ModuleList(
                    sorted,
                    onOpen = open,
                    onRemove = { removing = it },
                    onReorder = { ids -> if (sort == ShelfSort.Yours) viewModel.reorder(ids, looks = category == ModuleCategory.Looks) },
                    updating = updating,
                    onUpdate = { entry -> scope.launch { context.updateModule(viewModel, entry) } },
                    sorting = sorting && sort == ShelfSort.Yours,
                    onStartSorting = { if (sort == ShelfSort.Yours) sorting = true },
                )
                Spacer(Modifier.height(12.dp))
                DashedSlot(stringResource(R.string.modules_add_more), onClick = findMore, compact = true)
            }
        }
        Spacer(Modifier.height(120.dp))
    }

    removing?.let { entry -> RemoveModuleDialog(entry, onDone = { removing = null }, onConfirm = { viewModel.remove(entry.id) }) }
    removingPack?.let { pack -> RemovePackDialog(pack, viewModel, onDone = { removingPack = null }) }
}

// every pack with the providers it brought folded under it
@Composable
private fun PackShelf(
    packs: List<InstalledPackInfo>,
    entries: List<ModuleEntry>,
    viewModel: ModulesViewModel,
    onOpen: (ModuleEntry) -> Unit,
    onRemove: (InstalledPackInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        packs.forEach { pack ->
            val providers = entries.filter { (it.origin as? ModuleOrigin.Pack)?.packId == pack.packId }
            // the pack is on while any provider in it is, so its switch agrees with the rows under it
            InstalledPackCard(
                pack = pack,
                on = providers.any { it.enabled },
                onToggle = { viewModel.setPackEnabled(pack.packId, it) },
                onRemove = { onRemove(pack) },
            )
            providers.forEach { entry -> ProviderRow(entry, onClick = { onOpen(entry) }) }
        }
    }
}

@Composable
private fun ProviderRow(entry: ModuleEntry, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 22.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModuleLogo(entry.id, entry.module.info.name, size = 28, art = entry.icon)
        Spacer(Modifier.width(10.dp))
        Text(entry.module.info.name, fontFamily = InterFontFamily, fontSize = 14.sp, color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.weight(1f))
        FlairRow(com.mochyy.mochymusic.modules.ModuleFlairs.of(entry).take(1), small = true)
    }
}

@Composable
private fun RemoveModuleDialog(entry: ModuleEntry, onDone: () -> Unit, onConfirm: () -> Unit) {
    ActionPromptDialog(
        title = stringResource(R.string.module_remove_title, entry.module.info.name),
        onDismiss = onDone,
        onCancel = onDone,
        onConfirm = {
            onConfirm()
            onDone()
        },
    ) {
        Text(stringResource(R.string.module_remove_body), fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun RemovePackDialog(pack: InstalledPackInfo, viewModel: ModulesViewModel, onDone: () -> Unit) {
    val added = remember(pack.packId) { viewModel.packModuleCount(pack.packId) }
    var withModules by remember(pack.packId) { mutableStateOf(false) }
    ActionPromptDialog(
        title = stringResource(R.string.module_remove_title, pack.name),
        onDismiss = onDone,
        onCancel = onDone,
        onConfirm = {
            viewModel.removePack(pack.packId, withModules)
            onDone()
        },
    ) {
        Text(stringResource(R.string.module_remove_body), fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp)
        // the modules it brought are theirs to keep unless they say otherwise
        if (added > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text(
                    pluralStringResource(R.plurals.modules_pack_remove_modules, added, added),
                    fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                AppSwitch(checked = withModules, onCheckedChange = { withModules = it })
            }
        }
    }
}
