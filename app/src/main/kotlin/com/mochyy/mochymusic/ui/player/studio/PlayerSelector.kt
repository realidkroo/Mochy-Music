package com.mochyy.mochymusic.ui.player.studio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.LockScreenStyle
import com.mochyy.mochymusic.constants.LockScreenStyleKey
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.lockscreen.FlagshipLockScreen
import com.mochyy.mochymusic.ui.player.lockscreen.IosCardLockScreen
import com.mochyy.mochymusic.ui.player.lockscreen.LockScreenController
import com.mochyy.mochymusic.ui.player.lockscreen.ModuleLockScreenContent
import com.mochyy.mochymusic.ui.player.lockscreen.OffLockScreenCard
import com.mochyy.mochymusic.ui.player.lockscreen.TurntableLockScreen
import com.mochyy.mochymusic.ui.player.styles.AlternatePlayerStyle
import com.mochyy.mochymusic.ui.player.styles.LocalModuleStyle
import com.mochyy.mochymusic.ui.player.styles.StyleActions
import com.mochyy.mochymusic.utils.rememberEnumPreference
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.lookFill
import com.mochyy.mochymusic.ui.utils.isTvLayout
import com.mochyy.mochymusic.ui.utils.stableStatusBars

// a card a row above the one in view is gone: it fades as it slides up out of the way
private fun rowLeaving(row: Int, rowPosition: Float): Float = (1f - (rowPosition - row)).coerceIn(0f, 1f)

// the live card's own variants fade as the cards grow back into the player, or they'd slide down across it
private fun variantFade(column: Int, row: Int, studio: PlayerStudioState, e: Float): Float =
    if (column == studio.liveColumn && row != studio.liveRow) ease((e - 0.35f) / 0.5f) else 1f

/** the selector's geometry at progress [e] (0 the full player, 1 cards) on a [w] x [h] screen */
internal class CardGeometry(val e: Float, val w: Float, val h: Float, gapPx: Float) {
    val scale = 1f + (cardScaleFor(w, h) - 1f) * e
    val stride = w * scale + gapPx
    val centerY = h / 2f + (cardCenterYFor(w, h) * h - h / 2f) * e
    val cardW = w * scale
    val cardH = h * scale
    // a column's variants sit one card and a gap apart, top to bottom
    val strideY = h * scale + gapPx
    fun centerX(page: Int, position: Float) = w / 2f + (page - position) * stride
    fun centerY(row: Int, rowPosition: Float) = centerY + (row - rowPosition) * strideY
    fun visible(page: Int, position: Float) = abs(centerX(page, position) - w / 2f) < w / 2f + cardW / 2f
    fun visibleY(row: Int, rowPosition: Float) = abs(centerY(row, rowPosition) - h / 2f) < h / 2f + cardH / 2f
}

// caches quantized rounded shapes so swiping at constant corner radius allocates nothing and avoids rebuilding clip paths every frame
private val SelectorCornerShapes = android.util.SparseArray<CornerBasedShape>()

private fun cachedCornerShape(radiusPx: Float): CornerBasedShape {
    // a square theme's shape is one shared object anyway, and caching it would keep it after the theme goes
    if (LookShapes.square) return RoundedCornerShape(0)
    // kept by the corner it ends up with, so the rounding slider never brings back an old one
    val key = (radiusPx.coerceAtLeast(0f) * LookShapes.roundness * 2f).roundToInt()
    return SelectorCornerShapes.get(key) ?: androidx.compose.foundation.shape.RoundedCornerShape(key / 2f).also { SelectorCornerShapes.put(key, it) }
}

// applies the selector card transform to the live player sheet, the player shrinks into the card of the style it's showing which follows the selector's scroll, and the backgrounds box shrinks it the same way into a box higher up
fun Modifier.studioSheetLayer(studio: PlayerStudioState): Modifier = graphicsLayer {
    // under the middle part's still, nothing of the live player needs drawing
    if (studio.sheetCovered) {
        alpha = 0f
        return@graphicsLayer
    }
    val e = studio.selector.value
    val b = studio.backdrop.value * studio.cover.value
    if (e <= 0.0005f && b <= 0.0005f) return@graphicsLayer
    val w = size.width
    val h = size.height
    val gap = CardGap.toPx()
    var scale = 1f
    var tx = 0f
    var ty = 0f
    var corner = 0f
    if (e > 0.0005f) {
        val g = CardGeometry(e, w, h, gap)
        scale = g.scale
        val column = studio.liveColumn
        val rowPosition = studio.rows(column).value
        tx = g.centerX(column, studio.page.value) - w / 2f
        ty = g.centerY(studio.liveRow, rowPosition) - h / 2f
        // scrolled past it, it fades away upward instead of hanging behind the header; fades out in lock screen selector mode
        val leaving = rowLeaving(studio.liveRow, rowPosition) * (1f - studio.lockMode.value).coerceIn(0f, 1f)
        if (leaving < 1f) alpha = leaving
        corner = CardCorner.toPx() * e.coerceIn(0f, 1f)
    }
    if (b > 0.0005f) {
        val s = 1f + (BoxScale - 1f) * b
        scale *= s
        // the live box sits where the applied background is among the boxes being swiped through
        tx += (studio.backdropCommitted - studio.backdropPage.value) * (w * s + gap)
        ty += (BoxCenterY * h - h / 2f) * b
        corner = maxOf(corner, BoxCorner.toPx() * b.coerceIn(0f, 1f))
    }
    scaleX = scale
    scaleY = scale
    translationX = tx
    translationY = ty
    // the shape is in the layer's own (unscaled) units
    shape = cachedCornerShape(corner / scale.coerceAtLeast(0.01f))
    clip = true
}

// the player selector: every style as a card, the live player one of them, the flagship's older layouts stacked under it, and a top-right pill switching to the matching lock screen selector
@Composable
fun PlayerSelectorOverlay(
    studio: PlayerStudioState,
    styles: List<PlayerStyle>,
    // a style index, and how fast the cards were sinking when a swipe down set it
    onSet: (Int, Float) -> Unit,
    /** the editor for the focused style (its index) */
    onEdit: (Int) -> Unit,
    /** optional editor callback when editing a lock screen style (style + optional custom module) */
    onEditLock: ((LockScreenStyle, ModuleStyle?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shown by remember(studio) { derivedStateOf { studio.selector.value > 0.0005f || studio.stage == StudioStage.SELECTOR } }
    if (!shown) return
    val active = studio.stage == StudioStage.SELECTOR
    if (active) BackHandler { studio.back() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onTv = isTvLayout()
    val density = LocalDensity.current
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val previewActions = remember { StyleActions(onOtherMenu = {}, onEditPlayer = {}) }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentOnSet by rememberUpdatedState(onSet)

    // ---- player selector columns & focus ----
    val columnCount = if (studio.columns.isEmpty()) styles.size else studio.columns.size
    val lastColumn = columnCount - 1
    val focusedColumn by remember(studio, columnCount) {
        derivedStateOf { studio.page.value.roundToInt().coerceIn(0, lastColumn) }
    }
    val focused by remember(studio, columnCount) {
        derivedStateOf {
            val column = focusedColumn
            val row = studio.rows(column).value.roundToInt().coerceIn(0, studio.rowCount(column) - 1)
            studio.styleAt(column, row).coerceIn(0, styles.lastIndex)
        }
    }

    // ---- lock screen selector state, columns & focus (exact mirror of player selector) ----
    val (currentLockStyle, onLockStyleChange) = rememberEnumPreference(LockScreenStyleKey, LockScreenStyle.OFF)
    val moduleLockStyles = if (onTv) emptyList() else ActiveSkin.lockStyles
    val ownLockStyles = remember { listOf(LockScreenStyle.FLAGSHIP, LockScreenStyle.IOS_CARD, LockScreenStyle.TURNTABLE, LockScreenStyle.OFF) }
    val firstModuleLockStyle = ownLockStyles.size
    val lockStyles = remember(ownLockStyles, moduleLockStyles.size) {
        ownLockStyles + List(moduleLockStyles.size) { LockScreenStyle.MODULE }
    }
    val lockColumns = remember(moduleLockStyles, ownLockStyles) {
        val ownCols = LockScreenStyle.selectorColumns.map { col -> col.map { ownLockStyles.indexOf(it) }.filter { it >= 0 } }.filter { it.isNotEmpty() }
        val modCols = moduleLockStyles.withIndex().groupBy({ it.value.group }, { firstModuleLockStyle + it.index }).values.toList()
        modCols + ownCols
    }
    val lockColumnCount = lockColumns.size.coerceAtLeast(1)
    val lastLockColumn = lockColumnCount - 1
    val lockPage = remember(scope) { Motion(scope) }
    val lockRowMotions = remember(scope) { HashMap<Int, Motion>() }
    fun lockRows(col: Int): Motion = lockRowMotions.getOrPut(col) { Motion(scope) }
    fun lockRowCount(col: Int): Int = lockColumns.getOrNull(col)?.size ?: 1
    fun lockStyleAt(col: Int, row: Int): Int =
        lockColumns.getOrNull(col)?.let { it.getOrNull(row.coerceIn(0, it.lastIndex)) } ?: col
    fun lockColumnOf(index: Int): Int = lockColumns.indexOfFirst { index in it }.takeIf { it >= 0 } ?: 0
    fun lockRowOf(index: Int): Int = lockColumns.getOrNull(lockColumnOf(index))?.indexOf(index)?.coerceAtLeast(0) ?: 0

    // when entering lock screen selector mode, land on the currently active lock screen style (or Flagship if currently Off)
    LaunchedEffect(studio.selectorLockMode, lockColumns, currentLockStyle) {
        if (!studio.selectorLockMode) return@LaunchedEffect
        val targetIndex = when (currentLockStyle) {
            LockScreenStyle.MODULE -> {
                val picked = ActiveSkin.lockStyle
                val modIdx = picked?.let { moduleLockStyles.indexOfFirst { s -> s.key == it.key } }?.takeIf { it >= 0 } ?: 0
                if (moduleLockStyles.isNotEmpty()) firstModuleLockStyle + modIdx else ownLockStyles.indexOf(LockScreenStyle.FLAGSHIP)
            }
            LockScreenStyle.OFF -> ownLockStyles.indexOf(LockScreenStyle.FLAGSHIP).coerceAtLeast(0)
            else -> ownLockStyles.indexOf(currentLockStyle).coerceAtLeast(0)
        }
        val col = lockColumnOf(targetIndex)
        val row = lockRowOf(targetIndex)
        lockPage.value = col.toFloat()
        lockColumns.indices.forEach { c -> lockRows(c).value = if (c == col) row.toFloat() else 0f }
    }

    val focusedLockColumn by remember(lockPage, lastLockColumn) {
        derivedStateOf { lockPage.value.roundToInt().coerceIn(0, lastLockColumn) }
    }
    val focusedLock by remember(lockPage, lockColumns, lockStyles) {
        derivedStateOf {
            val col = focusedLockColumn
            val row = lockRows(col).value.roundToInt().coerceIn(0, (lockRowCount(col) - 1).coerceAtLeast(0))
            lockStyleAt(col, row).coerceIn(0, lockStyles.lastIndex)
        }
    }

    val needsLockPermission = remember(context) { mutableStateOf(LockScreenController.needsLockScreenPermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        needsLockPermission.value = LockScreenController.needsLockScreenPermission(context)
    }

    val commitLockStyle: (Int) -> Unit = { index ->
        val pickedStyle = lockStyles.getOrNull(index) ?: LockScreenStyle.OFF
        if (pickedStyle == LockScreenStyle.MODULE) {
            moduleLockStyles.getOrNull(index - firstModuleLockStyle)?.let { ActiveSkin.pickLock(it.key) }
        }
        onLockStyleChange(pickedStyle)
        studio.switchLockMode(false)
    }
    val currentCommitLock by rememberUpdatedState(commitLockStyle)
    val inLockMode = studio.selectorLockMode

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val gapPx = with(density) { CardGap.toPx() }
        fun geometry() = CardGeometry(studio.selector.value, w, h, gapPx)
        // where the cards sit once the selector is up: the dots and the buttons hang under them
        val restingBottomPx = CardGeometry(1f, w, h, gapPx).let { it.centerY + it.cardH / 2f }
        // the band the cards own for taps: under the header, above the dots and the buttons
        val cardsTopPx = with(density) { (statusTop + 50.dp).toPx() }
        val cardsBottomPx = restingBottomPx + with(density) { 18.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!active) Modifier else Modifier.pointerInput(inLockMode, columnCount, lockColumnCount, w, h, cardsTopPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val tracker = VelocityTracker()
                            tracker.addPointerInputChange(down)

                            if (inLockMode) {
                                val column = focusedLockColumn
                                val rows = lockRows(column)
                                val caught = lockPage.settling || rows.settling
                                lockPage.stop()
                                rows.stop()
                                val startPage = lockPage.value
                                val startRow = rows.value
                                val lastRow = (lockRowCount(column) - 1).coerceAtLeast(0)
                                var dx = 0f
                                var dy = 0f
                                var mode = 0
                                var released = false
                                val resting = CardGeometry(1f, w, h, gapPx)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        released = true
                                        break
                                    }
                                    val delta = change.positionChangeIgnoreConsumed()
                                    dx += delta.x
                                    dy += delta.y
                                    tracker.addPointerInputChange(change)
                                    if (mode == 0 && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                                        mode = if (abs(dx) >= abs(dy)) 1 else 2
                                    }
                                    if (mode == 1) {
                                        change.consume()
                                        val raw = startPage - dx / resting.stride
                                        lockPage.value = when {
                                            raw < 0f -> raw * 0.3f
                                            raw > lastLockColumn -> lastLockColumn + (raw - lastLockColumn) * 0.3f
                                            else -> raw
                                        }
                                    } else if (mode == 2) {
                                        change.consume()
                                        val raw = startRow - dy / resting.strideY
                                        rows.value = when {
                                            raw < 0f -> raw * 0.3f
                                            raw > lastRow -> lastRow + (raw - lastRow) * 0.3f
                                            else -> raw
                                        }
                                    }
                                }
                                val velocity = tracker.calculateVelocity()
                                fun settleLockPage() {
                                    if (abs(lockPage.value - column) > 0.0005f) lockPage.animateTo(column.toFloat())
                                }
                                when (mode) {
                                    0 -> if (released) {
                                        if (caught) {
                                            lockPage.animateTo(lockPage.value.roundToInt().coerceIn(0, lastLockColumn).toFloat())
                                            rows.animateTo(rows.value.roundToInt().coerceIn(0, lastRow).toFloat())
                                            return@awaitEachGesture
                                        }
                                        val tap = down.position
                                        if (tap.y < cardsTopPx || tap.y > cardsBottomPx) return@awaitEachGesture
                                        val position = lockPage.value
                                        val tappedColumn = (position + (tap.x - w / 2f) / resting.stride).roundToInt()
                                        if (tappedColumn !in 0..lastLockColumn) return@awaitEachGesture
                                        val rowPosition = lockRows(tappedColumn).value
                                        val tappedRow = (rowPosition + (tap.y - resting.centerY) / resting.strideY).roundToInt()
                                        if (tappedRow !in 0 until lockRowCount(tappedColumn)) return@awaitEachGesture
                                        val onCard = abs(tap.x - resting.centerX(tappedColumn, position)) < resting.cardW / 2f &&
                                            abs(tap.y - resting.centerY(tappedRow, rowPosition)) < resting.cardH / 2f
                                        if (!onCard || rowLeaving(tappedRow, rowPosition) < 0.5f) return@awaitEachGesture
                                        when {
                                            tappedColumn != focusedLockColumn -> lockPage.animateTo(tappedColumn.toFloat())
                                            tappedRow != rowPosition.roundToInt() -> lockRows(tappedColumn).animateTo(tappedRow.toFloat())
                                            else -> currentCommitLock(lockStyleAt(tappedColumn, tappedRow))
                                        }
                                    }
                                    1 -> {
                                        val flick = (-velocity.x / resting.stride).coerceIn(-3f, 3f)
                                        val target = (lockPage.value + flick * 0.3f).roundToInt().coerceIn(0, lastLockColumn)
                                        lockPage.animateTo(target.toFloat(), velocity = flick)
                                    }
                                    2 -> {
                                        val rowVelocity = (-velocity.y / resting.strideY).coerceIn(-4f, 4f)
                                        val position = rows.value
                                        val target = when {
                                            rowVelocity > 0.35f -> maxOf(ceil(position), (position + rowVelocity * 0.25f).roundToInt().toFloat())
                                            rowVelocity < -0.35f -> minOf(floor(position), (position + rowVelocity * 0.25f).roundToInt().toFloat())
                                            else -> position.roundToInt().toFloat()
                                        }.coerceIn(0f, lastRow.toFloat())
                                        rows.animateTo(target, velocity = rowVelocity)
                                        settleLockPage()
                                    }
                                }
                                return@awaitEachGesture
                            }

                            val column = focusedColumn
                            val rows = studio.rows(column)
                            // a touch while the cards still glide catches them, and isn't a tap on whatever was passing under it
                            val caught = studio.page.settling || rows.settling
                            studio.page.stop()
                            rows.stop()
                            val startPage = studio.page.value
                            val startRow = rows.value
                            val lastRow = studio.rowCount(column) - 1
                            var dx = 0f
                            var dy = 0f
                            var mode = 0 // 0 undecided, 1 across the columns, 2 up and down
                            var released = false
                            val resting = CardGeometry(1f, w, h, gapPx)
                            val sinkRange = h * 0.9f
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    released = true
                                    break
                                }
                                val delta = change.positionChangeIgnoreConsumed()
                                dx += delta.x
                                dy += delta.y
                                tracker.addPointerInputChange(change)
                                if (mode == 0 && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                                    mode = if (abs(dx) >= abs(dy)) 1 else 2
                                }
                                if (mode == 1) {
                                    change.consume()
                                    // past the ends it resists
                                    val raw = startPage - dx / resting.stride
                                    studio.page.value = when {
                                        raw < 0f -> raw * 0.3f
                                        raw > lastColumn -> lastColumn + (raw - lastColumn) * 0.3f
                                        else -> raw
                                    }
                                } else if (mode == 2) {
                                    change.consume()
                                    // the variants follow the finger; pulled down past the top one, the cards sink back toward the player
                                    val raw = startRow - dy / resting.strideY
                                    if (raw < 0f) {
                                        rows.value = 0f
                                        studio.selector.value = (1f + raw * resting.strideY / sinkRange).coerceIn(0f, 1f)
                                    } else {
                                        studio.selector.value = 1f
                                        rows.value = if (raw > lastRow) lastRow + (raw - lastRow) * 0.3f else raw
                                    }
                                }
                            }
                            val velocity = tracker.calculateVelocity()
                            // a column's rows can be moved while the page is caught between two columns, so it lands on one after
                            fun settlePage() {
                                if (abs(studio.page.value - column) > 0.0005f) studio.page.animateTo(column.toFloat())
                            }
                            when (mode) {
                                0 -> if (released) {
                                    if (caught) {
                                        studio.page.animateTo(studio.page.value.roundToInt().coerceIn(0, lastColumn).toFloat())
                                        rows.animateTo(rows.value.roundToInt().coerceIn(0, lastRow).toFloat())
                                        return@awaitEachGesture
                                    }
                                    val tap = down.position
                                    // the header, the dots and the buttons take their own taps, the cards behind them never see one
                                    if (tap.y < cardsTopPx || tap.y > cardsBottomPx) return@awaitEachGesture
                                    val position = studio.page.value
                                    val tappedColumn = (position + (tap.x - w / 2f) / resting.stride).roundToInt()
                                    if (tappedColumn !in 0..lastColumn) return@awaitEachGesture
                                    val rowPosition = studio.rows(tappedColumn).value
                                    val tappedRow = (rowPosition + (tap.y - resting.centerY) / resting.strideY).roundToInt()
                                    if (tappedRow !in 0 until studio.rowCount(tappedColumn)) return@awaitEachGesture
                                    val onCard = abs(tap.x - resting.centerX(tappedColumn, position)) < resting.cardW / 2f &&
                                        abs(tap.y - resting.centerY(tappedRow, rowPosition)) < resting.cardH / 2f
                                    // a card slid up out of the way has faded out, there's nothing there to tap
                                    if (!onCard || rowLeaving(tappedRow, rowPosition) < 0.5f) return@awaitEachGesture
                                    when {
                                        // a card at the side comes to the middle first, so a style never goes on by accident
                                        tappedColumn != focusedColumn -> studio.page.animateTo(tappedColumn.toFloat())
                                        // the variant peeking in comes up
                                        tappedRow != rowPosition.roundToInt() -> studio.rows(tappedColumn).animateTo(tappedRow.toFloat())
                                        // the card in view puts that style on: the player grows out of it
                                        else -> currentOnSet(studio.styleAt(tappedColumn, tappedRow), 0f)
                                    }
                                }
                                1 -> {
                                    val flick = (-velocity.x / resting.stride).coerceIn(-3f, 3f)
                                    val target = (studio.page.value + flick * 0.3f).roundToInt().coerceIn(0, lastColumn)
                                    studio.page.animateTo(target.toFloat(), velocity = flick)
                                }
                                2 -> if (studio.selector.value < 0.999f) {
                                    // the cards follow the finger down, so they keep its speed whichever way they go
                                    val sinkVelocity = -velocity.y / sinkRange
                                    val pulled = (1f - studio.selector.value) * sinkRange
                                    if (pulled > 120.dp.toPx() || velocity.y > 1_400f) {
                                        currentOnSet(studio.styleAt(column, 0), sinkVelocity)
                                    } else {
                                        studio.selector.animateTo(1f, velocity = sinkVelocity)
                                        settlePage()
                                    }
                                } else {
                                    // a quick flick moves on a variant, a slow one settles on the nearest; either way it keeps the finger's speed
                                    val rowVelocity = (-velocity.y / resting.strideY).coerceIn(-4f, 4f)
                                    val position = rows.value
                                    val target = when {
                                        rowVelocity > 0.35f -> maxOf(ceil(position), (position + rowVelocity * 0.25f).roundToInt().toFloat())
                                        rowVelocity < -0.35f -> minOf(floor(position), (position + rowVelocity * 0.25f).roundToInt().toFloat())
                                        else -> position.roundToInt().toFloat()
                                    }.coerceIn(0f, lastRow.toFloat())
                                    rows.animateTo(target, velocity = rowVelocity)
                                    settlePage()
                                }
                            }
                        }
                    }
                ),
        ) {
            // only mount player cards while player mode is visible (or crossfading)
            val showPlayerCards by remember(studio) { derivedStateOf { studio.lockMode.value < 0.995f } }
            val showLockCards by remember(studio) { derivedStateOf { studio.lockMode.value > 0.005f } }

            if (showPlayerCards) {
                val mountedIndices by remember(studio, styles, lastColumn) {
                    derivedStateOf {
                        val pos = studio.page.value
                        val focusCol = pos.roundToInt().coerceIn(0, lastColumn)
                        val minCol = focusCol - 1
                        val maxCol = focusCol + 1
                        val live = studio.livePage
                        val handoff = studio.handoff.value > 0.001f
                        buildList(6) {
                            styles.indices.forEach { index ->
                                val isLive = index == live
                                if (isLive) {
                                    if (handoff) add(index)
                                    return@forEach
                                }
                                val column = studio.columnOf(index)
                                if (column !in minCol..maxCol) return@forEach
                                val row = studio.rowOf(index)
                                val rp = studio.rows(column).value
                                val inRowWindow = if (column == focusCol) {
                                    row in floor(rp).toInt()..(floor(rp).toInt() + 1)
                                } else {
                                    row == rp.roundToInt()
                                }
                                if (inRowWindow) add(index)
                            }
                        }
                    }
                }
                mountedIndices.forEach { index ->
                    val style = styles[index]
                    val column = studio.columnOf(index)
                    val row = studio.rowOf(index)
                    val cardKey: Any = if (style == PlayerStyle.MODULE) {
                        moduleStyleAt(styles, index)?.key ?: "module:$index"
                    } else {
                        style
                    }
                    key(cardKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val g = geometry()
                                    val modeAlpha = (1f - studio.lockMode.value).coerceIn(0f, 1f)
                                    val position = studio.page.value
                                    val rowPosition = studio.rows(column).value
                                    val live = index == studio.livePage
                                    val leaving = rowLeaving(row, rowPosition) * variantFade(column, row, studio, g.e) * modeAlpha
                                    val visible = g.visible(column, position) && g.visibleY(row, rowPosition) && leaving > 0f &&
                                        (!live || studio.handoff.value > 0.001f)
                                    if (!visible) {
                                        alpha = 0f
                                        return@graphicsLayer
                                    }
                                    alpha = if (live) studio.handoff.value.coerceIn(0f, 1f) * leaving else leaving
                                    scaleX = g.scale
                                    scaleY = g.scale
                                    translationX = g.centerX(column, position) - w / 2f
                                    translationY = g.centerY(row, rowPosition) - h / 2f
                                    shape = cachedCornerShape(CardCorner.toPx() * g.e.coerceIn(0f, 1f) / g.scale.coerceAtLeast(0.01f))
                                    clip = true
                                }
                                .background(Color.Black),
                        ) {
                            when (style) {
                                PlayerStyle.FLAGSHIP -> FlagshipPreview(flagship = true)
                                PlayerStyle.TURNTABLE -> FlagshipPreview(turntable = true)
                                PlayerStyle.MODULE -> CompositionLocalProvider(LocalModuleStyle provides moduleStyleAt(styles, index)) {
                                    AlternatePlayerStyle(style = style, actions = previewActions, preview = true, modifier = Modifier.fillMaxSize())
                                }
                                else -> AlternatePlayerStyle(style = style, actions = previewActions, preview = true, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }

            if (showLockCards) {
                val mountedLockIndices by remember(lockPage, lockStyles, lockColumns, lastLockColumn) {
                    derivedStateOf {
                        val pos = lockPage.value
                        val focusCol = pos.roundToInt().coerceIn(0, lastLockColumn)
                        val minCol = focusCol - 1
                        val maxCol = focusCol + 1
                        buildList(6) {
                            lockStyles.indices.forEach { index ->
                                val column = lockColumnOf(index)
                                if (column !in minCol..maxCol) return@forEach
                                val row = lockRowOf(index)
                                val rp = lockRows(column).value
                                val inRowWindow = if (column == focusCol) {
                                    row in floor(rp).toInt()..(floor(rp).toInt() + 1)
                                } else {
                                    row == rp.roundToInt()
                                }
                                if (inRowWindow) add(index)
                            }
                        }
                    }
                }
                mountedLockIndices.forEach { index ->
                    val style = lockStyles[index]
                    val column = lockColumnOf(index)
                    val row = lockRowOf(index)
                    val modStyle = if (style == LockScreenStyle.MODULE) moduleLockStyles.getOrNull(index - firstModuleLockStyle) else null
                    val cardKey: Any = if (style == LockScreenStyle.MODULE) {
                        "lock:${modStyle?.key ?: index}"
                    } else {
                        "lock:$style"
                    }
                    key(cardKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val g = geometry()
                                    val modeAlpha = studio.lockMode.value.coerceIn(0f, 1f)
                                    val position = lockPage.value
                                    val rowPosition = lockRows(column).value
                                    val leaving = rowLeaving(row, rowPosition) * modeAlpha
                                    val visible = g.visible(column, position) && g.visibleY(row, rowPosition) && leaving > 0f
                                    if (!visible) {
                                        alpha = 0f
                                        return@graphicsLayer
                                    }
                                    alpha = leaving
                                    scaleX = g.scale
                                    scaleY = g.scale
                                    translationX = g.centerX(column, position) - w / 2f
                                    translationY = g.centerY(row, rowPosition) - h / 2f
                                    shape = cachedCornerShape(CardCorner.toPx() * g.e.coerceIn(0f, 1f) / g.scale.coerceAtLeast(0.01f))
                                    clip = true
                                }
                                .background(Color.Black),
                        ) {
                            when (style) {
                                LockScreenStyle.FLAGSHIP -> FlagshipLockScreen(preview = true, modifier = Modifier.fillMaxSize())
                                LockScreenStyle.IOS_CARD -> IosCardLockScreen(preview = true, modifier = Modifier.fillMaxSize())
                                LockScreenStyle.TURNTABLE -> TurntableLockScreen(preview = true, modifier = Modifier.fillMaxSize())
                                LockScreenStyle.MODULE -> ModuleLockScreenContent(style = modStyle, preview = true, modifier = Modifier.fillMaxSize())
                                LockScreenStyle.OFF -> OffLockScreenCard(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }

            // a hairline round every card, the live one included, and the focused column's variant dots
            Canvas(modifier = Modifier.fillMaxSize()) {
                val g = geometry()
                if (g.e < 0.02f) return@Canvas
                val e = g.e.coerceIn(0f, 1f)
                val stroke = 1.dp.toPx()
                val radius = CardCorner.toPx() * e
                val lockAlpha = studio.lockMode.value.coerceIn(0f, 1f)
                val playerAlpha = 1f - lockAlpha

                if (playerAlpha > 0.01f) {
                    val position = studio.page.value
                    styles.indices.forEach { index ->
                        val column = studio.columnOf(index)
                        val row = studio.rowOf(index)
                        val rowPosition = studio.rows(column).value
                        if (!g.visible(column, position) || !g.visibleY(row, rowPosition)) return@forEach
                        val cx = g.centerX(column, position)
                        val cy = g.centerY(row, rowPosition)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f * e * playerAlpha * rowLeaving(row, rowPosition) * variantFade(column, row, studio, e)),
                            topLeft = Offset(cx - g.cardW / 2f + stroke / 2f, cy - g.cardH / 2f + stroke / 2f),
                            size = Size(g.cardW - stroke, g.cardH - stroke),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(stroke),
                        )
                    }
                    val column = focusedColumn
                    val count = studio.rowCount(column)
                    if (count > 1) {
                        val settled = (1f - abs(position - column) * 2f).coerceIn(0f, 1f)
                        val dot = 8.dp.toPx()
                        val step = 17.dp.toPx()
                        val x = (w - g.cardW) / 4f
                        val top = g.centerY - (count - 1) * step / 2f
                        val rowPosition = studio.rows(column).value.coerceIn(0f, (count - 1).toFloat())
                        repeat(count) { i ->
                            val near = (1f - abs(rowPosition - i)).coerceIn(0f, 1f)
                            drawCircle(
                                color = Color.White.copy(alpha = (0.32f + 0.6f * near) * settled * e * playerAlpha),
                                radius = dot / 2f,
                                center = Offset(x, top + i * step),
                            )
                        }
                    }
                }

                if (lockAlpha > 0.01f) {
                    val position = lockPage.value
                    lockStyles.indices.forEach { index ->
                        val column = lockColumnOf(index)
                        val row = lockRowOf(index)
                        val rowPosition = lockRows(column).value
                        if (!g.visible(column, position) || !g.visibleY(row, rowPosition)) return@forEach
                        val cx = g.centerX(column, position)
                        val cy = g.centerY(row, rowPosition)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f * e * lockAlpha * rowLeaving(row, rowPosition)),
                            topLeft = Offset(cx - g.cardW / 2f + stroke / 2f, cy - g.cardH / 2f + stroke / 2f),
                            size = Size(g.cardW - stroke, g.cardH - stroke),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(stroke),
                        )
                    }
                    val column = focusedLockColumn
                    val count = lockRowCount(column)
                    if (count > 1) {
                        val settled = (1f - abs(position - column) * 2f).coerceIn(0f, 1f)
                        val dot = 8.dp.toPx()
                        val step = 17.dp.toPx()
                        val x = (w - g.cardW) / 4f
                        val top = g.centerY - (count - 1) * step / 2f
                        val rowPosition = lockRows(column).value.coerceIn(0f, (count - 1).toFloat())
                        repeat(count) { i ->
                            val near = (1f - abs(rowPosition - i)).coerceIn(0f, 1f)
                            drawCircle(
                                color = Color.White.copy(alpha = (0.32f + 0.6f * near) * settled * e * lockAlpha),
                                radius = dot / 2f,
                                center = Offset(x, top + i * step),
                            )
                        }
                    }
                }
            }

            // the variant peeking in below fades into the dark under the buttons, so they always read
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val from = restingBottomPx + 2.dp.toPx()
                        val scrim = Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.9f),
                            startY = from,
                            endY = from + 64.dp.toPx(),
                        )
                        onDrawBehind {
                            val e = studio.selector.value.coerceIn(0f, 1f)
                            if (e > 0.01f) drawRect(scrim, topLeft = Offset(0f, from), alpha = e)
                        }
                    },
            )

            // header: back on left, title & style name centered, and the player/lock mode-switch pill on the right
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusTop + 10.dp, start = 22.dp, end = 22.dp)
                    .height(40.dp)
                    .graphicsLayer {
                        val e = studio.selector.value.coerceIn(0f, 1f)
                        translationY = -(1f - e) * (statusTop.toPx() + 70.dp.toPx())
                        alpha = e
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(30.dp)
                        .clip(CircleShape)
                        .lookFill(Color.White.copy(alpha = 0.12f), CircleShape)
                        .clickable(enabled = active) { studio.back() },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back_ios),
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp).offset(x = (-0.5).dp),
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(if (inLockMode) R.string.ps_studio_lock_screen else R.string.ps_studio_styles),
                        color = Color.White,
                        style = studioText(StudioType.Title, FontWeight.Bold),
                    )
                    val lockTitles = LockScreenStyle.entries.associateWith { stringResource(it.selectorNameRes) }
                    val styleTitles = PlayerStyle.entries.associateWith { stringResource(it.selectorNameRes) }
                    val subtitleText = if (inLockMode) {
                        lockStyles.getOrNull(focusedLock)?.let { style ->
                            if (style == LockScreenStyle.MODULE) {
                                moduleLockStyles.getOrNull(focusedLock - firstModuleLockStyle)?.title ?: lockTitles.getValue(style)
                            } else lockTitles.getValue(style)
                        }.orEmpty()
                    } else {
                        styles.getOrNull(focused)?.let { style ->
                            if (style == PlayerStyle.MODULE) {
                                moduleStyleAt(styles, focused)?.title ?: styleTitles.getValue(style)
                            } else styleTitles.getValue(style)
                        }.orEmpty()
                    }
                    AnimatedContent(
                        targetState = subtitleText,
                        transitionSpec = {
                            (slideInVertically(tween(320)) { it } + fadeIn(tween(240))) togetherWith
                                (slideOutVertically(tween(280)) { -it } + fadeOut(tween(180)))
                        },
                        label = "selectorStyleName",
                    ) { name ->
                        Text(name, color = Color.White.copy(alpha = 0.6f), style = studioText(StudioType.Subtitle, FontWeight.Medium))
                    }
                }
                if (!onTv) {
                    SelectorModePill(
                        lockMode = inLockMode,
                        enabled = active,
                        onSelectMode = { studio.switchLockMode(it) },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }

            // under the cards: the page dots and the buttons for the card in view
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            p.placeWithLayer(0, (restingBottomPx + 18.dp.toPx()).roundToInt()) {
                                val e = studio.selector.value.coerceIn(0f, 1f)
                                translationY = (1f - e) * 160.dp.toPx()
                                alpha = e
                            }
                        }
                    },
            ) {
                val activeDotCount = if (inLockMode) lockColumnCount else columnCount
                val activeLastCol = (activeDotCount - 1).coerceAtLeast(0)
                Canvas(modifier = Modifier.size(width = (activeDotCount * 11).dp, height = 5.dp)) {
                    val dot = 5.dp.toPx()
                    val step = 11.dp.toPx()
                    val position = (if (inLockMode) lockPage.value else studio.page.value).coerceIn(0f, activeLastCol.toFloat())
                    val start = (size.width - (activeDotCount - 1) * step - dot) / 2f
                    repeat(activeDotCount) { i ->
                        val near = (1f - abs(position - i)).coerceIn(0f, 1f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.32f + 0.68f * near),
                            radius = dot / 2f,
                            center = Offset(start + i * step + dot / 2f, size.height / 2f),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (inLockMode) {
                    val focusedLockStyle = lockStyles.getOrNull(focusedLock)
                    val focusedLockModule = if (focusedLockStyle == LockScreenStyle.MODULE) {
                        moduleLockStyles.getOrNull(focusedLock - firstModuleLockStyle)
                    } else null
                    val lockEditable = focusedLockStyle != null && focusedLockStyle != LockScreenStyle.OFF && onEditLock != null
                    Row(
                        modifier = Modifier
                            .then(if (w > h) Modifier.widthIn(max = 440.dp) else Modifier)
                            .fillMaxWidth()
                            .padding(horizontal = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CardButton(
                            label = stringResource(R.string.ps_studio_edit),
                            enabled = active && lockEditable,
                            dimmed = !lockEditable,
                            onClick = { focusedLockStyle?.let { onEditLock?.invoke(it, focusedLockModule) } },
                            modifier = Modifier.weight(1f),
                        )
                        CardIconButton(
                            iconRes = R.drawable.check,
                            contentDescription = stringResource(R.string.ps_studio_set),
                            enabled = active,
                            onClick = { currentCommitLock(focusedLock) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (focusedLockStyle != null && focusedLockStyle != LockScreenStyle.OFF && needsLockPermission.value) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .lookFill(Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
                                .clickable(enabled = active) { LockScreenController.openNeededPermission(context) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.lock),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.ps_lock_allow_bg),
                                color = Color.White.copy(alpha = 0.82f),
                                style = studioText(StudioType.Subtitle, FontWeight.Medium),
                            )
                        }
                    }
                } else {
                    val style = styles.getOrNull(focused)
                    Row(
                        modifier = Modifier
                            // on its side they keep to about the card's width instead of stretching across the screen
                            .then(if (w > h) Modifier.widthIn(max = 440.dp) else Modifier)
                            .fillMaxWidth()
                            .padding(horizontal = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // edit stays in its place, only dimmed where there's nothing to edit, so set never moves under the finger
                        val editable = style?.editable == true ||
                            (style == PlayerStyle.MODULE && moduleStyleAt(styles, focused)?.player?.let { it.edit.isNotEmpty() || it.editor != null || it.customise != null } == true)
                        CardButton(stringResource(R.string.ps_studio_edit), enabled = active && editable, dimmed = !editable, onClick = { onEdit(focused) }, modifier = Modifier.weight(1f))
                        CardButton(stringResource(R.string.ps_studio_set), enabled = active, onClick = { currentOnSet(focused, 0f) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// top-right segmented pill switching between Player styles and Lock screen styles (Frame 167: capsule + active inner pill + vertical white center divider)
@Composable
private fun SelectorModePill(
    lockMode: Boolean,
    enabled: Boolean,
    onSelectMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerFill by animateColorAsState(
        targetValue = if (!lockMode) Color.White.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(220),
        label = "pillPlayerFill",
    )
    val lockFill by animateColorAsState(
        targetValue = if (lockMode) Color.White.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(220),
        label = "pillLockFill",
    )
    val playerTint by animateColorAsState(
        targetValue = if (!lockMode) Color.White else Color.White.copy(alpha = 0.52f),
        animationSpec = tween(220),
        label = "pillPlayerTint",
    )
    val lockTint by animateColorAsState(
        targetValue = if (lockMode) Color.White else Color.White.copy(alpha = 0.52f),
        animationSpec = tween(220),
        label = "pillLockTint",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .lookFill(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(3.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 36.dp, height = 28.dp)
                .clip(RoundedCornerShape(50))
                .background(playerFill)
                .clickable(enabled = enabled) { onSelectMode(false) },
        ) {
            Icon(
                painter = painterResource(R.drawable.music_note),
                contentDescription = stringResource(R.string.ps_lock_mode_player),
                tint = playerTint,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(Color.White.copy(alpha = 0.8f)),
        )
        Spacer(Modifier.width(4.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 36.dp, height = 28.dp)
                .clip(RoundedCornerShape(50))
                .background(lockFill)
                .clickable(enabled = enabled) { onSelectMode(true) },
        ) {
            Icon(
                painter = painterResource(R.drawable.lock),
                contentDescription = stringResource(R.string.ps_lock_mode_lock),
                tint = lockTint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun CardIconButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .lookFill(Color.White.copy(alpha = 0.15f), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CardButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .lookFill(Color.White.copy(alpha = if (dimmed) 0.06f else 0.15f), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = Color.White.copy(alpha = if (dimmed) 0.35f else 1f), style = studioText(StudioType.Button))
    }
}

// the module style a card stands for: module cards follow mochy's own, one for each module style in order
private fun moduleStyleAt(styles: List<PlayerStyle>, index: Int): com.mochyy.mochymusic.modules.skin.ModuleStyle? {
    val first = styles.indexOf(PlayerStyle.MODULE).takeIf { it >= 0 } ?: return null
    return com.mochyy.mochymusic.modules.skin.ActiveSkin.styles.getOrNull(index - first)
}
