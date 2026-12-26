package io.github.kezlab.studytimer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class TimelineTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun ms(at: String) = Instant.parse(at).toEpochMilli()

    @Test fun midnightClipsActualIntervalsAndCountsOneFocusPerTouchedDay() {
        val end = ms("2024-02-29T15:05:00Z")
        val session = Session("one", end, 600)
        val days = timeline(listOf(Entry(session)), emptyList(), seoul)
        observe("AC-02") {
            put("markedDays", days.values.count { it.focusMs > 0 })
            put("focusSeconds", days.values.sumOf { it.focusMs } / 1000)
        }
        assertEquals(2, days.size)
        assertEquals(300_000L, days.getValue(LocalDate.parse("2024-02-29")).focusMs)
        assertEquals(300_000L, days.getValue(LocalDate.parse("2024-03-01")).focusMs)
        assertEquals(1, days.getValue(LocalDate.parse("2024-03-01")).count)
        assertEquals(29, monthGrid(YearMonth.of(2024, 2)).count { it != null })
        assertEquals(0, monthGrid(YearMonth.of(2025, 6)).indexOfFirst { it != null })
    }

    @Test fun pauseGapRestAndOverlap() {
        val end = ms("2026-12-26T02:00:00Z")
        val session = Session("a", end, 600, listOf(
            Span(end - 690_000, end - 390_000), Span(end - 300_000, end),
        ))
        val rest = Session("b", end + 60_000, 60)
        val day = timeline(listOf(Entry(session)), listOf(rest), seoul).values.single()
        observe("AC-03") {
            put("focusSeconds", day.focusMs / 1000)
            put("restSeconds", day.restMs / 1000)
            put("segments", day.segments.size)
        }
        assertEquals(600_000L, day.focusMs)
        assertEquals(60_000L, day.restMs)
        assertEquals(3, day.segments.size)
        assertEquals(listOf(1, 2, 1), day.segments.map { it.part })
        assertEquals("2.1초", durationMs(2_086))
        assertEquals("7.9초", durationMs(7_914))
        assertEquals(listOf(Mode.Focus, Mode.Focus, Mode.Break), day.segments.map { it.mode })
        assertEquals(1, day.count)
        assertEquals(600_000L, timeline(listOf(Entry(session), Entry(Session("c", end, 30))),
            emptyList(), seoul).values.single().focusMs)
    }

    @Test fun immediateResumePreservesOlderPauseGaps() {
        val prior = listOf(Span(10_000, 12_000), Span(15_000, 18_000))
        val resumed = Run("again", deadlineMs = 23_000, endEpochMs = 23_000, prior = prior)
        val record = resumed.complete(10)
        assertEquals(listOf(Span(10_000, 12_000), Span(15_000, 23_000)), record.intervals())
        assertEquals(10_000L, record.intervals().coveredMs())
        val corrected = resumed.copy(endEpochMs = 22_000).complete(10)
        assertEquals(listOf(Span(9_000, 11_000), Span(14_000, 22_000)), corrected.intervals())
    }

    @Test fun midnightEndAndDaylightSavingBoundaries() {
        val zone = ZoneId.of("America/New_York")
        val midnight = Session("a", ms("2026-03-08T05:00:00Z"), 60)
        val spring = Session("b", ms("2026-03-08T07:15:00Z"), 1800)
        val fall = Session("c", ms("2026-11-01T06:10:00Z"), 1200)
        val days = timeline(listOf(midnight, spring, fall).map { Entry(it) }, emptyList(), zone)
        assertEquals(60_000L, days.getValue(LocalDate.parse("2026-03-07")).focusMs)
        assertEquals(1_800_000L, days.getValue(LocalDate.parse("2026-03-08")).focusMs)
        assertEquals(1_200_000L, days.getValue(LocalDate.parse("2026-11-01")).focusMs)
    }

    @Test fun changingServiceOriginIsolatesCredentialsAndAccountData() {
        val local = ServiceScope(LOOPBACK)
        val own = ServiceScope("https://timer.example.org")
        val other = ServiceScope("https://other.example.org")
        assertEquals("identity", local.identityKey)
        assertNotEquals(local.identityKey, own.identityKey)
        assertNotEquals(other.identityKey, own.identityKey)
        assertNotEquals(own.ownerKey("a"), other.ownerKey("a"))
        assertEquals(local.ownerKey(null), own.ownerKey(null))
    }

    @Test fun upgradeKeepsGuestAndPendingRecords() {
        val before = """{"entries":[{"session":{"id":"old","endedAtMs":90000,"seconds":25}}]}"""
        val migrated = Json.decodeFromString<Notebook>(before)
        assertEquals(Span(65_000, 90_000), migrated.entries.single().session.intervals().single())
        observe("AC-01") {
            put("applicationId", BuildConfig.APPLICATION_ID)
            put("guestPreserved", notebookKey(null) == "notebook" &&
                migrated.entries.single().session.id == "old" && !migrated.entries.single().synced)
        }
        assertFalse(migrated.entries.single().synced)
        assertTrue(migrated.rests.isEmpty())
        assertEquals("notebook", notebookKey(null))
        assertNotEquals(notebookKey(null), notebookKey("a"))
        assertNotEquals(notebookKey("b"), notebookKey("a"))
    }
}
