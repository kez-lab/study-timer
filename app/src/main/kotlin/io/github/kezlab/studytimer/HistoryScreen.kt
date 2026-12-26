package io.github.kezlab.studytimer

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateLabel = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)

@Composable
fun HistoryScreen(
    days: Map<LocalDate, StudyDay>, today: LocalDate, sync: SyncState,
    onRetry: () -> Unit, onProfile: () -> Unit,
) {
    var selectedEpoch by rememberSaveable(today) { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpoch)
    val month = YearMonth.from(selected)
    val day = days[selected] ?: StudyDay()
    val list = rememberLazyListState()
    val goTo: (LocalDate) -> Unit = { selectedEpoch = it.toEpochDay() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list,
            modifier = Modifier.widthIn(max = 580.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item {
                PageTitle("공부 기록", onProfile) {
                    TextButton(onClick = { goTo(today) }) { Text("오늘", fontSize = 15.sp) }
                }
                MonthCalendar(month, selected, today, days, goTo)
                Spacer(Modifier.height(20.dp))
                SectionTitle(selected.format(dateLabel))
                Spacer(Modifier.height(6.dp))
                Text("집중 ${durationMs(day.focusMs)}  ·  ${day.count}회", fontWeight = FontWeight.Bold,
                    fontSize = 17.sp, color = colors.primary)
                if (day.segments.isNotEmpty()) {
                    DayStrip(selected, day)
                }
                SyncNotice(sync, onRetry)
            }
            if (day.segments.isEmpty()) item {
                Hint("이날은 기록이 없어요. 집중이나 휴식을 마치면 여기에 표시돼요.",
                    Modifier.padding(vertical = 22.dp))
            }
            items(day.segments) { segment ->
                SegmentRow(selected, segment)
            }
        }
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth, selected: LocalDate, today: LocalDate,
    days: Map<LocalDate, StudyDay>, goTo: (LocalDate) -> Unit,
) {
    val grid = remember(month) { monthGrid(month) }
    val studied = grid.mapNotNull { days[it] }.filter { it.focusMs > 0 }
    fun move(to: YearMonth) {
        goTo(if (to == YearMonth.from(today)) today else to.atDay(1))
    }
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), color = colors.surface,
        shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = { move(month.minusMonths(1)) }) {
                    Icon(painterResource(R.drawable.ic_chevron), "이전 달", Modifier.rotate(180f))
                }
                SectionTitle("${month.year}년 ${month.monthValue}월")
                IconButton(onClick = { move(month.plusMonths(1)) }) {
                    Icon(painterResource(R.drawable.ic_chevron), "다음 달")
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                "일월화수목금토".forEach { weekday ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Hint(weekday.toString())
                    }
                }
            }
            grid.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        if (date == null) Spacer(Modifier.weight(1f))
                        else DayButton(date, date == selected, date == today, days[date]?.focusMs ?: 0,
                            Modifier.weight(1f)) { goTo(date) }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(colors.primary, CircleShape))
                Spacer(Modifier.width(7.dp))
                Hint("공부한 날 ${studied.size}일", Modifier.weight(1f))
                Text(durationMs(studied.sumOf { it.focusMs }), fontSize = 15.sp,
                    color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DayButton(
    date: LocalDate, chosen: Boolean, today: Boolean, ms: Long, modifier: Modifier, onClick: () -> Unit,
) {
    val caption = date.format(dateLabel) + (if (today) ", 오늘" else "") +
        if (ms > 0) ", 집중 ${durationMs(ms)}" else ", 집중 기록 없음"
    Box(modifier.heightIn(min = 43.dp).selectable(chosen, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = caption }, contentAlignment = Alignment.Center) {
        val mark = when {
            chosen -> Modifier.background(colors.primary, CircleShape)
            today -> Modifier.border(1.dp, colors.primary, CircleShape)
            else -> Modifier
        }
        Column(Modifier.sizeIn(minWidth = 37.dp, minHeight = 37.dp).then(mark),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date.dayOfMonth.toString(), fontSize = 15.sp, lineHeight = 19.sp,
                fontWeight = if (chosen || today || ms > 0) FontWeight.Bold else FontWeight.Normal,
                color = if (chosen) colors.onPrimary else colors.onSurface)
            Spacer(Modifier.height(2.dp))
            val tint = if (chosen) colors.onPrimary else colors.primary
            Box(Modifier.size(5.dp).background(if (ms > 0) tint else Color.Transparent, CircleShape))
        }
    }
}

@Composable
fun SyncNotice(sync: SyncState, onRetry: () -> Unit) {
    when (sync.phase) {
        SyncPhase.Offline -> Row(Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_offline), null, Modifier.size(18.dp), colors.error)
            Spacer(Modifier.width(6.dp))
            Text("기기에 저장한 집중 ${sync.data.size}건", Modifier.weight(1f),
                fontSize = 14.sp, color = colors.error)
            TextButton(onClick = onRetry) { Text("다시 보내기") }
        }
        SyncPhase.Sending -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
        else -> Unit
    }
}
