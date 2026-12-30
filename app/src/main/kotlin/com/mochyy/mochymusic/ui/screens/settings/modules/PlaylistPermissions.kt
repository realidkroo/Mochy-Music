package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import com.mochyy.mochymusic.ui.component.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.bridge.BridgedModule
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.ModuleOrigin
import com.mochyy.mochymusic.modules.libexpose.PlaylistGrants
import com.mochyy.mochymusic.modules.libexpose.canExpose

@Composable
internal fun PlaylistPermissions(entry: ModuleEntry) {
    val pack = entry.origin as? ModuleOrigin.Pack ?: return
    if ((entry.module as? BridgedModule)?.supportsLibExpose != true) return
    var open by remember(entry.module) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.libexpose_title)) }
    if (!open) return

    val context = LocalContext.current
    val database = LocalDatabase.current
    val grants = remember(entry.module) { PlaylistGrants(context, pack, entry.id) }
    val playlists by remember(database) { database.playlistsByNameAsc() }.collectAsState(initial = emptyList())
    val choices = playlists.filter { it.playlist.canExpose() }
    var startup by remember(grants) { mutableStateOf(grants.startup) }

    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.libexpose_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                item {
                    Text(stringResource(R.string.libexpose_explain, entry.module.info.name))
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.libexpose_startup), Modifier.weight(1f))
                        AppSwitch(checked = startup, onCheckedChange = {
                            grants.startup = it
                            startup = it
                        })
                    }
                    if (choices.isEmpty()) Text(stringResource(R.string.libexpose_empty))
                }
                items(choices, key = { it.id }) { playlist ->
                    var level by remember(grants, playlist.id) { mutableIntStateOf(grants.level(playlist.id)) }
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(playlist.title, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = level > 0, onCheckedChange = {
                                level = if (it) 1 else 0
                                grants.grant(playlist.id, level)
                            })
                            Text(stringResource(R.string.libexpose_read))
                            Checkbox(checked = level == 2, enabled = level > 0, onCheckedChange = {
                                level = if (it) 2 else 1
                                grants.grant(playlist.id, level)
                            })
                            Text(stringResource(R.string.libexpose_edit))
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                grants.clear()
                open = false
            }) { Text(stringResource(R.string.libexpose_revoke)) }
        },
        confirmButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.ok)) }
        },
    )
}
