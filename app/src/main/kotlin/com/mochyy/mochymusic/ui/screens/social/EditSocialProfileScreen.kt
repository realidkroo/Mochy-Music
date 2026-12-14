// edit profile (mockup guideline): banner by link, the profile name, the in-app picture and who sees what; every change saves as it's made

package com.mochyy.mochymusic.ui.screens.social

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.TextFieldDialog
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.setup.PhotoCropperContainer
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.EditSocialProfileViewModel

@Composable
fun EditSocialProfileScreen(navController: NavController, viewModel: EditSocialProfileViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val account by viewModel.account.collectAsState()
    val localPhoto by viewModel.localPhoto.collectAsState()
    val me = (account as? SocialAccount.SignedIn)?.me
    var name by rememberSaveable(me?.id) { mutableStateOf(me?.name.orEmpty()) }
    var askingBanner by remember { mutableStateOf(false) }
    var uncropped by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.problems.collect { TopToaster.error(context.getString(it)) }
    }
    // the name saves when the page closes too, so leaving without pressing done never loses it
    val latestName by rememberUpdatedState(name)
    DisposableEffect(Unit) { onDispose { viewModel.setName(latestName) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked -> if (picked != null) uncropped = picked }
    fun pickPhoto() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    PhotoCropperContainer(
        uri = uncropped,
        onDone = {
            viewModel.setLocalPhoto(it)
            uncropped = null
        },
        onCancel = { uncropped = null },
        onSelectNewImage = ::pickPhoto,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(SocialColors.Sheet)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = bottom + 32.dp),
        ) {
            LabBackButton(onBack = { navController.navigateUp() })
            Spacer(Modifier.height(24.dp))
            SocialText(stringResource(R.string.social_edit_profile), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
            Spacer(Modifier.height(22.dp))
            BannerBox(me?.banner, onClick = { askingBanner = true }, onRemove = { viewModel.setBanner(null) })
            Spacer(Modifier.height(28.dp))
            SocialText(stringResource(R.string.social_profile_name), 17.sp, color = Color(0xFFDADADF))
            Spacer(Modifier.height(10.dp))
            NameField(name, onChange = { name = it.take(40) }, onDone = { viewModel.setName(name) })
            Spacer(Modifier.height(24.dp))
            LocalPictureCircle(localPhoto, onPick = ::pickPhoto)
            if (localPhoto != null) {
                SocialPill(stringResource(R.string.social_local_pic_remove), viewModel::removeLocalPhoto, icon = R.drawable.delete, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(12.dp))
            LocalPictureNote()
            Spacer(Modifier.height(26.dp))
            me?.settings?.let { settings ->
                SwitchRow(stringResource(R.string.social_hide_time), !settings.showTime) { viewModel.setShowTime(!it) }
                SwitchRow(stringResource(R.string.social_private_profile), settings.isPrivate, viewModel::setPrivate)
            }
        }
    }

    if (askingBanner) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.social_banner_title)) },
            initialTextFieldValue = TextFieldValue(me?.banner.orEmpty()),
            placeholder = { Text("https://") },
            isInputValid = { it.trim().startsWith("https://") },
            onDone = { viewModel.setBanner(it) },
            onDismiss = { askingBanner = false },
        )
    }
}

// the dashed box: a plus and the hint while there's no banner, the banner itself once there is
@Composable
private fun BannerBox(banner: String?, onClick: () -> Unit, onRemove: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .drawBehind {
                val radius = 18.dp.toPx()
                drawRoundRect(
                    color = Color(0xFF8A8A90),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            }
            .clip(RoundedCornerShape(18.dp))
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
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .clickable(onClick = onRemove),
            ) {
                Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.social_banner_remove), tint = Color.White, modifier = Modifier.size(16.dp))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.add), contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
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

@Composable
private fun LocalPictureCircle(photo: String?, onPick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(104.dp)
            .drawBehind { drawCircle(Color(0xFFB0B0B5), style = Stroke(width = 1.dp.toPx())) }
            .clip(CircleShape)
            .clickable(onClick = onPick),
    ) {
        if (photo != null) AsyncImage(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(painterResource(R.drawable.add), contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
    }
}

// the note under the picture, with the part that matters in bold like the mockup
@Composable
private fun LocalPictureNote() {
    val plain = stringResource(R.string.social_local_pic_note)
    val bold = stringResource(R.string.social_local_pic_note_bold)
    val faint = stringResource(R.string.social_local_pic_note_faint)
    Text(
        text = buildAnnotatedString {
            append(plain)
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(bold) }
            withStyle(SpanStyle(color = SocialColors.Faint)) { append(faint) }
        },
        color = Color(0xFFB4B4BA),
        fontFamily = InterFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 14.sp,
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SocialColors.Card)
            .clickable { onChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        SocialText(label, 15.sp)
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}
