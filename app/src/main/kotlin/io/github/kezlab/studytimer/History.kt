package io.github.kezlab.studytimer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun localTime(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
private val clockFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
private val dayFormat = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)
fun clockText(ms: Long): String = localTime(ms).format(clockFormat)
fun durationText(seconds: Int) = buildList {
    if (seconds >= 3600) add("${seconds / 3600}시간")
    if (seconds / 60 % 60 > 0 || seconds == 0) add("${seconds / 60 % 60}분")
    if (seconds % 60 > 0) add("${seconds % 60}초")
}.joinToString(" ")

@Composable
fun TodayBar(day: LocalDate, entries: List<Entry>, sync: SyncState, compact: Boolean, onClick: () -> Unit) {
    val today = entries.filter { localTime(it.session.endedAtMs).toLocalDate() == day }
    val total = durationText(today.sumOf { it.session.seconds })
    val pending = sync.data.size
    val offline = sync.phase == SyncPhase.Offline
    Column(Modifier.fillMaxWidth().padding(top = if (compact) 10.dp else 20.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "공부 기록 열기",
            onClick = onClick).padding(vertical = if (compact) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(colors.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_chart), null, tint = colors.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("오늘의 집중", fontSize = 14.sp, color = colors.onSurfaceVariant)
                Text("$total  ·  ${today.size}회", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    color = colors.onSurface)
                if (pending > 0) {
                    Text(if (offline) "기기에 저장됨 · ${pending}건 재시도" else "서버에 저장 중…",
                        color = if (offline) colors.error else colors.onSurfaceVariant, fontSize = 14.sp)
                }
            }
            Text("기록", color = colors.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), colors.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(entries: List<Entry>, sync: SyncState, onRetry: () -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("공부 기록", Modifier.weight(1f), fontWeight = FontWeight.Bold,
                        fontSize = 23.sp, color = colors.onSurface)
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_close), "기록 닫기", tint = colors.onSurface)
                    }
                }
            }
            if (entries.isEmpty()) item {
                Text("집중을 마치면 여기에 기록이 쌓여요.", Modifier.padding(vertical = 36.dp),
                    color = colors.onSurfaceVariant, fontSize = 16.sp)
            }
            if (sync.phase == SyncPhase.Offline) item {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_offline), null, tint = colors.error)
                        Spacer(Modifier.width(8.dp))
                        Text("서버에 보내지 못한 기록 ${sync.data.size}건", fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold, color = colors.error)
                    }
                    Text("기기에 저장했어요. 연결 후 다시 보내세요.",
                        Modifier.padding(vertical = 10.dp), color = colors.onSurfaceVariant)
                    Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("다시 보내기")
                    }
                }
            }
            if (sync.phase == SyncPhase.Sending) item {
                Text("서버에 저장 중…", Modifier.padding(vertical = 12.dp), color = colors.primary)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            items(entries.asReversed(), key = { it.session.id }) { entry ->
                val session = entry.session
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(durationText(session.seconds), fontSize = 19.sp,
                            fontWeight = FontWeight.Bold, color = colors.onSurface)
                        val time = localTime(session.endedAtMs)
                        Text("${time.format(dayFormat)}  ${time.format(clockFormat)} 종료",
                            color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                    if (entry.synced) {
                        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), colors.primary)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(if (entry.synced) "동기화됨" else "기기 저장", fontSize = 14.sp,
                        color = if (entry.synced) colors.primary else colors.onSurfaceVariant)
                }
            }
        }
    }
}
