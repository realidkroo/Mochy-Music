// the sheet asking people who play from monochrome to help keep it running: its mark on top, a few words, and two ways to help side by side

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.modules.MonochromeSupport
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.safeOpenUri
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// on a day monochrome played its fourth and fifteenth songs the sheet comes up, a moment after the player is closed, and whenever someone taps "Support Monochrome"
@Composable
fun MonochromeSupportPrompt(playerOpen: () -> Boolean) {
    val context = LocalContext.current
    val due by remember(context) {
        context.dataStore.data.map(MonochromeSupport::isDue).distinctUntilChanged()
    }.collectAsState(initial = false)
    val asked by MonochromeSupport.asked.collectAsState()
    val open by remember(playerOpen) { derivedStateOf(playerOpen) }
    var showing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(asked) {
        if (!asked) return@LaunchedEffect
        MonochromeSupport.asked.value = false
        showing = true
    }
    LaunchedEffect(due, open) {
        if (!due || open || showing) return@LaunchedEffect
        // a breath after the player closes, so it never lands on top of the close animation
        delay(SettleMs)
        MonochromeSupport.markShown(context.dataStore)
        showing = true
    }
    if (showing) MonochromeSupportSheet(onDismiss = { showing = false })
    ProviderSupportPrompt(open || showing || due || asked)
}

@Composable
private fun MonochromeSupportSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptics = LocalMochyHaptics.current
    MenuSheetSurface(onDismiss = onDismiss, wrapHeight = true) { _ ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom())
                .padding(horizontal = 24.dp)
                .padding(top = 30.dp, bottom = 24.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.monochrome_mark),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.monochrome_support_title),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                letterSpacing = (-0.02).em,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.monochrome_support_body),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = Color.White.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SupportCard(
                    title = stringResource(R.string.monochrome_support_donate),
                    detail = null,
                    modifier = Modifier.weight(1f),
                ) {
                    haptics.play(HapticCue.CONFIRM)
                    uriHandler.safeOpenUri(context, MonochromeModule.DonateUrl)
                    onDismiss()
                }
                SupportCard(
                    title = stringResource(R.string.monochrome_support_visit),
                    detail = MonochromeModule.SiteUrl.substringAfter("://"),
                    modifier = Modifier.weight(1f),
                ) {
                    haptics.play(HapticCue.TAP)
                    uriHandler.safeOpenUri(context, MonochromeModule.SiteUrl)
                }
            }
        }
    }
}

// one way to help: its words sit at the card's bottom corner, the site's name under them when there is one
@Composable
private fun SupportCard(title: String, detail: String?, modifier: Modifier, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Bottom,
        modifier = modifier
            .height(88.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = (-0.01).em,
            color = Color.White.copy(alpha = 0.82f),
            maxLines = 1,
        )
        if (detail != null) {
            Text(
                text = detail,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
            )
        }
    }
}

private const val SettleMs = 1_200L
