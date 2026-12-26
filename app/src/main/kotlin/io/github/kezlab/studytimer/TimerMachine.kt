package io.github.kezlab.studytimer

import afsm.core.AfsmDefaultMachine
import afsm.core.AfsmGraph
import afsm.core.AfsmInvocationKey
import afsm.core.afsmMachine
import io.github.kezlab.studytimer.TimerPhase.*

val deadlineKey = AfsmInvocationKey("timer/deadline")

@AfsmGraph(id = "Timer", fileName = "Timer.mmd")
val timerMachine: AfsmDefaultMachine<TimerState, TimerEvent, TimerCommand> = afsmMachine {
    initial(Ready, Plan())

    phase(Ready) {
        on<TimerEvent.Configure> { updateData { _, event -> event.plan } }
        on<TimerEvent.Start> {
            transitionTo<Running> { event.runningFor(data.seconds * 1_000L) }
        }
        on<TimerEvent.Restore> {
            transitionTo<Running> { Running(event.run) }
        }
        on<TimerEvent.Stop> { ignore(reason = "Timer already reset") }
    }

    phase<Running> {
        onEnter {
            invoke(deadlineKey, label = "Await deadline") { TimerCommand.Wait(phase.run) }
        }
        on<TimerEvent.Start> { ignore(reason = "Already running") }
        on<TimerEvent.Reset> { transitionTo(Ready) }

        on<TimerEvent.Stop> {
            ignore(reason = "Previous run", condition = { event.id != phase.run.id })

            case("pause", condition = {
                event.id == phase.run.id && event.atMs < phase.run.deadlineMs
            }) {
                transitionTo<Paused> {
                    val left = phase.run.remaining(event.atMs)
                    Paused(left, phase.run.activeUntil(data.seconds, left))
                }
            }
            case("focus complete", condition = {
                event.id == phase.run.id && event.atMs >= phase.run.deadlineMs && data.mode == Mode.Focus
            }) {
                command("Record focus") {
                    TimerCommand.Record(phase.run.complete(data.seconds))
                }
                transitionTo(Finished)
            }
            case("break complete", condition = {
                event.id == phase.run.id && event.atMs >= phase.run.deadlineMs && data.mode == Mode.Break
            }) {
                command("Record local break") { TimerCommand.RecordRest(phase.run.complete(data.seconds)) }
                transitionTo(Finished)
            }
        }
    }

    phase<Paused> {
        on<TimerEvent.Start> {
            transitionTo<Running> { event.runningFor(phase.remainingMs, phase.prior) }
        }
        on<TimerEvent.Reset> { transitionTo(Ready) }
        on<TimerEvent.Stop> { ignore(reason = "Already paused") }
    }

    phase(Finished) {
        on<TimerEvent.Configure> {
            updateData { _, event -> event.plan }
            transitionTo(Ready)
        }
        on<TimerEvent.Start> {
            updateData { next() }
            transitionTo<Running> { event.runningFor(data.seconds * 1_000L) }
        }
        on<TimerEvent.Stop> { ignore(reason = "Already finished") }
    }
}
