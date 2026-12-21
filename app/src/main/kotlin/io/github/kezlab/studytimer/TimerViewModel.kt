package io.github.kezlab.studytimer

import afsm.viewmodel.afsmHost
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

class TimerViewModel(
    private val store: Store,
    private val upload: suspend (Session) -> Boolean,
    private val now: () -> Moment = { Moment(SystemClock.elapsedRealtime(), System.currentTimeMillis()) },
) : ViewModel() {
    private var book = store.load()
    private val history = MutableStateFlow(book.entries)
    val entries = history.asStateFlow()

    private val pending = book.entries.filterNot { it.synced }.map { it.session }
    private val sender = afsmHost(
        machine = syncMachine,
        initialState = if (pending.isEmpty()) syncMachine.initialState else SyncState(SyncPhase.Offline, pending),
        commandHandler = { command: Upload, send ->
            val session = command.session
            val success = upload(session)
            if (success) {
                save(book.copy(entries = book.entries.map {
                    if (it.session.id == session.id) it.copy(synced = true) else it
                }))
            }
            send(SyncEvent.Result(session.id, success))
        },
    )
    val sync = sender.state

    private val restoredRun = (book.phase as? TimerPhase.Running)?.run
    private val wakeups = Channel<Unit>(Channel.CONFLATED)
    private val clock = afsmHost(
        machine = timerMachine,
        initialState = TimerState(if (restoredRun == null) book.phase else TimerPhase.Ready, book.plan),
        commandHandler = { command: TimerCommand, send ->
            when (command) {
                is TimerCommand.Wait -> {
                    val run = command.run
                    // A coroutine timeout can outlast the deadline after the device sleeps.
                    // Recalculate on resume even if the timer has not expired yet.
                    while (true) {
                        val left = run.remaining(now().elapsedMs)
                        if (left == 0L) break
                        withTimeoutOrNull(left) { wakeups.receive() }
                    }
                    send(TimerEvent.Stop(run.id, now().elapsedMs))
                }
                is TimerCommand.Record -> record(command.session)
            }
        },
    )
    val timer = clock.state

    init {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            timer.drop(1).collect { state ->
                // A focus completion and its new local row are saved together by record().
                if (state.phase != TimerPhase.Finished || state.data.mode == Mode.Break) {
                    save(book.copy(plan = state.data, phase = state.phase))
                }
            }
        }
        // Afsm initial state doesn't invoke entry actions. Explicitly re-arm only the timer.
        restoredRun?.let { run ->
            val at = now()
            val left = (run.endEpochMs - at.epochMs).coerceIn(0L, book.plan.seconds * 1_000L)
            clock.send(TimerEvent.Restore(run.copy(deadlineMs = at.elapsedMs + left)))
        }
    }

    private fun record(session: Session) {
        if (book.entries.any { it.session.id == session.id }) return
        save(book.copy(phase = TimerPhase.Finished, entries = book.entries + Entry(session)))
        sender.send(SyncEvent.Enqueue(session))
    }

    private fun save(next: Notebook) {
        book = next
        store.save(next)
        history.value = next.entries
    }

    fun configure(plan: Plan) = clock.send(TimerEvent.Configure(plan))
    fun start() = clock.send(TimerEvent.Start(UUID.randomUUID().toString(), now()))
    fun reset() = clock.send(TimerEvent.Reset)
    fun retry() = sender.send(SyncEvent.Retry)

    fun pause() {
        val running = timer.value.phase as? TimerPhase.Running ?: return
        clock.send(TimerEvent.Stop(running.run.id, now().elapsedMs))
    }

    fun foreground() {
        if (timer.value.phase is TimerPhase.Running) wakeups.trySend(Unit)
    }
}
