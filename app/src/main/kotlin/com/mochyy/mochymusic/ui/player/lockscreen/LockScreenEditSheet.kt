package com.mochyy.mochymusic.ui.player.lockscreen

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.LockScreenAlwaysOnKey
import com.mochyy.mochymusic.constants.LockScreenIosCardShowCodecBadgeKey
import com.mochyy.mochymusic.constants.LockScreenIosCardShowLyricsKey
import com.mochyy.mochymusic.constants.LockScreenIosCardSurfaceStyleKey
import com.mochyy.mochymusic.constants.LockScreenStyle
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference

// lock screen editor sheet opened from the Lock Screen selector's Edit button: controls Always-on display, iOS card options, and custom module options when applicable
@Composable
fun LockScreenEditSheet(
    onDismiss: () -> Unit,
    lockStyle: LockScreenStyle = LockScreenStyle.FLAGSHIP,
    moduleStyle: ModuleStyle? = null,
    onOpenModuleOptions: ((ModuleStyle) -> Unit)? = null,
) {
    val context = LocalContext.current
    var alwaysOn by rememberPreference(LockScreenAlwaysOnKey, defaultValue = false)
    var iosShowLyrics by rememberPreference(LockScreenIosCardShowLyricsKey, defaultValue = false)
    var iosShowCodecBadge by rememberPreference(LockScreenIosCardShowCodecBadgeKey, defaultValue = false)
    var iosSurfaceStyle by rememberPreference(LockScreenIosCardSurfaceStyleKey, defaultValue = "FROSTED")

    var needsPermission by remember { mutableStateOf(LockScreenController.needsLockScreenPermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        needsPermission = LockScreenController.needsLockScreenPermission(context)
    }

    val hasModuleOptions = moduleStyle != null && onOpenModuleOptions != null &&
        moduleStyle.player.let { it.editor != null || it.customise != null }

    MenuSheetSurface(onDismiss = onDismiss, wrapHeight = true) { _ ->
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.ps_studio_lock_screen),
                color = Color.White,
                fontFamily = InterFontFamily,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))

            // Always-on display toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MenuRowSurface)
                    .clickable { alwaysOn = !alwaysOn }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.lock_open),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ps_lock_always_on),
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.ps_lock_always_on_desc),
                        color = Color.White.copy(alpha = 0.56f),
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                AppSwitch(
                    checked = alwaysOn,
                    onCheckedChange = { alwaysOn = it },
                )
            }

            // IOS_CARD specific configuration options
            if (lockStyle == LockScreenStyle.IOS_CARD) {
                // Show Lyrics Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MenuRowSurface)
                        .clickable { iosShowLyrics = !iosShowLyrics }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.apple_lyrics),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show flowing lyrics",
                            color = Color.White,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Display real-time lyrics above the card",
                            color = Color.White.copy(alpha = 0.56f),
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                        )
                    }
                    AppSwitch(
                        checked = iosShowLyrics,
                        onCheckedChange = { iosShowLyrics = it },
                    )
                }

                // Show Codec Badge Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MenuRowSurface)
                        .clickable { iosShowCodecBadge = !iosShowCodecBadge }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show audio codec badge",
                            color = Color.White,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Display OPUS / sample rate info",
                            color = Color.White.copy(alpha = 0.56f),
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                        )
                    }
                    AppSwitch(
                        checked = iosShowCodecBadge,
                        onCheckedChange = { iosShowCodecBadge = it },
                    )
                }

                // Surface Style Selector (Frosted, Glass, Solid)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MenuRowSurface)
                        .clickable {
                            iosSurfaceStyle = when (iosSurfaceStyle) {
                                "FROSTED" -> "GLASS"
                                "GLASS" -> "SOLID"
                                else -> "FROSTED"
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.lock_open),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Card surface style",
                            color = Color.White,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Current: $iosSurfaceStyle",
                            color = Color.White.copy(alpha = 0.56f),
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                        )
                    }
                }
            }

            if (hasModuleOptions) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MenuRowSurface)
                        .clickable {
                            onDismiss()
                            onOpenModuleOptions.invoke(moduleStyle)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ps_lock_module_options),
                            color = Color.White,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.ps_lock_module_options_desc),
                            color = Color.White.copy(alpha = 0.56f),
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.chevron_right_px),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (needsPermission) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MenuRowSurface)
                        .clickable { LockScreenController.openNeededPermission(context) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.lock),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = stringResource(R.string.ps_lock_allow_bg),
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.chevron_right_px),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
