package io.github.kezlab.studytimer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun localTime(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
private val clockFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
fun clockText(ms: Long): String = localTime(ms).format(clockFormat)
fun durationMs(ms: Long): String = when {
    ms in 1..99 -> "0.1초 미만"
    ms < 59_950 && ms % 1_000 != 0L -> String.format(Locale.ROOT, "%.1f초", ms / 1000.0)
    else -> durationText(((ms + 500) / 1_000).toInt())
}
fun durationText(seconds: Int) = buildList {
    if (seconds >= 3600) add("${seconds / 3600}시간")
    if (seconds / 60 % 60 > 0 || seconds == 0) add("${seconds / 60 % 60}분")
    if (seconds % 60 > 0) add("${seconds % 60}초")
}.joinToString(" ")

@Composable
fun TodayBar(day: StudyDay, sync: SyncState, compact: Boolean, onClick: () -> Unit) {
    val total = durationMs(day.focusMs)
    val pending = sync.data.size
    val offline = sync.phase == SyncPhase.Offline
    Column(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 10.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "공부 기록 열기",
            onClick = onClick).padding(vertical = if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(colors.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_chart), null, tint = colors.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("오늘의 집중", fontSize = 14.sp, color = colors.onSurfaceVariant)
                Text("$total  ·  ${day.count}회", fontSize = 19.sp, fontWeight = FontWeight.Bold,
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
