// the modules a pack brings, on its add sheet: one switch each, and the reason when one can't come along

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.pack.BundledModule
import com.mochyy.mochymusic.pack.PackModuleEntry
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.screens.search.SearchColors

/** says why a bundled module zip was turned down, in words the app can show */
internal fun plainBundledProblem(context: Context, reason: String): String = when {
    reason == "File not found" -> context.getString(R.string.final_pack_bundled_not_found)
    reason == "It's bigger than 40 MB" -> context.getString(R.string.final_pack_bundled_too_big)
    reason == "It isn't a readable zip" -> context.getString(R.string.final_pack_bundled_not_zip)
    reason == "It has too many files" -> context.getString(R.string.final_pack_bundled_too_many_files)
    reason.startsWith("It has an unsafe file path: ") ->
        context.getString(R.string.final_pack_bundled_unsafe_path, reason.removePrefix("It has an unsafe file path: "))
    reason.startsWith("It has code or another archive inside: ") ->
        context.getString(R.string.final_pack_bundled_code_inside, reason.removePrefix("It has code or another archive inside: "))
    reason == "It unpacks to more than 160 MB" -> context.getString(R.string.final_pack_bundled_unpacks_too_big)
    reason == "Its manifest.json is too big" -> context.getString(R.string.final_pack_bundled_manifest_too_big)
    reason == "Its manifest.json isn't valid json" -> context.getString(R.string.final_pack_bundled_manifest_invalid)
    reason == "It has no manifest.json" -> context.getString(R.string.final_pack_bundled_no_manifest)
    reason.startsWith("It brings code of its own") -> context.getString(R.string.final_pack_bundled_brings_code)
    reason.startsWith("It brings a server link") -> context.getString(R.string.final_pack_bundled_brings_link)
    else -> reason
}

/** why a bundled module can't be picked right now, or null when it can */
internal fun bundledProblem(context: Context, module: BundledModule, storeReady: Boolean, isTaken: (String?) -> Boolean): String? {
    module.problem?.let { return plainBundledProblem(context, it) }
    return when {
        isTaken(module.entry.moduleId) -> context.getString(R.string.pack_module_have_it)
        module.entry.isStore && !storeReady -> context.getString(R.string.pack_module_store_signed_out)
        else -> null
    }
}

@Composable
internal fun PackBundledList(
    bundled: List<BundledModule>,
    problems: Map<PackModuleEntry, String?>,
    chosen: Set<PackModuleEntry>,
    onToggle: (PackModuleEntry, Boolean) -> Unit,
) {
    if (bundled.isEmpty()) return
    Spacer(Modifier.height(10.dp))
    Text(
        pluralStringResource(R.plurals.modules_pack_brings, bundled.size, bundled.size),
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
    bundled.forEach { module ->
        val problem = problems[module.entry]
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(module.entry.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    problem ?: stringResource(if (module.entry.isStore) R.string.modules_pack_module_from_store else R.string.modules_pack_module_in_pack),
                    color = if (problem != null) Color(0xFFFFB340) else SearchColors.Secondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            AppSwitch(
                checked = problem == null && module.entry in chosen,
                onCheckedChange = { on -> onToggle(module.entry, on) },
                enabled = problem == null,
            )
        }
    }
}
