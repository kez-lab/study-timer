package io.github.kezlab.studytimer

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = mutableListOf<TimerViewModel>()
    private var disk = Notebook()
    private val uploads = mutableListOf<Session>()
    private val tenSeconds = Plan(focusSeconds = 10, breakSeconds = 10)
    private var online = true
    private var sleptMs = 0L
    private var uploadGate: CompletableDeferred<Unit>? = null

    @Before fun before() = Dispatchers.setMain(dispatcher)

    @After fun after() {
        models.forEach { it.viewModelScope.cancel() }
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun open(): TimerViewModel {
        val store = object : Store {
            override fun load() = disk
            override fun save(notebook: Notebook) {
                disk = Json.decodeFromString<Notebook>(Json.encodeToString(notebook))
            }
        }
        return TimerViewModel(store, upload = {
            uploads.add(it)
            uploadGate?.await()
            online
        }, now = {
            val t = dispatcher.scheduler.currentTime + sleptMs
            Moment(t, t + 100_000)
        }).also { models.add(it) }
    }

    @Test fun pauseReallyCancelsTheDeadlineAndAReopenDoesNotResumeIt() = runTest(dispatcher) {
        val first = open()
        first.configure(tenSeconds)
        first.start()
        runCurrent()
        advanceTimeBy(3_123)
        first.pause()
        runCurrent()
        advanceTimeBy(15_000)
        assertTrue(uploads.isEmpty())
        first.viewModelScope.cancel()
        val second = open()
        runCurrent()
        assertEquals(TimerPhase.Paused(6_877, listOf(Span(100_000, 103_123))), second.timer.value.phase)
        second.start()
        runCurrent()
        advanceTimeBy(6_877)
        runCurrent()
        assertEquals(TimerPhase.Finished, second.timer.value.phase)
        assertEquals(1, uploads.size)
        assertTrue(disk.entries.single().synced)
        assertEquals(listOf(Span(100_000, 103_123), Span(118_123, 125_000)), uploads.single().spans)
        second.start()
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(TimerPhase.Finished, second.timer.value.phase)
        assertEquals(1, uploads.size)
        assertEquals(10, disk.rests.single().seconds)
        assertEquals(1, disk.entries.size)
    }

    @Test fun offlineCompletionSurvivesRecreationUntilExplicitRetry() = runTest(dispatcher) {
        online = false
        val first = open()
        first.configure(tenSeconds)
        first.start()
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(SyncPhase.Offline, first.sync.value.phase)
        assertEquals(10, disk.entries.single().session.seconds)
        assertFalse(disk.entries.single().synced)
        first.viewModelScope.cancel()
        online = true
        val second = open()
        runCurrent()
        assertEquals(1, uploads.size)
        second.retry()
        second.retry()
        runCurrent()
        assertEquals(2, uploads.size)
        assertEquals(uploads.first(), uploads.last())
        assertTrue(disk.entries.single().synced)
        assertEquals(SyncPhase.Idle, second.sync.value.phase)
    }

    @Test fun reopeningAfterTheDeadlineRecordsTheOriginalFinishTimeOnlyOnce() = runTest(dispatcher) {
        val model = open()
        model.configure(tenSeconds)
        model.start()
        runCurrent()
        advanceTimeBy(1_500)
        model.viewModelScope.cancel()
        advanceTimeBy(80_000)
        val next = open()
        runCurrent()
        assertEquals(110_000L, uploads.single().endedAtMs)
        assertEquals(TimerPhase.Finished, next.timer.value.phase)
        next.viewModelScope.cancel()
        open()
        runCurrent()
        assertEquals(1, disk.entries.size)
        assertEquals(1, uploads.size)
    }

    @Test fun resetStaysResetEvenAfterTheOriginalEndTime() = runTest(dispatcher) {
        val model = open()
        model.configure(tenSeconds)
        model.start()
        runCurrent()
        model.reset()
        runCurrent()
        advanceTimeBy(11_000)
        runCurrent()
        assertTrue(uploads.isEmpty())
        assertEquals(TimerPhase.Ready, disk.phase)
    }

    @Test fun wakingBeforeDeadlineReschedulesTheRemainingTime() = runTest(dispatcher) {
        val model = open()
        model.configure(tenSeconds)
        model.start()
        runCurrent()
        advanceTimeBy(1_000)
        // elapsedRealtime includes sleep, the dispatcher delay uses uptime.
        sleptMs = 6_000
        model.foreground()
        advanceTimeBy(2_999)
        assertTrue(uploads.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(TimerPhase.Finished, model.timer.value.phase)
        assertEquals(110_000L, uploads.single().endedAtMs)
    }

    @Test fun reopeningBeforeTheDeadlineRearmsTheOriginalRun() = runTest(dispatcher) {
        val first = open()
        first.configure(tenSeconds)
        first.start()
        runCurrent()
        val id = (disk.phase as TimerPhase.Running).run.id
        first.viewModelScope.cancel()
        advanceTimeBy(4_750)
        val reopened = open()
        runCurrent()
        assertEquals(5_250L, reopened.timer.value.remainingAt(currentTime))
        advanceTimeBy(5_250)
        runCurrent()
        assertEquals(Session(id, 110_000, 10), uploads.single())
    }

    @Test fun aSlowUploadDoesNotBlockAnotherSessionOrReorderTheQueue() = runTest(dispatcher) {
        val model = open()
        val gate = CompletableDeferred<Unit>()
        uploadGate = gate
        repeat(2) {
            model.configure(tenSeconds)
            model.start()
            runCurrent()
            advanceTimeBy(10_000)
            runCurrent()
        }
        val sessions = disk.entries.map { it.session }
        assertEquals(2, sessions.size)
        assertEquals(listOf(sessions.first()), uploads)
        assertTrue(disk.entries.none { it.synced })
        gate.complete(Unit)
        runCurrent()
        assertEquals(sessions, uploads)
        assertTrue(disk.entries.all { it.synced })
        assertEquals(SyncPhase.Idle, model.sync.value.phase)
    }
}
