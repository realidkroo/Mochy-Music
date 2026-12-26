// Utils.kt

package com.mochyy.mochymusic.utils
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable

fun reportException(throwable: Throwable) {
    throwable.printStackTrace()
}

// cached analytic rounded shapes avoid per row path outlines and hardware stencil attachments
private val DefaultListSingleShape by squarable { RoundedCornerShape(24.dp) }
private val DefaultListTopShape by squarable { RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp) }
private val DefaultListBottomShape by squarable { RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp) }

fun listItemShape(index: Int, count: Int, radius: Dp = 24.dp): Shape {
    if (radius == 24.dp) {
        return when {
            count == 1 -> DefaultListSingleShape
            index == 0 -> DefaultListTopShape
            index == count - 1 -> DefaultListBottomShape
            else -> RectangleShape
        }
    }
    return when {
        count == 1 -> RoundedCornerShape(radius)
        index == 0 -> RoundedCornerShape(topStart = radius, topEnd = radius)
        index == count - 1 -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        else -> RectangleShape
    }
}
