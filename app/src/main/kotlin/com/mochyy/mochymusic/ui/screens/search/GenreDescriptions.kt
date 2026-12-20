// GenreDescriptions.kt

package com.mochyy.mochymusic.ui.screens.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R

private val Descriptions: Map<String, Int> = mapOf(
    "chill" to R.string.sweep_ui1_genre_chill,
    "commute" to R.string.sweep_ui1_genre_commute,
    "energize" to R.string.sweep_ui1_genre_energize,
    "feel good" to R.string.sweep_ui1_genre_feel_good,
    "focus" to R.string.sweep_ui1_genre_focus,
    "gaming" to R.string.sweep_ui1_genre_gaming,
    "party" to R.string.sweep_ui1_genre_party,
    "romance" to R.string.sweep_ui1_genre_romance,
    "sad" to R.string.sweep_ui1_genre_sad,
    "sleep" to R.string.sweep_ui1_genre_sleep,
    "workout" to R.string.sweep_ui1_genre_workout,
    "african" to R.string.sweep_ui1_genre_african,
    "arabic" to R.string.sweep_ui1_genre_arabic,
    "blues" to R.string.sweep_ui1_genre_blues,
    "bollywood & indian" to R.string.sweep_ui1_genre_bollywood_indian,
    "country" to R.string.sweep_ui1_genre_country,
    "dance & electronic" to R.string.sweep_ui1_genre_dance_electronic,
    "decades" to R.string.sweep_ui1_genre_decades,
    "family" to R.string.sweep_ui1_genre_family,
    "folk & acoustic" to R.string.sweep_ui1_genre_folk_acoustic,
    "hip hop" to R.string.sweep_ui1_genre_hip_hop,
    "indie & alternative" to R.string.sweep_ui1_genre_indie_alternative,
    "j-pop" to R.string.sweep_ui1_genre_j_pop,
    "jazz" to R.string.sweep_ui1_genre_jazz,
    "k-pop" to R.string.sweep_ui1_genre_k_pop,
    "latin" to R.string.sweep_ui1_genre_latin,
    "metal" to R.string.sweep_ui1_genre_metal,
    "pop" to R.string.sweep_ui1_genre_pop,
    "r&b & soul" to R.string.sweep_ui1_genre_rnb_soul,
    "reggae" to R.string.sweep_ui1_genre_reggae,
    "rock" to R.string.sweep_ui1_genre_rock,
    "soundtracks & musicals" to R.string.sweep_ui1_genre_soundtracks_musicals,
)

@Composable
fun genreDescription(title: String): String {
    if (title.isBlank()) return ""
    val key = title.lowercase()
        .replace("&amp;", "&")
        .replace("-", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    Descriptions[key]?.let { return stringResource(it) }

    Descriptions.entries
        .firstOrNull { (candidate, _) -> key.startsWith(candidate) || candidate.startsWith(key) }
        ?.let { return stringResource(it.value) }

    return stringResource(R.string.sweep_ui1_genre_fallback, title)
}
