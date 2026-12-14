// listen 2gather native mochy sheets: hub, create, join, server picker, seat picker, and active room

package com.mochyy.mochymusic.ui.screens.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.together.RoomMember
import com.mochyy.mochymusic.together.RoomProblem
import com.mochyy.mochymusic.together.RoomUi
import com.mochyy.mochymusic.together.ServerHealth
import com.mochyy.mochymusic.together.Together
import com.mochyy.mochymusic.together.TogetherServers
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.CodeBoxes
import com.mochyy.mochymusic.ui.component.Material3MenuGroup
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.profile.ProfileStore
import com.mochyy.mochymusic.ui.screens.social.SocialAvatar
import com.mochyy.mochymusic.ui.screens.social.SocialPill
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.screens.social.SocialTile
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// entry point for all listen together actions: jumps straight into your live room or opens the hub sheet
fun PopupSheetState.showListenTogetherSheet(local: Boolean) {
    val popup = this
    var hubHandle: PopupSheetHandle? = null
    hubHandle = showWithHandle(fullBleed = true, surface = TogetherColors.Sheet, tag = "together_hub") {
        val context = LocalContext.current
        val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
        val together = entry.together()
        val room by together.room.collectAsState()
        LaunchedEffect(room != null) {
            if (room != null) {
                hubHandle?.dismiss()
                popup.showRoomSheet()
            }
        }
        ListenTogetherHubBody(
            local = local,
            inSheet = true,
            onBack = null,
            onOpenServers = { popup.showTogetherServersSheet() },
            onJoin = {
                popup.showJoinRoomSheet(local) {
                    hubHandle?.dismiss()
                    popup.showRoomSheet()
                }
            },
            onCreate = {
                popup.showCreateRoomSheet(local) {
                    hubHandle?.dismiss()
                    popup.showRoomSheet()
                }
            },
        )
    }
}

fun PopupSheetState.showTogetherServersSheet() {
    show(surface = TogetherColors.Sheet, tag = "together_servers") {
        TogetherServersSheetBody()
    }
}

fun PopupSheetState.showCreateRoomSheet(local: Boolean, onEntered: () -> Unit) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(fullBleed = true, surface = TogetherColors.Sheet, tag = "together_create") {
        CreateRoomBody(
            local = local,
            inSheet = true,
            onBack = { handle?.dismiss() },
            onEntered = {
                handle?.dismiss()
                onEntered()
            },
        )
    }
}

fun PopupSheetState.showJoinRoomSheet(local: Boolean, onEntered: () -> Unit) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(fullBleed = true, surface = TogetherColors.Sheet, tag = "together_join") {
        JoinRoomBody(
            local = local,
            inSheet = true,
            onBack = { handle?.dismiss() },
            onEntered = {
                handle?.dismiss()
                onEntered()
            },
        )
    }
}

// opens the live listen 2gather room (or seat picker first if room-based and unseated) as a full-bleed mochy sheet
fun PopupSheetState.showRoomSheet() {
    val popup = this
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(fullBleed = true, surface = TogetherColors.Room, topFade = false, tag = "together_room") {
        RoomSheetBody(
            popup = popup,
            inSheet = true,
            onClose = { handle?.dismiss() },
        )
    }
}

@Composable
internal fun ListenTogetherHubBody(
    local: Boolean,
    inSheet: Boolean,
    onBack: (() -> Unit)?,
    onOpenServers: () -> Unit,
    onJoin: () -> Unit,
    onCreate: () -> Unit,
) {
    val context = LocalContext.current
    val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
    val servers = entry.togetherServers()
    val socials = entry.socials()
    val selected by servers.selected.collectAsState()
    val account by socials.account.collectAsState()
    val appPhoto by remember(context) { context.dataStore.data.map { it[ProfilePicUriKey] } }.collectAsState(initial = null)
    val avatar = (account as? SocialAccount.SignedIn)?.me?.avatar ?: appPhoto?.takeIf { it.startsWith("https://") }
    var health by remember(selected) { mutableStateOf<Pair<String, ServerHealth?>?>(null) }

    LaunchedEffect(selected, local) {
        if (!local) health = selected to servers.health(selected)
    }

    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else 14.dp
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 28.dp),
    ) {
        if (onBack != null) {
            LabBackButton(onBack = onBack)
            Spacer(Modifier.height(18.dp))
        }
        SocialAvatar(avatar, 78.dp)
        Spacer(Modifier.height(16.dp))
        SocialText(stringResource(R.string.together_title), 32.sp, weight = FontWeight.Bold, tracking = -0.045f)
        Spacer(Modifier.height(10.dp))
        if (local) {
            SocialPill(stringResource(R.string.socials_local), onClick = {}, icon = R.drawable.wifi_proxy)
        } else {
            val reachable = if (health?.first == selected) health?.second != null else null
            ServerPill(selected, reachable = reachable, onClick = onOpenServers)
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SocialTile(R.drawable.connect_people, stringResource(R.string.together_join), onJoin, Modifier.weight(1f), height = 74.dp, color = TogetherColors.Tile)
            SocialTile(R.drawable.connect_people, stringResource(R.string.together_make), onCreate, Modifier.weight(1f), height = 74.dp, color = TogetherColors.Tile)
        }
    }
}

@Composable
internal fun TogetherServersSheetBody() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val servers = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).togetherServers() }
    val list by servers.servers.collectAsState()
    val selected by servers.selected.collectAsState()
    var health by remember { mutableStateOf<Map<String, ServerHealth?>>(emptyMap()) }
    var typed by remember { mutableStateOf("") }

    fun check(url: String) {
        scope.launch { health = health + (url to servers.health(url)) }
    }

    LaunchedEffect(list) { list.forEach { if (it !in health) check(it) } }

    fun add() {
        val url = servers.add(typed)
        if (url != null) {
            typed = ""
            check(url)
        } else {
            TopToaster.error(context.getString(R.string.together_server_bad))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 26.dp),
    ) {
        SocialText(stringResource(R.string.together_servers), 28.sp, weight = FontWeight.Bold, tracking = -0.04f)
        Spacer(Modifier.height(14.dp))
        for (url in list) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (url == selected) Color(0xFF3A3A3C) else Color.Transparent)
                    .clickable {
                        servers.select(url)
                        check(url)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                val reachable = if (url in health) health[url] != null else null
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when (reachable) {
                                true -> TogetherColors.Reachable
                                false -> TogetherColors.Unreachable
                                null -> Color(0xFF8A8A90)
                            },
                        ),
                )
                Column(Modifier.weight(1f)) {
                    SocialText(health[url]?.name?.takeIf { it.isNotBlank() } ?: TogetherServers.label(url), 15.sp)
                    if (url != TogetherServers.Official) {
                        SocialText(stringResource(R.string.socials_third_party), 11.sp, color = Color(0xFF9A9AA0), weight = FontWeight.Medium)
                    }
                }
                if (url != TogetherServers.Official) {
                    SocialText(
                        stringResource(R.string.together_remove_server),
                        12.sp,
                        color = Color(0xFFFF8A80),
                        modifier = Modifier.clickable { servers.remove(url) },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                value = typed,
                onValueChange = { typed = it.take(200) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                decorationBox = { field ->
                    Box {
                        if (typed.isEmpty()) SocialText(stringResource(R.string.together_server_hint), 15.sp, color = Color(0xFF8A8A90))
                        field()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color(0xFF4A4A4C))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
            SocialPill(stringResource(R.string.together_add_server), ::add)
        }
    }
}

@Composable
internal fun CreateRoomBody(
    local: Boolean,
    inSheet: Boolean,
    onBack: () -> Unit,
    onEntered: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
    val together = entry.together()
    val servers = entry.togetherServers()
    val selected by servers.selected.collectAsState()
    var health by remember(selected) { mutableStateOf<ServerHealth?>(null) }
    LaunchedEffect(selected, local) {
        if (!local) health = servers.health(selected)
    }

    val maxSize = health?.maxRoomSize?.coerceIn(2, 6) ?: 6
    var size by rememberSaveable { mutableIntStateOf(2) }
    var roomBased by rememberSaveable { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf("") }
    var making by remember { mutableStateOf(false) }
    val needsPassword = !local && health?.needsPassword == true

    fun make() {
        making = true
        scope.launch {
            val problem = if (local) together.createLocal(size, roomBased) else together.create(selected, size, roomBased, password.takeIf { needsPassword })
            making = false
            if (problem == null) onEntered()
            else TopToaster.error(context.getString(problemText(problem)))
        }
    }

    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else 14.dp
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 26.dp),
    ) {
        LabBackButton(onBack = onBack)
        Spacer(Modifier.height(18.dp))
        SocialText(stringResource(R.string.together_create_title), 32.sp, weight = FontWeight.Bold, tracking = -0.045f)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton("−", enabled = size > 2) { size-- }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp, 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2E2E32)),
            ) {
                SocialText(size.toString(), 28.sp, weight = FontWeight.Bold)
            }
            StepButton("+", enabled = size < maxSize) { size++ }
            SocialText(pluralStringResource(R.plurals.together_people, size), 14.sp, color = Color(0xFFB4B4BA))
        }
        Spacer(Modifier.height(22.dp))
        SocialText(stringResource(R.string.together_options), 12.sp, color = Color(0xFFB4B4BA))
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(TogetherColors.SeatsPlain)
                .clickable { roomBased = !roomBased }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(painterResource(R.drawable.discover_tune), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            SocialText(stringResource(R.string.together_room_based), 15.sp, modifier = Modifier.weight(1f))
            AppSwitch(checked = roomBased, onCheckedChange = { roomBased = it })
        }
        AnimatedVisibility(roomBased, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            RoomSpatialStage(
                size = size,
                seats = List(size) { null },
                members = emptyList(),
                myId = null,
                color = TogetherColors.SeatsPlain,
                height = 190.dp,
                interactive = false,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
        if (needsPassword) {
            Spacer(Modifier.height(14.dp))
            PasswordField(password) { password = it }
        }
        Spacer(Modifier.height(24.dp))
        SocialPill(
            text = stringResource(R.string.together_make_room),
            onClick = ::make,
            enabled = !making && (!needsPassword || password.isNotBlank()),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
internal fun JoinRoomBody(
    local: Boolean,
    inSheet: Boolean,
    onBack: () -> Unit,
    onEntered: () -> Unit,
) {
    val context = LocalContext.current
    val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
    val together = entry.together()
    val servers = entry.togetherServers()
    val selected by servers.selected.collectAsState()
    var health by remember(selected) { mutableStateOf<ServerHealth?>(null) }
    LaunchedEffect(selected, local) {
        if (!local) health = servers.health(selected)
    }

    var code by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var joining by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val needsPassword = !local && health?.needsPassword == true
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    LaunchedEffect(code, password) {
        if (code.length != 6 || joining || (needsPassword && password.isBlank())) return@LaunchedEffect
        joining = true
        val problem = if (local) together.joinLocal(code) else together.join(selected, code, password.takeIf { needsPassword })
        joining = false
        if (problem == null) {
            onEntered()
        } else {
            if (problem is RoomProblem.Refused && problem.code == "no_such_room") code = ""
            TopToaster.error(context.getString(problemText(problem)))
        }
    }

    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else 14.dp
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 28.dp),
    ) {
        LabBackButton(onBack = onBack)
        Spacer(Modifier.height(18.dp))
        SocialText(stringResource(R.string.together_join_title), 32.sp, weight = FontWeight.Bold, tracking = -0.045f)
        Spacer(Modifier.height(4.dp))
        SocialText(stringResource(R.string.together_enter_code), 14.sp, color = Color(0xFFB4B4BA))
        Spacer(Modifier.height(14.dp))
        CodeBoxes(
            code = code,
            focus = focus,
            onCode = { code = it },
            splitAfter = 3,
            boxColor = Color(0xFF2E2E32),
            outlined = false,
            enabled = !joining,
        )
        if (needsPassword) {
            Spacer(Modifier.height(14.dp))
            PasswordField(password) { password = it }
        }
    }
}

@Composable
internal fun RoomSheetBody(
    popup: PopupSheetState,
    inSheet: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
    val together = entry.together()
    val socials = entry.socials()
    val room by together.room.collectAsState()
    val account by socials.account.collectAsState()
    val myAvatarFallback = (account as? SocialAccount.SignedIn)?.me?.avatar

    LaunchedEffect(together) {
        together.problems.collect { TopToaster.error(context.getString(problemText(it))) }
    }
    LaunchedEffect(room == null) {
        if (room == null) onClose()
    }
    val current = room ?: return
    val picking = current.roomBased && current.connected && current.me?.seat == null && current.me?.pos == null

    AnimatedContent(
        targetState = picking,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "roomSheetMode",
    ) { seatPicker ->
        if (seatPicker) {
            SeatPickerSheetContent(
                room = current,
                together = together,
                inSheet = inSheet,
                myAvatarFallback = myAvatarFallback,
                onClose = onClose,
            )
        } else {
            ActiveRoomSheetContent(
                room = current,
                together = together,
                popup = popup,
                inSheet = inSheet,
                myAvatarFallback = myAvatarFallback,
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun SeatPickerSheetContent(
    room: RoomUi,
    together: Together,
    inSheet: Boolean,
    myAvatarFallback: String?,
    onClose: () -> Unit,
) {
    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else 14.dp
    Column(
        Modifier
            .fillMaxWidth()
            .background(TogetherColors.Sheet)
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 28.dp),
    ) {
        LabBackButton(onBack = onClose)
        Spacer(Modifier.height(18.dp))
        SocialText(stringResource(R.string.together_seat_title, room.code), 30.sp, weight = FontWeight.Bold, tracking = -0.045f)
        SocialText("${room.listening}/${room.size}", 58.sp, weight = FontWeight.Bold, tracking = -0.05f)
        Spacer(Modifier.height(20.dp))
        RoomSpatialStage(
            size = room.size,
            seats = room.seats,
            members = room.members,
            myId = room.memberId,
            color = TogetherColors.SeatsPlain,
            height = 220.dp,
            pickingSeat = true,
            myAvatarFallback = myAvatarFallback,
            onPickSeat = together::pickSeat,
            onMove = together::movePosition,
        )
    }
}

@Composable
private fun ActiveRoomSheetContent(
    room: RoomUi,
    together: Together,
    popup: PopupSheetState,
    inSheet: Boolean,
    myAvatarFallback: String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val track = room.state.track
    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else 14.dp
    val onCopyCode: () -> Unit = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("room", room.code))
        TopToaster.show(context.getString(R.string.together_code_copied), iconRes = R.drawable.content_copy)
    }
    val onMemberAction: ((RoomMember) -> Unit)? = if (room.isHost) {
        { member ->
            popup.show(surface = TogetherColors.Sheet) {
                Material3MenuGroup(
                    items = listOf(
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.together_kick)) },
                            icon = { Icon(painterResource(R.drawable.remove), contentDescription = null) },
                            onClick = {
                                popup.dismiss()
                                together.kick(member.id)
                            },
                        ),
                    ),
                )
            }
        }
    } else null

    BoxWithConstraints(Modifier.fillMaxWidth().background(TogetherColors.Room)) {
        val wide = maxWidth >= 600.dp

        // blurred artwork bleeding up under the rounded sheet top
        if (track?.thumb != null) {
            AsyncImage(
                model = track.thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (wide) 260.dp else 300.dp)
                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(20.dp) else Modifier)
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 1f to TogetherColors.Room))
                    },
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 26.dp),
        ) {
            LabBackButton(onBack = onClose)
            Spacer(Modifier.height(14.dp))

            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        RoomHostHeader(room)
                        Spacer(Modifier.height(16.dp))
                        RoomNowPlayingCard(room)
                        RoomListenerCount(room)
                        Spacer(Modifier.height(10.dp))
                        RoomCodeBlock(room.code, onCopyCode)
                        Spacer(Modifier.height(18.dp))
                        SocialPill(
                            text = stringResource(if (room.isHost) R.string.together_end else R.string.together_leave),
                            onClick = together::leave,
                        )
                    }
                    Column(Modifier.weight(1.1f)) {
                        RoomStageBlock(
                            room = room,
                            together = together,
                            stageHeight = 276.dp,
                            myAvatarFallback = myAvatarFallback,
                            onMemberAction = onMemberAction,
                        )
                    }
                }
            } else {
                RoomHostHeader(room)
                Spacer(Modifier.height(18.dp))
                RoomNowPlayingCard(room)
                RoomListenerCount(room)
                RoomStageBlock(
                    room = room,
                    together = together,
                    stageHeight = if (room.use3d) 256.dp else 216.dp,
                    myAvatarFallback = myAvatarFallback,
                    onMemberAction = onMemberAction,
                )
                Spacer(Modifier.height(20.dp))
                RoomCodeBlock(room.code, onCopyCode)
                Spacer(Modifier.height(24.dp))
                SocialPill(
                    text = stringResource(if (room.isHost) R.string.together_end else R.string.together_leave),
                    onClick = together::leave,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun RoomHostHeader(room: RoomUi) {
    SocialAvatar(room.host?.avatar, 62.dp)
    Spacer(Modifier.height(10.dp))
    SocialText(stringResource(R.string.together_room_title, room.host?.name ?: "?"), 20.sp, weight = FontWeight.Bold)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SocialAvatar(room.host?.avatar, 16.dp)
        SocialText(stringResource(R.string.together_host_tag, room.host?.name ?: ""), 12.sp, color = Color(0xFFCFCFD4), weight = FontWeight.Medium)
        if (!room.connected) {
            SocialText("· " + stringResource(R.string.together_reconnecting), 12.sp, color = Color(0xFFFFB74D), weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RoomNowPlayingCard(room: RoomUi) {
    val track = room.state.track
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(14.dp),
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF3F4A4C))) {
            if (track?.thumb != null) AsyncImage(track.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            SocialText(track?.title ?: stringResource(R.string.together_nothing), 16.sp)
            val sub = track?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() }
            if (sub != null) SocialText(sub, 13.sp, color = Color(0xFFCFCFD4), weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RoomListenerCount(room: RoomUi) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) {
        SocialText(room.listening.toString(), 52.sp, weight = FontWeight.Bold, tracking = -0.05f)
        Column {
            SocialText(pluralStringResource(R.plurals.together_listeners, room.listening), 14.sp, color = Color(0xFFCFCFD4))
            SocialText(stringResource(R.string.together_listening_to), 14.sp, color = Color(0xFFCFCFD4))
        }
    }
}

@Composable
private fun RoomStageBlock(
    room: RoomUi,
    together: Together,
    stageHeight: androidx.compose.ui.unit.Dp,
    myAvatarFallback: String?,
    onMemberAction: ((RoomMember) -> Unit)?,
) {
    RoomSpatialStage(
        size = if (room.roomBased) room.size else room.members.size.coerceAtLeast(1),
        seats = if (room.roomBased) room.seats else room.members.map { it.id },
        members = room.members,
        myId = room.memberId,
        color = TogetherColors.Seats,
        height = stageHeight,
        use3d = room.roomBased && room.use3d,
        playing = room.state.playing,
        interactive = room.roomBased,
        myAvatarFallback = myAvatarFallback,
        onPickSeat = if (room.roomBased) together::pickSeat else null,
        onMove = if (room.roomBased) together::movePosition else null,
        onMemberLongPress = onMemberAction,
    )
    if (room.roomBased) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1C2526))
                .clickable { together.setUse3d(!room.use3d) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(painterResource(R.drawable.discover_tune), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            SocialText(stringResource(R.string.together_use_3d), 14.sp, modifier = Modifier.weight(1f))
            AppSwitch(checked = room.use3d, onCheckedChange = together::setUse3d)
        }
    }
}

@Composable
private fun RoomCodeBlock(code: String, onCopy: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onCopy)
            .padding(vertical = 4.dp),
    ) {
        SocialText(stringResource(R.string.together_room_code), 13.sp, color = Color(0xFFCFCFD4))
        SocialText("${code.take(3)} - ${code.drop(3)}", 50.sp, weight = FontWeight.ExtraBold, tracking = -0.04f)
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(0xFF3A3A3C).copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        SocialText(label, 16.sp, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(64)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Color.White),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) SocialText(stringResource(R.string.together_password), 15.sp, color = Color(0xFF8A8A90))
                field()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color(0xFF4A4A4C))
            .padding(horizontal = 18.dp, vertical = 12.dp),
    )
}
