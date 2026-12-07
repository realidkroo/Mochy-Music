package com.mochyy.mochymusic.tv.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.PhoneImportResult
import com.mochyy.mochymusic.tv.data.TvStore
import com.mochyy.mochymusic.tv.data.receivePhonePlaylist
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
internal fun TvSetupScreen(preferLite: Boolean, saving: Boolean, error: Boolean, onChoose: (Boolean) -> Unit) {
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { initialFocus.requestFocus() }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(listOf(TvColors.Background, Color(0xFF202C29))))
            .padding(horizontal = TvSpace.OverscanX),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier.weight(1.1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MochyBrandMark(size = 42.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.tv_setup_welcome), style = TvText.Title)
                Text("Mochy", style = TvText.Hero.copy(fontSize = 54.sp, lineHeight = 58.sp))
            }
            Text(stringResource(R.string.tv_setup_description), style = TvText.Item)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvPillButton(
                    text = stringResource(R.string.tv_mode_lite),
                    modifier = if (preferLite) Modifier.focusRequester(initialFocus) else Modifier,
                ) { if (!saving) onChoose(true) }
                TvPillButton(
                    text = stringResource(R.string.tv_mode_normal),
                    modifier = if (preferLite) Modifier else Modifier.focusRequester(initialFocus),
                ) { if (!saving) onChoose(false) }
            }
            if (saving) Text(stringResource(R.string.loading), style = TvText.Sub)
            if (error) Text(stringResource(R.string.tv_setup_error), style = TvText.Sub)
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
            Image(
                painter = painterResource(R.drawable.tv_mascot),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize().padding(top = TvSpace.OverscanY),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.68f to Color.Transparent, 1f to TvColors.Background),
                ),
            )
        }
    }
}

@Composable
internal fun TvPhoneImportDialog(store: TvStore, onImported: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf(R.string.loading) }
    val closeFocus = remember { FocusRequester() }
    DisposableEffect(lifecycle, store) {
        val session = scope.launch {
            message = try {
                when (receivePhonePlaylist(context, store) { url -> address = url }) {
                    PhoneImportResult.SAVED -> {
                        onImported()
                        return@launch
                    }
                    PhoneImportResult.NO_NETWORK -> R.string.tv_import_no_network
                    PhoneImportResult.EXPIRED -> R.string.tv_import_expired
                }
            } catch (_: IOException) {
                R.string.tv_import_error
            } catch (_: SecurityException) {
                R.string.tv_import_error
            }
            address = null
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                session.cancel()
                onDismiss()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            session.cancel()
            lifecycle.removeObserver(observer)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.background(TvColors.Surface, TvCardShape).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.tv_import_title), style = TvText.Section)
            val url = address
            if (url == null) {
                Text(stringResource(message), style = TvText.Sub)
            } else {
                Text(stringResource(R.string.tv_import_instructions), style = TvText.Sub)
                val qr = remember(url) {
                    val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 256, 256)
                    val pixels = IntArray(256 * 256) { index ->
                        if (matrix[index % 256, index / 256]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    }
                    Bitmap.createBitmap(pixels, 256, 256, Bitmap.Config.ARGB_8888).asImageBitmap()
                }
                Image(qr, contentDescription = stringResource(R.string.tv_import_qr), modifier = Modifier.size(148.dp))
            }
            TvPillButton(text = stringResource(R.string.tv_import_close), modifier = Modifier.focusRequester(closeFocus), onClick = onDismiss)
            LaunchedEffect(Unit) { closeFocus.requestFocus() }
        }
    }
}
