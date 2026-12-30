package com.mochyy.mochymusic.ui.screens.navidrome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchField
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NavidromeFilterSheet(
    songs: List<NavidromeSong>,
    initial: SongFilters,
    loading: Boolean,
    close: () -> Unit,
    apply: (SongFilters) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var page by remember { mutableStateOf<Facet?>(null) }
    val facet = page
    val invalid = (draft.yearFrom ?: 0) > (draft.yearTo ?: Int.MAX_VALUE) ||
        (draft.secondsFrom ?: 0) > (draft.secondsTo ?: Int.MAX_VALUE)
    ModalBottomSheet(onDismissRequest = close, containerColor = SearchColors.Tile, contentColor = SearchColors.Primary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        BackHandler(facet != null && !invalid) { page = null }
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.84f).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (facet != null) IconButton(onClick = { page = null }, enabled = !invalid) {
                    Icon(painterResource(R.drawable.arrow_back), "All filters")
                }
                Text(facet?.label ?: "Filters", Modifier.weight(1f).padding(start = 8.dp), fontWeight = FontWeight.Bold, fontSize = 21.sp)
                TextButton(onClick = {
                    draft = if (facet == null) SongFilters() else draft.clear(facet)
                }) { Text(if (facet == null) "Clear all" else "Clear") }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (facet == null) {
                LazyColumn(Modifier.weight(1f)) {
                    items(Facet.entries) { choice ->
                        Row(Modifier.fillMaxWidth().clickable { page = choice }
                            .padding(horizontal = SearchHorizontalPadding, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(choice.label)
                            Text(draft.summary(choice), Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = SearchColors.Secondary, fontSize = 13.sp)
                            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp))
                        }
                    }
                }
            } else key(facet) {
                var query by remember { mutableStateOf(TextFieldValue()) }
                val choices by produceState<List<String>?>(null, songs) {
                    value = withContext(Dispatchers.Default) { facetOptions(facet, songs) }
                }
                val options by produceState(emptyList<String>(), choices, query.text) {
                    value = withContext(Dispatchers.Default) { choices.orEmpty().filter { it.contains(query.text.trim(), true) } }
                }
                if (facet in listOf(Facet.Artist, Facet.Album, Facet.Genre, Facet.Format)) {
                    SearchField(query, { query = it }, {}, "Find ${facet.label.lowercase()}",
                        Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 8.dp))
                }
                LazyColumn(Modifier.weight(1f)) {
                    if (facet == Facet.Year || facet == Facet.Duration) item {
                        val year = facet == Facet.Year
                        Column(Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 10.dp)) {
                            Text(if (year) "Custom year range" else "Custom range in seconds", color = SearchColors.Secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(true, false).forEach { start ->
                                    val number = when {
                                        year -> if (start) draft.yearFrom else draft.yearTo
                                        start -> draft.secondsFrom
                                        else -> draft.secondsTo
                                    }
                                    OutlinedTextField(number?.toString().orEmpty(), { input ->
                                        if (input.length <= 6 && input.all(Char::isDigit)) {
                                            val n = input.toIntOrNull()
                                            val base = draft.copy(choices = draft.choices - facet)
                                            draft = when {
                                                year && start -> base.copy(yearFrom = n)
                                                year -> base.copy(yearTo = n)
                                                start -> base.copy(secondsFrom = n)
                                                else -> base.copy(secondsTo = n)
                                            }
                                        }
                                    }, Modifier.weight(1f), label = { Text(if (start) "From" else "To") }, singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = invalid)
                                }
                            }
                            if (invalid) Text("Enter the smaller value first", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (choices != null && options.isEmpty()) item {
                        Text("No matching options", Modifier.padding(SearchHorizontalPadding), color = SearchColors.Secondary)
                    }
                    items(options, key = { it }) { value ->
                        val selected = value in draft.choices[facet].orEmpty()
                        Row(Modifier.fillMaxWidth().clickable {
                            val base = if (facet == Facet.Year || facet == Facet.Duration)
                                draft.clear(facet).copy(choices = draft.choices) else draft
                            draft = base.toggle(facet, value)
                        }.padding(horizontal = SearchHorizontalPadding, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(selected, onCheckedChange = null)
                            Text(value, Modifier.padding(start = 14.dp))
                        }
                    }
                }
            }
            Button({ apply(draft) }, enabled = !invalid,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 10.dp)) {
                Text("Apply filters")
            }
        }
    }
}

internal fun SongFilters.clear(facet: Facet): SongFilters {
    val base = copy(choices = choices - facet)
    return when (facet) {
        Facet.Year -> base.copy(yearFrom = null, yearTo = null)
        Facet.Duration -> base.copy(secondsFrom = null, secondsTo = null)
        else -> base
    }
}

internal fun SongFilters.summary(facet: Facet): String = when {
    facet == Facet.Year && (yearFrom != null || yearTo != null) -> "${yearFrom ?: "…"}–${yearTo ?: "…"}"
    facet == Facet.Duration && (secondsFrom != null || secondsTo != null) -> "${secondsFrom ?: "…"}–${secondsTo ?: "…"} sec"
    else -> choices[facet].orEmpty().joinToString(limit = 2)
}
