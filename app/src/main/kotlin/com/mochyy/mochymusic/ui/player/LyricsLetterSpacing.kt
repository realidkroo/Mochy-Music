// LyricsLetterSpacing.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

// android draws joined letters (arabic...) without letter spacing but still counts it when it wraps, so a tightened line looked too wide and lost its last word to a new row
internal fun TextStyle.spacedFor(text: CharSequence) =
    if (hasJoinedLetters(text)) copy(letterSpacing = 0.sp) else this

internal fun hasJoinedLetters(text: CharSequence): Boolean =
    text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
