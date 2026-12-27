package io.github.kezlab.studytimer

import android.content.ClipData
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun AccountScreen(study: StudyState, app: StudyModel, close: () -> Unit) {
    var register by rememberSaveable { mutableStateOf(false) }
    val profile = study.profile
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close, enabled = !study.busy) {
                    Icon(painterResource(R.drawable.ic_close), "계정 닫기", tint = colors.onSurface)
                }
                Text(if (profile != null) "내 계정" else if (register) "회원가입" else "로그인",
                    fontSize = 23.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            }
            if (profile == null) {
                Hint("친구와 공부 시간과 현재 상태를 공유해요.")
                Hint("게스트 기록과 캐릭터는 따로 보관해요.")
                SignInFields(study, app, register) {
                    register = !register
                    app.dismissMessage()
                }
            } else {
                EditProfile(profile, app, study)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SignInFields(study: StudyState, app: StudyModel, register: Boolean, toggle: () -> Unit) {
    var login by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val submit = !study.busy && login.isNotBlank() && password.isNotBlank() &&
        (!register || nickname.isNotBlank())
    fun send() {
        if (!submit) return
        focus.clearFocus()
        app.signIn(login, password, nickname.takeIf { register })
    }

    OutlinedTextField(value = login, onValueChange = { login = it.take(24); app.dismissMessage() },
        modifier = Modifier.fillMaxWidth(), label = { Text("아이디") }, singleLine = true,
        supportingText = if (register) ({ Text("영문, 숫자, 밑줄 4~24자") }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }))
    if (register) {
        OutlinedTextField(value = nickname, onValueChange = { nickname = it.take(16); app.dismissMessage() },
            modifier = Modifier.fillMaxWidth(), label = { Text("닉네임") }, singleLine = true,
            supportingText = { Text("친구에게 보이는 이름, 최대 16자") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
    }
    OutlinedTextField(value = password, onValueChange = { password = it.take(128); app.dismissMessage() },
        modifier = Modifier.fillMaxWidth(), label = { Text("비밀번호") }, singleLine = true,
        supportingText = if (register) ({ Text("8~128자 · 테스트 전용 비밀번호를 사용하세요.") }) else null,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { send() }))
    if (study.message != null) Text(study.message, color = colors.error, fontSize = 14.sp)
    Button(onClick = ::send, enabled = submit, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
        Text(if (study.busy) "연결 중…" else if (register) "가입하고 시작하기" else "로그인", fontSize = 17.sp)
    }
    TextButton(onClick = { password = ""; toggle() }, enabled = !study.busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (register) "이미 계정이 있어요 · 로그인" else "처음이라면 회원가입", fontSize = 16.sp)
    }
    Hint("로그인에는 샘플 서버 연결이 필요해요.")
}

@Composable
private fun EditProfile(profile: Profile, app: StudyModel, study: StudyState) {
    var name by remember(profile.nickname) { mutableStateOf(profile.nickname) }
    var confirm by remember { mutableStateOf(false) }
    FriendCode(profile.code)
    Hint("코드를 아는 사람이 친구 요청을 보낼 수 있어요. 수락하면 닉네임, 캐릭터, 공부 시간과 현재 상태를 서로 볼 수 있어요.")
    OutlinedTextField(value = name, onValueChange = { name = it.take(16); app.dismissMessage() },
        modifier = Modifier.fillMaxWidth(), label = { Text("닉네임") }, singleLine = true)
    Button(onClick = { app.rename(name) }, enabled = !study.busy &&
        name.isNotBlank() && name.trim() != profile.nickname, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
        Text("닉네임 저장")
    }
    study.message?.let { Text(it, color = colors.onSurface, fontSize = 15.sp) }
    HorizontalDivider(color = colors.outlineVariant)
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
        Text("로그아웃")
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("로그아웃할까요?") },
        text = { Text("게스트 화면으로 돌아가요. 이 계정의 기록은 다시 로그인하면 볼 수 있어요.") },
        confirmButton = { TextButton(onClick = { confirm = false; app.logout() }) { Text("로그아웃") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("취소") } },
    )
}

@Composable
fun FriendCode(code: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Hint("내 코드")
        Spacer(Modifier.width(10.dp))
        Text(code, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = 1.sp, color = colors.onSurface)
        IconButton(onClick = {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("친구 코드", code))) }
        }) { Icon(painterResource(R.drawable.ic_copy), "친구 코드 복사", Modifier.size(19.dp), colors.primary) }
    }
}
