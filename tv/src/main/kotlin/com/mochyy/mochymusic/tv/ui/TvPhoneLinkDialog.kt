package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mochyy.mochymusic.tv.link.TvMochyLinkManager

@Composable
fun TvPhoneLinkDialog(
    link: TvMochyLinkManager,
    onDismiss: () -> Unit,
) {
    val state by link.state.collectAsState()
    val closeFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(26.dp)

    DisposableEffect(link) {
        link.openPairing()
        onDispose { link.closePairing() }
    }

    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    val pairing = state.pairingCode
    val formattedCode = pairing?.code?.let { c ->
        if (c.length == 6) "${c.substring(0, 3)} ${c.substring(3)}" else c
    } ?: "··· ···"

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .widthIn(min = 440.dp, max = 560.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1E1E26).copy(alpha = 0.96f),
                            Color(0xFF111116).copy(alpha = 0.98f),
                        ),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Connect Mochy Phone",
                style = TvText.Title,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Buka Mochy Music di HP (Wi-Fi yang sama) → Pengaturan → Perangkat / Pair TV, lalu masukkan kode 6 digit ini:",
                style = TvText.Sub.copy(fontSize = 14.sp, lineHeight = 20.sp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(18.dp))
                    .padding(vertical = 20.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formattedCode,
                    style = TvText.Hero.copy(
                        fontSize = 46.sp,
                        lineHeight = 52.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.14.sp,
                        color = Color.White,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
            if (pairing != null) {
                val addrLine = buildString {
                    append("TV: ${pairing.deviceName}")
                    if (!pairing.address.isNullOrBlank()) {
                        append("  ·  ${pairing.address}:${pairing.port}")
                    }
                }
                Text(
                    text = addrLine,
                    style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.68f)),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvPillButton(
                    text = "Close",
                    modifier = Modifier.focusRequester(closeFocus),
                    onClick = onDismiss,
                )
            }
        }
    }
}
