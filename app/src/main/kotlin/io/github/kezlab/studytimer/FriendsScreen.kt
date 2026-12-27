package io.github.kezlab.studytimer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FriendsScreen(study: StudyState, app: StudyModel, sync: SyncState, onProfile: () -> Unit) {
    val me = study.profile
    val board = study.dashboard
    var add by rememberSaveable { mutableStateOf(false) }
    var remove by remember { mutableStateOf<Member?>(null) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 560.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            item {
                PageTitle("친구", onProfile) {
                    if (me != null) IconButton(onClick = { app.refresh(history = true) }) {
                        Icon(painterResource(R.drawable.ic_refresh), "새로고침", tint = colors.onSurfaceVariant)
                    }
                }
            }
            if (me == null) {
                item { GuestInvitation(onProfile) }
                return@LazyColumn
            }
            item {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    val stack = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.15f
                    val invite: @Composable () -> Unit = {
                        Button(onClick = { add = true }, enabled = !study.busy,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.heightIn(min = 48.dp).then(if (stack) Modifier.fillMaxWidth() else Modifier)) {
                            Text("친구 추가")
                        }
                    }
                    if (stack) {
                        Column { FriendCode(me.code); invite() }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            FriendCode(me.code)
                            invite()
                        }
                    }
                }
                SyncNotice(sync, study.timer::retry)
            }
            if (board == null) {
                item {
                    if (study.offline) {
                        SectionTitle("잠시 연결이 끊겼어요", Modifier.padding(top = 22.dp))
                        Hint("친구의 최근 상태를 확인할 수 없어요. 내 타이머는 계속 작동해요.",
                            Modifier.padding(vertical = 12.dp))
                        OutlinedButton(onClick = { app.refresh(history = true) }) { Text("다시 연결") }
                    } else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                return@LazyColumn
            }
            if (board.incoming.isNotEmpty()) {
                item { SectionTitle("받은 요청", Modifier.padding(top = 10.dp, bottom = 4.dp)) }
                items(board.incoming, key = { "in-${it.id}" }) { peer ->
                    RequestRow(peer, true, study.busy, app::friend)
                }
            }
            if (board.outgoing.isNotEmpty()) {
                item { SectionTitle("보낸 요청", Modifier.padding(top = 10.dp, bottom = 4.dp)) }
                items(board.outgoing, key = { "out-${it.id}" }) { peer ->
                    RequestRow(peer, false, study.busy, app::friend)
                }
            }
            val rows = standings(board.members, weekly)
            item {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SectionTitle("공부 시간", Modifier.align(Alignment.CenterVertically).padding(end = 12.dp))
                    Row {
                        FilterChip(selected = !weekly, onClick = { weekly = false }, label = { Text("오늘") })
                        Spacer(Modifier.width(6.dp))
                        FilterChip(selected = weekly, onClick = { weekly = true }, label = { Text("이번 주") })
                    }
                }
                Hint((if (weekly) "월요일부터 " else "") + "동기화한 집중만 집계해요.",
                    Modifier.padding(top = 2.dp, bottom = 12.dp))
            }
            items(rows, key = { it.member.id }) { row ->
                RankedFriend(row, rows.first().timeMs, row.member.id == me.id) { remove = row.member }
            }
            item {
                if (rows.size == 1) {
                    Hint("친구 코드를 주고받아 첫 친구를 추가해 보세요. 요청을 수락한 뒤부터 서로의 공부 시간이 보여요.",
                        Modifier.padding(vertical = 20.dp))
                } else {
                    Hint("친구를 누르면 목록에서 삭제할 수 있어요.", Modifier.padding(top = 18.dp))
                }
            }
        }
    }
    if (add && me != null) AddFriendDialog(me.code, { add = false }) { code ->
        add = false
        app.friend("request", code)
    }
    remove?.let { target ->
        AlertDialog(onDismissRequest = { remove = null },
            title = { Text("${target.nickname} 님을 삭제할까요?") },
            text = { Text("서로의 공부 시간과 현재 상태가 더 이상 보이지 않아요.") },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("취소") } },
            confirmButton = { TextButton(onClick = {
                remove = null
                app.friend("remove", target.id)
            }) { Text("친구 삭제", color = colors.error) } })
    }
}

@Composable
private fun GuestInvitation(onProfile: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Portrait(Buddy.Bunny, Pose.Read, Modifier.size(116.dp))
            Portrait(Buddy.Otter, Pose.Rest, Modifier.size(116.dp))
        }
        Spacer(Modifier.height(22.dp))
        SectionTitle("친구와 함께 공부해요")
        Hint("친구의 현재 상태를 확인하고 오늘과 이번 주의 공부 시간을 비교해 보세요.",
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
        Button(onClick = onProfile, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
            Text("로그인 · 회원가입", fontSize = 17.sp)
        }
    }
}

@Composable
private fun RequestRow(peer: Peer, incoming: Boolean, busy: Boolean, act: (String, String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(peer.nickname, Modifier.weight(1f), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
        if (incoming) {
            TextButton(onClick = { act("decline", peer.id) }, enabled = !busy) { Text("거절") }
            FilledTonalButton(onClick = { act("accept", peer.id) }, enabled = !busy) { Text("수락") }
        } else {
            TextButton(onClick = { act("cancel", peer.id) }, enabled = !busy) { Text("요청 취소") }
        }
    }
}

@Composable
private fun AddFriendDialog(own: String, dismiss: () -> Unit, send: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = dismiss, title = { Text("친구 추가") },
        text = {
            Column {
                Hint("상대가 요청을 수락하면 닉네임, 캐릭터, 공부 시간과 현재 상태를 공유해요.")
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(value = input, onValueChange = { input = it.filter { c -> c in '0'..'9' }.take(8) },
                    label = { Text("친구 코드 8자리") }, singleLine = true, isError = input == own,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (input == own) Text("내 코드는 사용할 수 없어요.", color = colors.error)
            }
        }, confirmButton = {
            TextButton(onClick = { send(input) }, enabled = input.length == 8 && input != own) { Text("요청 보내기") }
        }, dismissButton = { TextButton(onClick = dismiss) { Text("취소") } })
}

@Composable
private fun RankedFriend(row: Position, longest: Long, me: Boolean, onClick: () -> Unit) {
    val member = row.member
    val (label, pose) = when (member.state) {
        "studying" -> "공부 중" to Pose.Read
        "resting" -> "휴식 중" to Pose.Rest
        "idle" -> "대기 중" to Pose.Ready
        else -> "오프라인" to Pose.Pause
    }
    val color = when (member.state) {
        "studying" -> segmentColor(Mode.Focus)
        "resting" -> segmentColor(Mode.Break)
        else -> colors.onSurfaceVariant
    }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (me) colors.primaryContainer else Color.Transparent)
        .then(if (me) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = "친구 관리", onClick = onClick))
        .padding(horizontal = 10.dp, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${row.rank}", Modifier.widthIn(min = 21.dp), color = colors.onSurface, fontSize = 17.sp,
                fontWeight = FontWeight.Bold)
            Portrait(Buddy.named(member.character), pose, Modifier.size(46.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(member.nickname + if (me) " (나)" else "", color = colors.onSurface, fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(color, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(label, fontSize = 14.sp, color = color)
                }
            }
            Text(durationMs(row.timeMs), color = colors.onSurface, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, modifier = Modifier.widthIn(max = 112.dp))
        }
        if (longest > 0) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { row.timeMs.toFloat() / longest },
                modifier = Modifier.fillMaxWidth().height(5.dp), color = colors.primary,
                trackColor = colors.outlineVariant, drawStopIndicator = {})
        }
    }
}
