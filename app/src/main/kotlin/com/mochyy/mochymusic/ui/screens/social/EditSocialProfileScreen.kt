// edit profile sheet and banner link sheet: clean filled surfaces, no outlines, no descriptions, responsive on phone and tablet

package com.mochyy.mochymusic.ui.screens.social

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.profile.ProfileStore
import com.mochyy.mochymusic.ui.screens.setup.PhotoCropperContainer
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// opens edit profile as a native mochy sheet; banner link stacks as its own sheet on top
fun PopupSheetState.showEditSocialProfileSheet() {
    val popup = this
    show(fullBleed = true, surface = SocialColors.Sheet, tag = "social_edit_profile") {
        EditSocialProfileBody(
            popup = popup,
            inSheet = true,
            onBack = null,
        )
    }
}

// opens a clean sheet for pasting or editing the banner image link instead of a dialog popup
fun PopupSheetState.showBannerLinkSheet(current: String?, onSave: (String?) -> Unit) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(surface = SocialColors.Sheet, tag = "social_banner_link") {
        BannerLinkSheetContent(
            current = current,
            onSave = { link ->
                handle?.dismiss()
                onSave(link)
            },
        )
    }
}

// fallback route wrapper in case deep navigation opens edit profile directly
@Composable
fun EditSocialProfileScreen(navController: NavController) {
    val menuState = LocalMenuState.current
    EditSocialProfileBody(
        popup = menuState,
        inSheet = false,
        onBack = { navController.navigateUp() },
    )
}

@Composable
private fun EditSocialProfileBody(
    popup: PopupSheetState,
    inSheet: Boolean,
    onBack: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val socials = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).socials() }
    val account by socials.account.collectAsState()
    val localPhoto by remember(context) {
        context.dataStore.data.map { it[ProfilePicUriKey]?.takeIf(ProfileStore::isLocalPhoto) }
    }.collectAsState(initial = null)
    val me = (account as? SocialAccount.SignedIn)?.me
    var name by rememberSaveable(me?.id) { mutableStateOf(me?.name.orEmpty()) }
    var uncropped by remember { mutableStateOf<Uri?>(null) }

    fun save(changes: JsonObjectBuilder.() -> Unit) {
        scope.launch {
            when (val reply = socials.edit(buildJsonObject(changes))) {
                is SocialReply.Ok -> Unit
                is SocialReply.Refused -> TopToaster.error(context.getString(bannerProblemFor(reply.code)))
                SocialReply.Offline -> TopToaster.error(context.getString(R.string.social_save_failed))
            }
        }
    }

    fun commitName(value: String) {
        val trimmed = value.trim()
        val current = (socials.account.value as? SocialAccount.SignedIn)?.me?.name
        if (trimmed.isEmpty() || trimmed == current) return
        save { put("name", trimmed) }
    }

    // saves name changes even if the user swipes the sheet down without hitting done
    val latestName by rememberUpdatedState(name)
    DisposableEffect(Unit) { onDispose { commitName(latestName) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) uncropped = picked
    }
    fun pickPhoto() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val topPadding = if (inSheet) sheetHandleRoom() + 8.dp else WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding() + 14.dp
    val bottomPadding = if (inSheet) 24.dp else LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding() + 32.dp

    PhotoCropperContainer(
        uri = uncropped,
        onDone = { cropped ->
            uncropped = null
            scope.launch {
                val username = context.dataStore.data.first()[UsernameKey].orEmpty()
                ProfileStore.save(context, username, cropped)
                socials.syncAvatarChoice()
            }
        },
        onCancel = { uncropped = null },
        onSelectNewImage = ::pickPhoto,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .then(if (inSheet) Modifier else Modifier.fillMaxSize().background(SocialColors.Sheet)),
        ) {
            val wide = maxWidth >= 560.dp
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = bottomPadding),
            ) {
                if (onBack != null) {
                    LabBackButton(onBack = onBack)
                    Spacer(Modifier.height(20.dp))
                }
                SocialText(stringResource(R.string.social_edit_profile), 30.sp, weight = FontWeight.Bold, tracking = -0.045f)
                Spacer(Modifier.height(18.dp))

                val openBannerSheet: () -> Unit = {
                    popup.showBannerLinkSheet(me?.banner) { link ->
                        save { put("bannerUrl", link?.trim().orEmpty()) }
                    }
                }
                val removeLocal: () -> Unit = {
                    scope.launch {
                        ProfileStore.removePhoto(context)
                        socials.restoreDiscordAvatar()
                    }
                }

                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            BannerBox(me?.banner, onClick = openBannerSheet, onRemove = { save { put("bannerUrl", "") } })
                            Spacer(Modifier.height(18.dp))
                            SocialText(stringResource(R.string.social_profile_name), 15.sp, color = Color(0xFFDADADF))
                            Spacer(Modifier.height(8.dp))
                            NameField(name, onChange = { name = it.take(40) }, onDone = { commitName(name) })
                        }
                        Column(Modifier.weight(1f)) {
                            AvatarRow(localPhoto, me?.avatar, onPick = ::pickPhoto, onRemoveLocal = removeLocal)
                            Spacer(Modifier.height(18.dp))
                            me?.settings?.let { settings ->
                                SwitchRow(stringResource(R.string.social_hide_time), !settings.showTime) { save { put("showTime", !it) } }
                                Spacer(Modifier.height(8.dp))
                                SwitchRow(stringResource(R.string.social_private_profile), settings.isPrivate) { save { put("private", it) } }
                            }
                        }
                    }
                } else {
                    BannerBox(me?.banner, onClick = openBannerSheet, onRemove = { save { put("bannerUrl", "") } })
                    Spacer(Modifier.height(22.dp))
                    SocialText(stringResource(R.string.social_profile_name), 15.sp, color = Color(0xFFDADADF))
                    Spacer(Modifier.height(8.dp))
                    NameField(name, onChange = { name = it.take(40) }, onDone = { commitName(name) })
                    Spacer(Modifier.height(20.dp))
                    AvatarRow(localPhoto, me?.avatar, onPick = ::pickPhoto, onRemoveLocal = removeLocal)
                    Spacer(Modifier.height(20.dp))
                    me?.settings?.let { settings ->
                        SwitchRow(stringResource(R.string.social_hide_time), !settings.showTime) { save { put("showTime", !it) } }
                        Spacer(Modifier.height(8.dp))
                        SwitchRow(stringResource(R.string.social_private_profile), settings.isPrivate) { save { put("private", it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerLinkSheetContent(current: String?, onSave: (String?) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(current.orEmpty()) }
    val focus = remember { FocusRequester() }
    val valid = text.trim().startsWith("https://")
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 24.dp),
    ) {
        SocialText(stringResource(R.string.social_banner_title), 26.sp, weight = FontWeight.Bold, tracking = -0.04f)
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(600) },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (valid) onSave(text.trim()) }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) SocialText(stringResource(R.string.social_banner_placeholder), 15.sp, color = Color(0xFF8A8A90))
                    field()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(SocialColors.Field)
                .focusRequester(focus)
                .padding(horizontal = 18.dp, vertical = 13.dp),
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SocialPill(
                text = stringResource(R.string.social_banner_paste),
                icon = R.drawable.content_copy,
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                    if (!clip.isNullOrBlank()) text = clip.take(600)
                },
            )
            if (!current.isNullOrBlank()) {
                SocialPill(
                    text = stringResource(R.string.social_banner_remove),
                    icon = R.drawable.delete,
                    color = Color(0xFF3A2324),
                    onClick = { onSave(null) },
                )
            }
            Spacer(Modifier.weight(1f))
            SocialPill(
                text = stringResource(R.string.social_banner_save),
                icon = R.drawable.check,
                enabled = valid,
                color = if (valid) Color(0xFF4A4A4F) else Color(0xFF2B2B2E),
                onClick = { if (valid) onSave(text.trim()) },
            )
        }
    }
}

// clean filled banner area with no outline: tapping opens the banner link sheet
@Composable
private fun BannerBox(banner: String?, onClick: () -> Unit, onRemove: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF28282B))
            .clickable(onClick = onClick),
    ) {
        if (banner != null) {
            AsyncImage(banner, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onRemove),
            ) {
                Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.social_banner_remove), tint = Color.White, modifier = Modifier.size(16.dp))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.add), contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                SocialText(stringResource(R.string.social_banner_hint), 12.sp, color = SocialColors.Faint, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value = name,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            onDone()
            focus.clearFocus()
        }),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(SocialColors.Field)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

// clean filled avatar picker circle with no outline and no multi-line caption
@Composable
private fun AvatarRow(localPhoto: String?, discordAvatar: String?, onPick: () -> Unit, onRemoveLocal: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(Color(0xFF28282B))
                .clickable(onClick = onPick),
        ) {
            val preview = localPhoto?.let(ProfileStore::toCoilModel) ?: discordAvatar
            if (preview != null) {
                AsyncImage(preview, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.add), contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
            } else {
                Icon(painterResource(R.drawable.add), contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }
        if (localPhoto != null) {
            SocialPill(stringResource(R.string.social_local_pic_remove), onRemoveLocal, icon = R.drawable.delete)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF262629))
            .clickable { onChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        SocialText(label, 15.sp)
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@StringRes
private fun bannerProblemFor(code: String): Int = when (code) {
    com.mochyy.mochymusic.social.OfficialApp.UnofficialCode -> R.string.socials_unofficial
    "banner_expiring_link" -> R.string.social_banner_expiring
    "banner_too_big" -> R.string.social_banner_too_big
    "banner_not_a_picture" -> R.string.social_banner_not_picture
    "banner_not_https", "banner_not_public" -> R.string.social_banner_bad_link
    "banner_unreachable" -> R.string.social_banner_unreachable
    else -> R.string.social_save_failed
}
