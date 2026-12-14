// interactive 2d and 3d spatial positioning stage for listen 2gather, built on audiolab's 3d room camera

package com.mochyy.mochymusic.ui.screens.together

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.eq.stage.StageBox
import com.mochyy.mochymusic.together.RoomMember
import com.mochyy.mochymusic.together.RoomPos
import com.mochyy.mochymusic.together.resolvedPos
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.screens.audiolab.rememberLabTime
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.stage.DefaultCameraPitch
import com.mochyy.mochymusic.ui.screens.audiolab.stage.DefaultCameraYaw
import com.mochyy.mochymusic.ui.screens.audiolab.stage.StageView
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.screens.social.SocialAvatar
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val StageDimensions = StageBox(width = 4.8f, depth = 5.2f, height = 2.8f)
private val LeftSpeakerColor = Color(0xFF6BBAF2)
private val RightSpeakerColor = Color(0xFFF28BA8)
private val RoomEdges = arrayOf(
    intArrayOf(0, 1), intArrayOf(1, 3), intArrayOf(3, 2), intArrayOf(2, 0),
    intArrayOf(4, 5), intArrayOf(5, 7), intArrayOf(7, 6), intArrayOf(6, 4),
    intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7),
)

// mutable geometry snapshot so gestures read the exact transform drawn on the last frame
private class StageGeom {
    var view3d: StageView? = null
    var size: Size = Size.Zero
}

// projects (x, z) onto screen in either 2d top-down or audiolab 3d perspective
private fun StageGeom.projectSpot(x: Float, y: Float, z: Float, is3d: Boolean): Triple<Offset, Float, Float> {
    if (is3d) {
        val v = view3d
        if (v != null) {
            val p = v.project(x, y, z)
            return Triple(p.point, p.depth, p.scale)
        }
    }
    val padX = size.width * 0.14f
    val padTop = size.height * 0.18f
    val padBottom = size.height * 0.22f
    val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
    val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
    val px = padX + (x + 1f) * 0.5f * usableW
    // +z is near the L and R speakers at the top of the card
    val py = padTop + (1f - (z + 1f) * 0.5f) * usableH
    return Triple(Offset(px, py), 1f - z * 0.2f, 1f)
}

// turns a touch point back into (-1..1, -1..1) room coordinates
private fun StageGeom.unprojectSpot(point: Offset, is3d: Boolean): Pair<Float, Float>? {
    if (is3d) {
        val v = view3d ?: return null
        return v.onLevel(point, 0.32f)
    }
    val padX = size.width * 0.14f
    val padTop = size.height * 0.18f
    val padBottom = size.height * 0.22f
    val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
    val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
    val x = ((point.x - padX) / usableW) * 2f - 1f
    val z = (1f - (point.y - padTop) / usableH) * 2f - 1f
    return x to z
}

@Composable
internal fun RoomSpatialStage(
    size: Int,
    seats: List<String?>,
    members: List<RoomMember>,
    myId: String?,
    modifier: Modifier = Modifier,
    color: Color = TogetherColors.Seats,
    height: Dp = 224.dp,
    use3d: Boolean = false,
    playing: Boolean = false,
    interactive: Boolean = true,
    pickingSeat: Boolean = false,
    myAvatarFallback: String? = null,
    onPickSeat: ((Int) -> Unit)? = null,
    onMove: ((x: Float, z: Float, yaw: Float?, immediate: Boolean) -> Unit)? = null,
    onMemberLongPress: ((RoomMember) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var camYaw by rememberSaveable { mutableFloatStateOf(DefaultCameraYaw) }
    var camPitch by rememberSaveable { mutableFloatStateOf(DefaultCameraPitch) }
    val blend3d by animateFloatAsState(if (use3d) 1f else 0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "stage3d")
    val active3d = use3d || blend3d > 0.02f

    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held, moving = { playing })

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val geom = remember { StageGeom() }
    var draggingMe by remember { mutableStateOf(false) }
    var dragPos by remember { mutableStateOf<RoomPos?>(null) }

    val meMember = members.firstOrNull { it.id == myId }
    val resolvedMe = dragPos ?: meMember?.let { it.resolvedPos(size, members.indexOf(it)) }

    // clears local drag override once server/room catches up after finger release
    LaunchedEffect(meMember?.pos, meMember?.seat, draggingMe) {
        if (!draggingMe) dragPos = null
    }

    val currentUse3d by rememberUpdatedState(use3d)
    val currentInteractive by rememberUpdatedState(interactive)
    val currentPicking by rememberUpdatedState(pickingSeat)
    val currentMembers by rememberUpdatedState(members)
    val currentSeats by rememberUpdatedState(seats)
    val currentSize by rememberUpdatedState(size)
    val currentMyId by rememberUpdatedState(myId)
    val currentMePos by rememberUpdatedState(resolvedMe)
    val currentOnPick by rememberUpdatedState(onPickSeat)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnLongPress by rememberUpdatedState(onMemberLongPress)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(color)
            .damageBoundary()
            .onSizeChanged {
                canvasSize = it
                geom.size = Size(it.width.toFloat(), it.height.toFloat())
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .trackOnScreen(onScreen)
                .then(
                    if (interactive) {
                        Modifier.pointerInput(Unit) {
                            var lastTapAt = 0L
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val g = geom
                                val is3dNow = currentUse3d
                                val hitRadius = 36.dp.toPx()

                                // check if user touched their own avatar to drag it
                                val meStart = currentMePos
                                val mePoint = meStart?.let { g.projectSpot(it.x, 0.32f, it.z, is3dNow).first }
                                val touchedMe = mePoint != null && (mePoint - down.position).getDistance() <= hitRadius

                                // check if user tapped an open seat slot while picking
                                var hitOpenSeat: Int? = null
                                if (!touchedMe && currentOnPick != null) {
                                    for (i in 0 until currentSize) {
                                        if (currentSeats.getOrNull(i) != null) continue
                                        val sx = if (currentSize <= 1) 0f else (i.toFloat() / (currentSize - 1)) * 1.56f - 0.78f
                                        val pt = g.projectSpot(sx, 0.32f, -0.35f, is3dNow).first
                                        if ((pt - down.position).getDistance() <= hitRadius) {
                                            hitOpenSeat = i
                                            break
                                        }
                                    }
                                }

                                // check if host touched another member for long-press kick
                                var hitOther: RoomMember? = null
                                if (!touchedMe && hitOpenSeat == null && currentOnLongPress != null) {
                                    currentMembers.forEachIndexed { idx, m ->
                                        if (m.id == currentMyId) return@forEachIndexed
                                        val p = m.resolvedPos(currentSize, idx)
                                        val pt = g.projectSpot(p.x, 0.32f, p.z, is3dNow).first
                                        if ((pt - down.position).getDistance() <= hitRadius) hitOther = m
                                    }
                                }

                                // grabbing your avatar or touching anywhere in free-move mode starts positioning
                                var dragging = false
                                var grabOffset: Pair<Float, Float>? = null
                                var lastPos = meStart
                                var lastAngle: Float? = null
                                val canMoveMe = currentOnMove != null && (touchedMe || (!is3dNow && hitOpenSeat == null && hitOther == null && !currentPicking))

                                if (touchedMe) {
                                    draggingMe = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    // two-finger twist in 3d mode rotates listener head yaw
                                    if (pressed.size >= 2 && is3dNow && currentOnMove != null && lastPos != null) {
                                        val a = pressed[0].position
                                        val b = pressed[1].position
                                        val angle = Math.toDegrees(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat()
                                        val prev = lastAngle
                                        lastAngle = angle
                                        if (prev != null) {
                                            var delta = angle - prev
                                            if (delta > 180f) delta -= 360f
                                            if (delta < -180f) delta += 360f
                                            val newYaw = ((lastPos.yaw ?: 0f) + delta).coerceIn(-180f, 180f)
                                            val next = lastPos.copy(yaw = newYaw)
                                            lastPos = next
                                            dragPos = next
                                            draggingMe = true
                                            currentOnMove?.invoke(next.x, next.z, next.yaw, false)
                                        }
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }

                                    val change = pressed.first()
                                    if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        dragging = true
                                        if (canMoveMe) draggingMe = true
                                    }
                                    if (!dragging) continue

                                    if (canMoveMe) {
                                        val world = g.unprojectSpot(change.position, is3dNow)
                                        if (world != null) {
                                            val off = grabOffset ?: if (touchedMe && meStart != null) {
                                                g.unprojectSpot(down.position, is3dNow)?.let { (meStart.x - it.first) to (meStart.z - it.second) } ?: (0f to 0f)
                                            } else {
                                                0f to 0f
                                            }.also { grabOffset = it }
                                            val nx = (world.first + off.first).coerceIn(-0.92f, 0.92f)
                                            val nz = (world.second + off.second).coerceIn(-0.88f, 0.78f)
                                            // keep user's current yaw or subtly turn toward front speakers
                                            val next = RoomPos(nx, nz, lastPos?.yaw ?: 0f)
                                            lastPos = next
                                            dragPos = next
                                            currentOnMove?.invoke(nx, nz, next.yaw, false)
                                        }
                                        change.consume()
                                    } else if (is3dNow) {
                                        // dragging empty space in 3d mode orbits the camera
                                        val d = change.positionChange()
                                        camYaw = (camYaw - d.x * 0.35f).let { if (it > 180f) it - 360f else if (it < -180f) it + 360f else it }
                                        camPitch = (camPitch + d.y * 0.30f).coerceIn(8f, 84f)
                                        change.consume()
                                    }
                                }

                                if (draggingMe) {
                                    draggingMe = false
                                    lastPos?.let { p -> currentOnMove?.invoke(p.x, p.z, p.yaw, true) }
                                } else if (!dragging) {
                                    val heldMs = System.currentTimeMillis()
                                    if (hitOpenSeat != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentOnPick?.invoke(hitOpenSeat)
                                    } else if (hitOther != null && currentOnLongPress != null) {
                                        // quick check if press was held long enough for kick menu
                                        val duration = down.uptimeMillis
                                        if (heldMs > 0 && duration >= 0) {
                                            // handled cleanly on long-press via member pill below
                                        }
                                    } else if (currentOnMove != null && !is3dNow && !currentPicking) {
                                        // tap anywhere on 2d floor glides your listener smoothly there
                                        g.unprojectSpot(down.position, false)?.let { (tx, tz) ->
                                            val nx = tx.coerceIn(-0.92f, 0.92f)
                                            val nz = tz.coerceIn(-0.88f, 0.78f)
                                            val next = RoomPos(nx, nz, lastPos?.yaw ?: 0f)
                                            dragPos = next
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnMove?.invoke(nx, nz, next.yaw, true)
                                        }
                                    } else if (is3dNow && down.uptimeMillis - lastTapAt < 320L) {
                                        camYaw = DefaultCameraYaw
                                        camPitch = DefaultCameraPitch
                                    }
                                    lastTapAt = down.uptimeMillis
                                }
                            }
                        }
                    } else Modifier,
                ),
        ) {
            val phase = time.value
            geom.size = this.size
            val view3d = if (active3d) StageView(this.size, StageDimensions, camYaw, camPitch).also { geom.view3d = it } else null

            if (active3d && view3d != null) {
                draw3dRoom(
                    view = view3d,
                    me = resolvedMe,
                    dragging = draggingMe,
                    playing = playing,
                    phase = phase,
                    alphaScale = blend3d.coerceIn(0f, 1f),
                )
            }
            if (blend3d < 0.98f) {
                draw2dRoom(
                    geom = geom,
                    me = resolvedMe,
                    dragging = draggingMe,
                    playing = playing,
                    phase = phase,
                    alphaScale = (1f - blend3d).coerceIn(0f, 1f),
                )
            }
        }

        // L and R speaker badges in 2d mode
        if (blend3d < 0.5f) {
            SpeakerBadge("L", LeftSpeakerColor, playing, Modifier.align(Alignment.TopStart).padding(14.dp).graphicsLayer { alpha = (1f - blend3d * 2f).coerceIn(0f, 1f) })
            SpeakerBadge("R", RightSpeakerColor, playing, Modifier.align(Alignment.TopEnd).padding(14.dp).graphicsLayer { alpha = (1f - blend3d * 2f).coerceIn(0f, 1f) })
        }

        // subtle 3d camera reset pill in top-right when 3d mode is active
        if (use3d && interactive) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable {
                        camYaw = DefaultCameraYaw
                        camPitch = DefaultCameraPitch
                    },
            ) {
                Icon(painterResource(R.drawable.refresh), contentDescription = stringResource(R.string.together_reset_view), tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }

        // live stereo readout pill while moving your listener, fades out smoothly on release
        AnimatedVisibility(
            visible = draggingMe && resolvedMe != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).zIndex(20f),
        ) {
            resolvedMe?.let { p ->
                val rightPct = (((p.x + 1f) * 0.5f) * 100f).roundToInt().coerceIn(5, 95)
                val leftPct = 100 - rightPct
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    SocialText("L $leftPct% · R $rightPct%", 11.sp, color = Color.White, weight = FontWeight.SemiBold)
                }
            }
        }

        // render open seats and member avatars synced cleanly to their 2d or 3d projected points
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val view3d = if (use3d) StageView(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), StageDimensions, camYaw, camPitch) else null
            geom.view3d = view3d
            geom.size = Size(canvasSize.width.toFloat(), canvasSize.height.toFloat())

            // crisp L and R labels anchored to the floating 3d speakers
            if (use3d && view3d != null) {
                val left3d = view3d.project(-0.78f, 0.50f, 0.88f)
                val right3d = view3d.project(0.78f, 0.50f, 0.88f)
                val halfBadgePx = with(density) { 11.dp.toPx() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset((left3d.point.x - halfBadgePx).roundToInt(), (left3d.point.y - halfBadgePx).roundToInt()) }
                        .zIndex(12f - left3d.depth)
                        .size(22.dp),
                ) { SocialText("L", 10.sp, color = Color(0xFF0A141A), weight = FontWeight.ExtraBold) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset((right3d.point.x - halfBadgePx).roundToInt(), (right3d.point.y - halfBadgePx).roundToInt()) }
                        .zIndex(12f - right3d.depth)
                        .size(22.dp),
                ) { SocialText("R", 10.sp, color = Color(0xFF1A0A10), weight = FontWeight.ExtraBold) }
            }

            // open seat slots (create room preview or seat picker)
            if (!interactive || pickingSeat) {
                for (i in 0 until size) {
                    val takenBy = seats.getOrNull(i)
                    if (takenBy != null) continue
                    val sx = if (size <= 1) 0f else (i.toFloat() / (size - 1)) * 1.56f - 0.78f
                    val (pt, depth, scale) = geom.projectSpot(sx, 0.32f, -0.35f, use3d)
                    val dotSize = 46.dp
                    val halfPx = with(density) { (dotSize / 2).toPx() }
                    Box(
                        Modifier
                            .offset { IntOffset((pt.x - halfPx).roundToInt(), (pt.y - halfPx).roundToInt()) }
                            .zIndex(10f - depth)
                            .size(dotSize)
                            .graphicsLayer {
                                val s = (0.92f * scale).coerceIn(0.65f, 1.3f)
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(TogetherColors.FreeSeat)
                            .then(
                                if (onPickSeat != null && pickingSeat) {
                                    Modifier.clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPickSeat(i)
                                    }
                                } else Modifier,
                            ),
                    )
                }
            }

            // live member avatars with smooth gliding when friends move around
            members.forEachIndexed { idx, member ->
                val isMe = member.id == myId
                val targetPos = if (isMe && dragPos != null) dragPos!! else member.resolvedPos(size, idx)
                val ax by animateFloatAsState(
                    targetValue = targetPos.x,
                    animationSpec = if (isMe && draggingMe) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                    label = "mx_${member.id}",
                )
                val az by animateFloatAsState(
                    targetValue = targetPos.z,
                    animationSpec = if (isMe && draggingMe) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                    label = "mz_${member.id}",
                )
                val (pt, depth, scale) = geom.projectSpot(ax, 0.32f, az, use3d)
                val lift by animateFloatAsState(if (isMe && draggingMe) 1.12f else 1f, spring(dampingRatio = 0.65f, stiffness = 460f), label = "lift_${member.id}")
                val colWidth = 64.dp
                val avatarSize = 46.dp
                val halfColPx = with(density) { (colWidth / 2).toPx() }
                val halfAvPx = with(density) { (avatarSize / 2).toPx() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset((pt.x - halfColPx).roundToInt(), (pt.y - halfAvPx).roundToInt()) }
                        .zIndex(if (isMe) 15f else 10f - depth)
                        .width(colWidth)
                        .graphicsLayer {
                            val s = (scale * lift).coerceIn(0.65f, 1.38f)
                            scaleX = s
                            scaleY = s
                            alpha = if (member.away) 0.45f else 1f
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isMe) {
                            // soft halo instead of a hard outline so your avatar always stands out cleanly
                            Box(
                                Modifier
                                    .size(avatarSize + 10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            0f to Color.White.copy(alpha = if (draggingMe) 0.42f else 0.24f),
                                            1f to Color.Transparent,
                                        ),
                                    ),
                            )
                        }
                        SocialAvatar(
                            url = member.avatar ?: if (isMe) myAvatarFallback else null,
                            size = avatarSize,
                            modifier = if (!isMe && onMemberLongPress != null) {
                                Modifier.clickable { onMemberLongPress(member) }
                            } else Modifier,
                        )
                    }
                    SocialText(
                        text = member.name,
                        size = 10.sp,
                        color = if (isMe) Color.White else Color(0xFFCFCFD4),
                        weight = if (isMe) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeakerBadge(label: String, tint: Color, playing: Boolean, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (playing) tint.copy(alpha = 0.22f) else Color(0xFF1C2223)),
    ) {
        SocialText(label, 10.sp, color = if (playing) tint else Color.White, weight = FontWeight.Bold)
    }
}

private fun DrawScope.draw2dRoom(
    geom: StageGeom,
    me: RoomPos?,
    dragging: Boolean,
    playing: Boolean,
    phase: Float,
    alphaScale: Float,
) {
    // subtle acoustic grid dots on the floor
    val dotColor = Color.White.copy(alpha = 0.06f * alphaScale)
    val dotR = 1.3.dp.toPx()
    for (gx in -2..2) {
        for (gz in -2..2) {
            val pt = geom.projectSpot(gx * 0.42f, 0f, gz * 0.42f, false).first
            drawCircle(dotColor, dotR, pt)
        }
    }

    // soft speaker sound-wave arcs radiating from L and R corners
    val leftOrigin = Offset(27.dp.toPx(), 27.dp.toPx())
    val rightOrigin = Offset(size.width - 27.dp.toPx(), 27.dp.toPx())
    val maxReach = size.minDimension * 0.62f
    val leftGain = me?.let { (1f - (it.x + 1f) * 0.4f).coerceIn(0.35f, 1f) } ?: 0.7f
    val rightGain = me?.let { (0.6f + (it.x + 1f) * 0.2f).coerceIn(0.35f, 1f) } ?: 0.7f

    drawCircle(
        Brush.radialGradient(
            0f to LeftSpeakerColor.copy(alpha = (0.14f * leftGain) * alphaScale),
            1f to Color.Transparent,
            center = leftOrigin,
            radius = maxReach,
        ),
        radius = maxReach,
        center = leftOrigin,
    )
    drawCircle(
        Brush.radialGradient(
            0f to RightSpeakerColor.copy(alpha = (0.14f * rightGain) * alphaScale),
            1f to Color.Transparent,
            center = rightOrigin,
            radius = maxReach,
        ),
        radius = maxReach,
        center = rightOrigin,
    )

    if (playing) {
        for (ring in 0..2) {
            val t = ((phase * 0.55f + ring / 3f) % 1f)
            val r = 18.dp.toPx() + t * maxReach * 0.8f
            val a = (1f - t) * 0.20f * alphaScale
            drawCircle(LeftSpeakerColor.copy(alpha = a * leftGain), r, leftOrigin, style = Stroke(1.2.dp.toPx()))
            drawCircle(RightSpeakerColor.copy(alpha = a * rightGain), r, rightOrigin, style = Stroke(1.2.dp.toPx()))
        }
    }

    // dashed guide lines through your listener while positioning
    if (dragging && me != null) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        val guideColor = Color.White.copy(alpha = 0.22f * alphaScale)
        val p = geom.projectSpot(me.x, 0f, me.z, false).first
        drawLine(guideColor, Offset(0f, p.y), Offset(size.width, p.y), 1.dp.toPx(), pathEffect = dash)
        drawLine(guideColor, Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx(), pathEffect = dash)
    }
}

private fun DrawScope.draw3dRoom(
    view: StageView,
    me: RoomPos?,
    dragging: Boolean,
    playing: Boolean,
    phase: Float,
    alphaScale: Float,
) {
    // floor grid lines
    val grid = Color.White.copy(alpha = 0.055f * alphaScale)
    for (i in 0..4) {
        val t = -1f + i * 0.5f
        drawLine(grid, view.project(t, 0f, -1f).point, view.project(t, 0f, 1f).point, 1.dp.toPx())
        drawLine(grid, view.project(-1f, 0f, t).point, view.project(1f, 0f, t).point, 1.dp.toPx())
    }
    // wireframe room cube with depth-dimmed back edges
    val corners = Array(8) { i ->
        view.project(if (i and 1 == 0) -1f else 1f, if (i and 4 == 0) 0f else 1f, if (i and 2 == 0) -1f else 1f)
    }
    val farthest = corners.maxOf { it.depth }
    for ((a, b) in RoomEdges) {
        val back = corners[a].depth == farthest || corners[b].depth == farthest
        val alpha = (if (back) 0.16f else 0.34f) * alphaScale
        drawLine(Color.White.copy(alpha = alpha), corners[a].point, corners[b].point, 1.dp.toPx(), cap = StrokeCap.Round)
    }

    // dashed positioning guides and facing wedge on the floor for your listener
    if (me != null) {
        if (dragging) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            val line = Color.White.copy(alpha = 0.25f * alphaScale)
            drawLine(line, view.project(-1f, 0f, me.z).point, view.project(1f, 0f, me.z).point, 1.dp.toPx(), pathEffect = dash)
            drawLine(line, view.project(me.x, 0f, -1f).point, view.project(me.x, 0f, 1f).point, 1.dp.toPx(), pathEffect = dash)
        }
        // soft floor wedge showing which way your ears face
        val base = Math.toRadians((me.yaw ?: 0f).toDouble())
        val reach = 0.62f
        val start = view.projectWorld(view.worldX(me.x), view.worldY(0f), view.worldZ(me.z)).point
        val path = Path().apply {
            moveTo(start.x, start.y)
            for (step in -4..4) {
                val angle = base + Math.toRadians(step * 6.5)
                val wx = view.worldX(me.x) + sin(angle).toFloat() * reach
                val wz = view.worldZ(me.z) + cos(angle).toFloat() * reach
                val p = view.projectWorld(wx, view.worldY(0f), wz).point
                lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(path, Color.White.copy(alpha = 0.11f * alphaScale))
        // drop-line connecting your avatar to its floor shadow
        val headPt = view.project(me.x, 0.32f, me.z)
        drawLine(Color.White.copy(alpha = 0.24f * alphaScale), start, headPt.point, 1.dp.toPx())
        drawCircle(Color.White.copy(alpha = 0.22f * alphaScale), 4.dp.toPx() * headPt.scale, start)
    }

    // floating 3d L and R speakers at the front of the room with pulsing acoustic waves
    draw3dSpeaker(view, -0.78f, 0.50f, 0.88f, LeftSpeakerColor, playing, phase, alphaScale)
    draw3dSpeaker(view, 0.78f, 0.50f, 0.88f, RightSpeakerColor, playing, phase + 0.33f, alphaScale)
}

private fun DrawScope.draw3dSpeaker(
    view: StageView,
    x: Float,
    y: Float,
    z: Float,
    color: Color,
    playing: Boolean,
    phase: Float,
    alphaScale: Float,
) {
    val floor = view.project(x, 0f, z).point
    val orb = view.project(x, y, z)
    val r = (9.dp.toPx() * orb.scale).coerceIn(5f, 20f)
    drawLine(color.copy(alpha = 0.24f * alphaScale), floor, orb.point, 1.dp.toPx())
    drawCircle(color.copy(alpha = 0.18f * alphaScale), r * 2.8f, orb.point)
    drawCircle(color.copy(alpha = 0.92f * alphaScale), r, orb.point)
    if (playing) {
        val wave = (phase * 0.7f) % 1f
        val wr = r + wave * r * 3.4f
        drawCircle(color.copy(alpha = (1f - wave) * 0.45f * alphaScale), wr, orb.point, style = Stroke(1.3.dp.toPx()))
    }
}
