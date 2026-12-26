package io.github.kezlab.studytimer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun segmentColor(mode: Mode) = when (mode) {
    Mode.Focus -> if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFF99B8FF) else Color(0xFF2556DC)
    Mode.Break -> if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFF6EE2C7) else Color(0xFF007D70)
}

@Composable
fun DayStrip(date: LocalDate, day: StudyDay) {
    val zone = ZoneId.systemDefault()
    val begin = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val duration = (date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - begin).toFloat()
    val focus = segmentColor(Mode.Focus)
    val rest = segmentColor(Mode.Break)
    val track = colors.outlineVariant
    val times = (0..24 step 6).map { hour ->
        val time = if (hour == 24) date.plusDays(1).atStartOfDay(zone) else date.atTime(hour, 0).atZone(zone)
        (time.toInstant().toEpochMilli() - begin) / duration
    }
    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("하루 타임라인", color = colors.onSurfaceVariant, fontSize = 14.sp)
            Text("휴식 ${durationMs(day.restMs)}", color = rest, fontSize = 14.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val h = 6.dp.toPx()
            val gap = 2.dp.toPx()
            val top = (size.height - 2 * h - gap) / 2
            drawRect(track, Offset(0f, top), Size(size.width, h))
            drawRect(track, Offset(0f, top + h + gap), Size(size.width, h))
            times.forEach { position ->
                val x = position * size.width
                drawLine(track, Offset(x, top - 3.dp.toPx()), Offset(x, top + 2 * h + gap + 3.dp.toPx()), 1.dp.toPx())
            }
            for (segment in day.segments) {
                val width = (segment.span.duration / duration * size.width).coerceAtLeast(3.dp.toPx())
                val left = ((segment.span.startMs - begin) / duration * size.width).coerceAtMost(size.width - width)
                val study = segment.mode == Mode.Focus
                drawRect(if (study) focus else rest, Offset(left, if (study) top else top + h + gap), Size(width, h))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0시", "6시", "12시", "18시", "24시").forEach { Hint(it) }
        }
    }
}

@Composable
fun SegmentRow(date: LocalDate, segment: Segment) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(segment.span.startMs).atZone(zone)
    val end = Instant.ofEpochMilli(segment.span.endMs).atZone(zone)
    val focus = segment.mode == Mode.Focus
    val short = segment.span.duration < 60_000
    val format = DateTimeFormatter.ofPattern(if (short) "HH:mm:ss" else "HH:mm")
    val endText = if (end.toLocalDate() != date && end.toLocalTime() == LocalTime.MIDNIGHT)
        "24:00" else end.format(format)
    val tint = segmentColor(segment.mode)
    HorizontalDivider(color = colors.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(tint, CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val part = if (segment.parts > 1) " · ${segment.part}/${segment.parts}" else ""
            Text((if (focus) "집중" else "휴식") + part, color = tint,
                fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Hint("${start.format(format)} – $endText")
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(durationMs(segment.span.duration), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (focus && segment.synced) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint)
                    Spacer(Modifier.width(3.dp))
                }
                Hint(if (focus && segment.synced) "동기화됨" else "기기 저장")
            }
        }
    }
}
