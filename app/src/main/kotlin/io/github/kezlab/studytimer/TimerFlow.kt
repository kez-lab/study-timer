package io.github.kezlab.studytimer

import afsm.core.AfsmState
import kotlinx.serialization.Serializable

@Serializable
enum class Mode { Focus, Break }

@Serializable
data class Plan(
    val mode: Mode = Mode.Focus,
    val focusSeconds: Int = 25 * 60,
    val breakSeconds: Int = 5 * 60,
) {
    init {
        require(focusSeconds in 1..5_940 && breakSeconds in 1..5_940)
    }

    val seconds get() = if (mode == Mode.Focus) focusSeconds else breakSeconds
    fun next() = copy(mode = if (mode == Mode.Focus) Mode.Break else Mode.Focus)
}

// Intervals use monotonic time. Civil time is for history and restoring across restarts.
data class Moment(val elapsedMs: Long, val epochMs: Long)

@Serializable
data class Run(val id: String, val deadlineMs: Long, val endEpochMs: Long) {
    fun remaining(nowMs: Long) = (deadlineMs - nowMs).coerceAtLeast(0)
}

@Serializable
data class Session(val id: String, val endedAtMs: Long, val seconds: Int)

@Serializable
sealed interface TimerPhase {
    @Serializable
    data object Ready : TimerPhase
    @Serializable
    data class Running(val run: Run) : TimerPhase
    @Serializable
    data class Paused(val remainingMs: Long) : TimerPhase
    @Serializable
    data object Finished : TimerPhase
}

typealias TimerState = AfsmState<TimerPhase, Plan>

fun TimerState.remainingAt(nowMs: Long): Long = when (val step = phase) {
    TimerPhase.Ready -> data.seconds * 1_000L
    is TimerPhase.Running -> step.run.remaining(nowMs)
    is TimerPhase.Paused -> step.remainingMs
    TimerPhase.Finished -> 0L
}

sealed interface TimerEvent {
    data class Configure(val plan: Plan) : TimerEvent
    data class Start(val id: String, val now: Moment) : TimerEvent {
        fun runningFor(ms: Long) = TimerPhase.Running(Run(id, now.elapsedMs + ms, now.epochMs + ms))
    }
    data class Restore(val run: Run) : TimerEvent
    // Both the pause button and the deadline use the same ordering rule.
    data class Stop(val id: String, val atMs: Long) : TimerEvent
    data object Reset : TimerEvent
}

sealed interface TimerCommand {
    data class Wait(val run: Run) : TimerCommand
    data class Record(val session: Session) : TimerCommand
}
