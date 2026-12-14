// create room (mockup guideline-3) and join room (guideline-2)

package com.mochyy.mochymusic.ui.screens.together

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.together.RoomProblem
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.CodeBoxes
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.social.SocialPill
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.TogetherViewModel
import kotlinx.coroutines.launch

@Composable
fun CreateRoomScreen(navController: NavController, local: Boolean, viewModel: TogetherViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected by viewModel.selected.collectAsState()
    val health by viewModel.health.collectAsState()
    val maxSize = health[selected]?.maxRoomSize?.coerceIn(2, 6) ?: 6
    var size by rememberSaveable { mutableIntStateOf(2) }
    var roomBased by rememberSaveable { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf("") }
    var making by remember { mutableStateOf(false) }
    val needsPassword = !local && health[selected]?.needsPassword == true

    fun make() {
        making = true
        scope.launch {
            val problem = viewModel.create(size, roomBased, password.takeIf { needsPassword }, local)
            making = false
            if (problem == null) navController.navigate(TogetherRoutes.Room) { popUpTo(TogetherRoutes.Create) { inclusive = true } }
            else TopToaster.error(context.getString(problemText(problem)))
        }
    }

    TogetherPage(navController) {
        SocialText(stringResource(R.string.together_create_title), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
        SocialText(stringResource(R.string.together_create_subtitle), 14.sp, color = Color(0xFFB4B4BA))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton("−", enabled = size > 2) { size-- }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp, 50.dp).border(1.5.dp, Color(0xFF8A8A90), RoundedCornerShape(10.dp))) {
                SocialText(size.toString(), 28.sp, weight = FontWeight.Bold)
            }
            StepButton("+", enabled = size < maxSize) { size++ }
            SocialText(pluralStringResource(R.plurals.together_people, size), 14.sp, color = Color(0xFFB4B4BA), modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(28.dp))
        SocialText(stringResource(R.string.together_options), 11.sp, color = Color(0xFFB4B4BA))
        Spacer(Modifier.height(6.dp))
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
            Box(Modifier.size(20.dp).background(Color(0xFFD9D9D9), CircleShape))
            SocialText(stringResource(R.string.together_room_based), 14.sp, modifier = Modifier.weight(1f))
            AppSwitch(checked = roomBased, onCheckedChange = { roomBased = it })
        }
        AnimatedVisibility(roomBased, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            SeatsCard(size, List(size) { null }, emptyList(), myId = null, color = TogetherColors.SeatsPlain, height = 200.dp, modifier = Modifier.padding(top = 14.dp))
        }
        if (needsPassword) {
            Spacer(Modifier.height(14.dp))
            PasswordField(password) { password = it }
        }
        Spacer(Modifier.weight(1f))
        SocialPill(stringResource(R.string.together_make_room), ::make, enabled = !making && (!needsPassword || password.isNotBlank()), modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun JoinRoomScreen(navController: NavController, local: Boolean, viewModel: TogetherViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected by viewModel.selected.collectAsState()
    val health by viewModel.health.collectAsState()
    var code by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var joining by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val needsPassword = !local && health[selected]?.needsPassword == true
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // six digits in is enough to go; a wrong code clears so the next try starts fresh
    LaunchedEffect(code, password) {
        if (code.length != 6 || joining || (needsPassword && password.isBlank())) return@LaunchedEffect
        joining = true
        val problem = viewModel.join(code, password.takeIf { needsPassword }, local)
        joining = false
        if (problem == null) {
            navController.navigate(TogetherRoutes.Room) { popUpTo(TogetherRoutes.Join) { inclusive = true } }
        } else {
            if (problem is RoomProblem.Refused && problem.code == "no_such_room") code = ""
            TopToaster.error(context.getString(problemText(problem)))
        }
    }

    TogetherPage(navController) {
        SocialText(stringResource(R.string.together_join_title), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
        SocialText(stringResource(R.string.together_enter_code), 14.sp, color = Color(0xFFB4B4BA))
        Spacer(Modifier.height(12.dp))
        CodeBoxes(code = code, focus = focus, onCode = { code = it }, splitAfter = 3, boxColor = Color(0xFF2A2A2E), enabled = !joining)
        if (needsPassword) {
            Spacer(Modifier.height(14.dp))
            PasswordField(password) { password = it }
        }
    }
}

// the sheet-coloured page with a back button that create, join and the seat picker sit on
@Composable
internal fun TogetherPage(navController: NavController, color: Color = TogetherColors.Sheet, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = com.mochyy.mochymusic.LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    Column(
        Modifier
            .fillMaxSize()
            .background(color)
            .padding(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = bottom + 24.dp),
    ) {
        LabBackButton(onBack = { navController.navigateUp() })
        Spacer(Modifier.height(24.dp))
        content()
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Color(0xFF3A3A3C).copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
    ) { SocialText(label, 16.sp, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f)) }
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
        modifier = Modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFF4A4A4C)).padding(horizontal = 18.dp, vertical = 12.dp),
    )
}
