package io.github.kezlab.studytimer

import afsm.core.AfsmDefaultMachine
import afsm.core.AfsmGraph
import afsm.core.AfsmState
import afsm.core.afsmMachine

sealed interface SyncPhase {
    data object Idle : SyncPhase
    data object Sending : SyncPhase
    data object Offline : SyncPhase
}

typealias SyncState = AfsmState<SyncPhase, List<Session>>
data class Upload(val session: Session)

sealed interface SyncEvent {
    data class Enqueue(val session: Session) : SyncEvent
    data class Result(val id: String, val success: Boolean) : SyncEvent
    data object Retry : SyncEvent
}

// Only the head is in flight. Failure leaves the identical session at the front.
@AfsmGraph(id = "Sync", fileName = "Sync.mmd")
val syncMachine: AfsmDefaultMachine<SyncState, SyncEvent, Upload> = afsmMachine {
    initial(SyncPhase.Idle, emptyList())
    phase(SyncPhase.Idle) {
        on<SyncEvent.Enqueue> {
            updateData { _, event -> listOf(event.session) }
            transitionTo(SyncPhase.Sending)
        }
        on<SyncEvent.Result> { ignore(reason = "No active upload") }
        on<SyncEvent.Retry> { ignore(reason = "Nothing pending") }
    }
    phase(SyncPhase.Sending) {
        onEnter { command("Upload first") { Upload(data.first()) } }
        on<SyncEvent.Enqueue> {
            updateData { queue, event -> queue + event.session }
        }
        on<SyncEvent.Retry> { ignore(reason = "Upload already in flight") }
        on<SyncEvent.Result> {
            ignore(reason = "Stale response", condition = { event.id != data.first().id })
            case("failed", condition = { event.id == data.first().id && !event.success }) {
                transitionTo(SyncPhase.Offline)
            }
            case("uploaded last", condition = {
                event.id == data.first().id && event.success && data.size == 1
            }) {
                updateData { emptyList() }
                transitionTo(SyncPhase.Idle)
            }
            case("more pending", condition = {
                event.id == data.first().id && event.success && data.size > 1
            }) {
                updateData { drop(1) }
                command("Upload next") { Upload(data.first()) }
            }
        }
    }
    phase(SyncPhase.Offline) {
        on<SyncEvent.Enqueue> {
            updateData { queue, event -> queue + event.session }
            transitionTo(SyncPhase.Sending)
        }
        on<SyncEvent.Result> { ignore(reason = "No active upload") }
        on<SyncEvent.Retry> { transitionTo(SyncPhase.Sending) }
    }
}
