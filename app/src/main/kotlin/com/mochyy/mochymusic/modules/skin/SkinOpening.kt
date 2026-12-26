// the scene a look plays around mochy's mark as the app opens (docs/notes/overlays.md)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class SkinOpening(
    val seconds: Float,
    val sky: List<Color>,
    val layers: List<OpeningLayer>,
    /** how often it plays: always, daily or off, or the setting that says so */
    val plays: String,
    val playsKey: String?,
)

/** one picture of the scene and how it moves; [onMark] places it on mochy's mark, else on the screen */
@Immutable
data class OpeningLayer(
    val art: String,
    val front: Boolean,
    val onMark: Boolean,
    val width: Float,
    /** screens get wider than phones, a picture stops growing here, in dp */
    val widest: Float,
    val anchorY: Float,
    val keys: List<OpeningKey>,
)

/** where a picture is at one moment, 0 to 1 through the scene; x and y in screens, or in marks */
@Immutable
data class OpeningKey(val at: Float, val x: Float, val y: Float, val scale: Float, val turn: Float, val alpha: Float, val ease: OpeningEase)

enum class OpeningEase { Linear, In, Out, InOut, Bounce, Spring }
