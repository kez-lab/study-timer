package io.github.kezlab.studytimer

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class Segment(
    val id: String, val mode: Mode, val span: Span, val synced: Boolean,
    val part: Int, val parts: Int,
)

fun Iterable<Span>.coveredMs(): Long {
    var cursor = Long.MIN_VALUE
    var total = 0L
    for (span in sortedBy { it.startMs }) {
        total += (span.endMs - maxOf(cursor, span.startMs)).coerceAtLeast(0)
        cursor = maxOf(cursor, span.endMs)
    }
    return total
}

data class StudyDay(val segments: List<Segment> = emptyList()) {
    private val focus = segments.filter { it.mode == Mode.Focus }
    val focusMs = focus.map { it.span }.coveredMs()
    val restMs = segments.filter { it.mode == Mode.Break }.map { it.span }.coveredMs()
    val count = focus.distinctBy { it.id }.size
}

fun timeline(
    entries: List<Entry>, rests: List<Session>, zone: ZoneId = ZoneId.systemDefault(),
): Map<LocalDate, StudyDay> {
    val days = mutableMapOf<LocalDate, MutableList<Segment>>()
    fun append(session: Session, mode: Mode, synced: Boolean) {
        val spans = session.intervals()
        for ((index, span) in spans.withIndex()) {
            var start = span.startMs
            while (start < span.endMs) {
                val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
                val midnight = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val end = minOf(midnight, span.endMs)
                days.getOrPut(date) { mutableListOf() }.add(Segment(
                    session.id, mode, Span(start, end), synced, index + 1, spans.size,
                ))
                start = end
            }
        }
    }
    entries.forEach { append(it.session, Mode.Focus, it.synced) }
    rests.forEach { append(it, Mode.Break, false) }
    return days.mapValues { (_, items) -> StudyDay(items.sortedBy { it.span.startMs }) }
}

fun monthGrid(month: YearMonth): List<LocalDate?> {
    val leading = month.atDay(1).dayOfWeek.value % 7
    val size = ((leading + month.lengthOfMonth() + 6) / 7) * 7
    return List(size) { i ->
        (i - leading + 1).takeIf { month.isValidDay(it) }?.let(month::atDay)
    }
}
