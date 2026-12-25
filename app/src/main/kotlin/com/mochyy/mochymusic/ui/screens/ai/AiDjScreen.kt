package com.mochyy.mochymusic.ui.screens.ai

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ai.AiChatMessage
import com.mochyy.mochymusic.ai.AiChatRole
import com.mochyy.mochymusic.ai.AiMode
import com.mochyy.mochymusic.ai.AiTrack
import com.mochyy.mochymusic.ai.AiTrackSource
import com.mochyy.mochymusic.ai.LocalAiSettings
import com.mochyy.mochymusic.ai.LocalServerStatus

private data class StarterPrompt(val emoji: String, val label: String, val prompt: String)

private val starterPrompts = listOf(
    StarterPrompt("😮‍💨", "Rough day", "I had a really rough, exhausting day and need something gentle to unwind"),
    StarterPrompt("🌧️", "Rainy night", "Make a playlist called Rainy Night for cozy reflective moods"),
    StarterPrompt("⚡", "Gym hype", "I'm feeling unstoppable, play high energy workout songs"),
    StarterPrompt("🎧", "Deep focus", "I need to study and focus, suggest calm lo-fi or instrumental tracks"),
    StarterPrompt("📼", "Nostalgic", "Feeling nostalgic and missing old memories tonight"),
    StarterPrompt("☀️", "Good news", "I just got amazing news! Play happy upbeat songs to celebrate"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDjScreen(
    navController: NavController,
    viewModel: AiDjViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val playerConnection = LocalPlayerConnection.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var composerText by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val moodAccent by animateColorAsState(
        targetValue = uiState.activeMood?.let { Color(it.accentHex) } ?: MaterialTheme.colorScheme.primary,
        animationSpec = tween(durationMillis = 600),
        label = "aiMoodAccent",
    )

    LaunchedEffect(uiState.messages.size, uiState.isThinking) {
        val total = uiState.messages.size + if (uiState.isThinking) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val notice = uiState.statusNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val miniPlayerBottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = miniPlayerBottom),
            )
        },
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            moodAccent.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surface,
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInset)
                    .imePadding(),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(moodAccent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = moodAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ai_dj_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Text(
                            text = uiState.activeMood?.let { "${it.emoji} ${it.label} · On-device" }
                                ?: when (uiState.settings.mode) {
                                    AiMode.BUILT_IN -> "Offline Mood AI · On-device"
                                    AiMode.LOCAL_LLM -> "Local Model Mode · On-device"
                                    AiMode.AUTO -> "Smart Combine · On-device"
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (uiState.messages.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearChat() }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.ai_dj_clear),
                            )
                        }
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.ai_dj_settings),
                        )
                    }
                }

                // Messages or Welcome
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (uiState.messages.isEmpty()) {
                        item(key = "welcome") {
                            WelcomeCard(
                                accent = moodAccent,
                                onPickPrompt = { prompt ->
                                    viewModel.sendMessage(prompt, playerConnection)
                                },
                                onOpenSettings = { showSettingsSheet = true },
                            )
                        }
                    }

                    items(uiState.messages, key = { it.id }) { msg ->
                        if (msg.role == AiChatRole.USER) {
                            UserBubble(text = msg.text, accent = moodAccent)
                        } else {
                            AssistantBubble(
                                message = msg,
                                accent = msg.mood?.let { Color(it.accentHex) } ?: moodAccent,
                                onPlayAll = {
                                    viewModel.playAll(
                                        messageId = msg.id,
                                        tracks = msg.tracks,
                                        title = msg.mood?.label ?: "AI Mood Mix",
                                        playerConnection = playerConnection,
                                    )
                                },
                                onPlayTrack = { index ->
                                    viewModel.playAll(
                                        messageId = msg.id,
                                        tracks = msg.tracks,
                                        title = msg.mood?.label ?: "AI Mood Mix",
                                        playerConnection = playerConnection,
                                        startIndex = index,
                                    )
                                },
                                onQueueAll = {
                                    viewModel.queueAll(msg.id, msg.tracks, playerConnection)
                                },
                                onMakePlaylist = {
                                    val defaultName = msg.mood?.defaultPlaylistTitles?.firstOrNull() ?: "AI Mood Mix"
                                    viewModel.createPlaylistFromMessage(msg.id, defaultName, msg.mood?.label, msg.tracks)
                                },
                                onOpenPlaylist = { playlistId ->
                                    navController.navigate("local_playlist/$playlistId")
                                },
                            )
                        }
                    }

                    if (uiState.isThinking) {
                        item(key = "thinking") {
                            ThinkingBubble(accent = moodAccent)
                        }
                    }
                }

                // Quick follow-up chips when there is already a conversation
                if (uiState.messages.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickChip("Play those") { viewModel.sendMessage("play those", playerConnection) }
                        QuickChip("Make a playlist") { viewModel.sendMessage("make a playlist from those", playerConnection) }
                        QuickChip("More upbeat") { viewModel.sendMessage("more upbeat songs", playerConnection) }
                        QuickChip("Softer") { viewModel.sendMessage("softer calmer songs", playerConnection) }
                        QuickChip("Different vibe") { viewModel.sendMessage("different vibe", playerConnection) }
                    }
                }

                // Bottom Composer
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                start = 14.dp,
                                end = 10.dp,
                                top = 10.dp,
                                bottom = (10.dp + miniPlayerBottom * 0.15f).coerceAtLeast(10.dp),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.ai_dj_input_hint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (composerText.isNotBlank() && !uiState.isThinking) {
                                        val msg = composerText
                                        composerText = ""
                                        viewModel.sendMessage(msg, playerConnection)
                                    }
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (composerText.isNotBlank() && !uiState.isThinking) moodAccent
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .clickable(enabled = composerText.isNotBlank() && !uiState.isThinking) {
                                    val msg = composerText
                                    composerText = ""
                                    viewModel.sendMessage(msg, playerConnection)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.ai_dj_send),
                                tint = if (composerText.isNotBlank() && !uiState.isThinking) Color.Black
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        AiEngineSettingsSheet(
            settings = uiState.settings,
            serverStatus = uiState.serverStatus,
            onDismiss = { showSettingsSheet = false },
            onSave = { mode, url, model, includeOnline ->
                viewModel.updateSettings(mode, url, model, includeOnline)
                showSettingsSheet = false
            },
            onTestServer = { url -> viewModel.checkLocalServer(url) },
        )
    }
}

@Composable
private fun WelcomeCard(
    accent: Color,
    onPickPrompt: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Psychology,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ai_dj_empty_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.ai_dj_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(20.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            starterPrompts.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { starter ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .clickable { onPickPrompt(starter.prompt) },
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(text = "${starter.emoji} ${starter.label}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = starter.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenSettings) {
            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Configure on-device AI engine")
        }
    }
}

@Composable
private fun UserBubble(text: String, accent: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            color = accent.copy(alpha = 0.22f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            modifier = Modifier
                .widthIn(max = 300.dp)
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantBubble(
    message: AiChatMessage,
    accent: Color,
    onPlayAll: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onQueueAll: () -> Unit,
    onMakePlaylist: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (!message.engineUsed.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = message.engineUsed,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Action status badges
            if (message.isPlayingNow || message.isQueued || message.playlistReceipt != null) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (message.isPlayingNow) {
                        StatusBanner(icon = Icons.Rounded.CheckCircle, text = stringResource(R.string.ai_dj_playing_now), accent = accent)
                    }
                    if (message.isQueued) {
                        StatusBanner(icon = Icons.AutoMirrored.Rounded.QueueMusic, text = stringResource(R.string.ai_dj_queued), accent = accent)
                    }
                    message.playlistReceipt?.let { receipt ->
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = accent)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = receipt.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${receipt.trackCount} songs saved to Library",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { onOpenPlaylist(receipt.playlistId) }) {
                                    Text(stringResource(R.string.ai_dj_open_playlist), color = accent)
                                }
                            }
                        }
                    }
                }
            }

            if (message.tracks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                // Action buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onPlayAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.ai_dj_play_all), fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = onQueueAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.ai_dj_queue_all), fontSize = 13.sp)
                    }
                    if (message.playlistReceipt == null) {
                        OutlinedButton(
                            onClick = onMakePlaylist,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.ai_dj_save_playlist), fontSize = 13.sp)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.tracks.take(8).forEachIndexed { index, track ->
                        AiTrackRow(track = track, accent = accent, onClick = { onPlayTrack(index) })
                    }
                    if (message.tracks.size > 8) {
                        Text(
                            text = "+ ${message.tracks.size - 8} more songs included when you play or save",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiTrackRow(
    track: AiTrack,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.isLiked) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                }
            }
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = if (track.source == AiTrackSource.LIBRARY) accent.copy(alpha = 0.16f)
            else MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                text = if (track.source == AiTrackSource.LIBRARY) stringResource(R.string.ai_dj_source_library)
                else stringResource(R.string.ai_dj_source_online),
                style = MaterialTheme.typography.labelSmall,
                color = if (track.source == AiTrackSource.LIBRARY) accent
                else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun StatusBanner(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = accent)
    }
}

@Composable
private fun ThinkingBubble(accent: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.ai_dj_thinking),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiEngineSettingsSheet(
    settings: LocalAiSettings,
    serverStatus: LocalServerStatus,
    onDismiss: () -> Unit,
    onSave: (AiMode, String, String, Boolean) -> Unit,
    onTestServer: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember(settings.mode) { mutableStateOf(settings.mode) }
    var serverUrl by remember(settings.localServerUrl) { mutableStateOf(settings.localServerUrl) }
    var modelName by remember(settings.localModelName) { mutableStateOf(settings.localModelName) }
    var includeOnline by remember(settings.includeOnlineResults) { mutableStateOf(settings.includeOnlineResults) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.ai_dj_settings),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "Your messages stay on your phone. The built-in Mood AI works instantly offline with zero downloads, " +
                    "and you can optionally pair it with a local LLM (like Ollama or llama.cpp) running on 127.0.0.1.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AiMode.entries.forEach { option ->
                val desc = when (option) {
                    AiMode.AUTO -> "Uses a local model server if it's running on this phone, otherwise uses Built-in Offline Mood AI."
                    AiMode.BUILT_IN -> "Fast, zero-download emotion & mood analyzer built right inside the app."
                    AiMode.LOCAL_LLM -> "Prioritizes your local 127.0.0.1 model server (falls back safely if stopped)."
                }
                Surface(
                    color = if (mode == option) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { mode = option },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == option, onClick = { mode = option })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(option.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Blend online search", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        "Mix saved library favorites with online tracks when connected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = includeOnline, onCheckedChange = { includeOnline = it })
            }

            if (mode != AiMode.BUILT_IN) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("On-device server URL (loopback only)") },
                    placeholder = { Text(LocalAiSettings.DEFAULT_LOCAL_SERVER_URL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model name (optional — auto-detects)") },
                    placeholder = { Text("e.g. qwen2.5:1.5b or gemma2:2b") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = { onTestServer(serverUrl) }) {
                        if (serverStatus.isChecking) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Check local server")
                    }
                    Text(
                        text = serverStatus.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (serverStatus.isReachable) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (serverStatus.availableModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        serverStatus.availableModels.forEach { m ->
                            FilterChip(
                                selected = modelName == m,
                                onClick = { modelName = m },
                                label = { Text(m, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(mode, serverUrl, modelName, includeOnline) }) {
                    Text("Save")
                }
            }
        }
    }
}
