// the little favourite star, drawn once as a path and moved about

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// five points round a circle one unit wide, made on the first draw
private val UnitStar by lazy {
    Path().apply {
        repeat(10) { step ->
            val reach = if (step % 2 == 0) 1f else 0.45f
            val turn = -PI / 2 + step * PI / 5
            val x = (cos(turn) * reach).toFloat()
            val y = (sin(turn) * reach).toFloat()
            if (step == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

internal fun DrawScope.drawStar(center: Offset, radius: Float, color: Color) {
    translate(center.x, center.y) {
        scale(radius, radius, pivot = Offset.Zero) { drawPath(UnitStar, color) }
    }
}

@Composable
internal fun FavouriteMark(size: Dp) {
    Spacer(Modifier.size(size).drawBehind { drawStar(Offset(this.size.width / 2f, this.size.height / 2f), this.size.minDimension / 2f, FavouriteStar) })
}
