package io.github.kezlab.studytimer

import afsm.core.AfsmCommandInvocation
import afsm.test.*
import org.junit.Test

class TimerMachineTest {
    private val ready = timerMachine.initialState
    private val start = TimerEvent.Start("a", Moment(1_000, 20_000))
    private val running = timerMachine.transition(ready, start).state
    private val run = Run("a", 1_501_000, 1_520_000)
    private val expire = TimerEvent.Stop("a", run.deadlineMs)

    @Test fun startOwnsOneCancellableDeadline() {
        timerMachine.transition(ready, start).assertTransitioned()
            .assertPhase(TimerPhase.Running(run))
            .assertCommandInvocations(AfsmCommandInvocation.Start(deadlineKey, TimerCommand.Wait(run)))
        timerMachine.transition(running, start).assertIgnored()
        timerMachine.transition(running, TimerEvent.Configure(Plan())).assertInvalid()
    }

    @Test fun pauseAndResumePreserveExactTimeAndRejectThePreviousRun() {
        val paused = timerMachine.transition(running, TimerEvent.Stop("a", 60_500))
            .assertPhase(TimerPhase.Paused(1_440_500, listOf(Span(20_000, 79_500)))).assertNoCommands().state
        timerMachine.transition(paused, expire).assertIgnored()
        val resumed = timerMachine.transition(paused, TimerEvent.Start("b", Moment(101_000, 120_000)))
            .assertPhase(TimerPhase.Running(Run("b", 1_541_500, 1_560_500, listOf(Span(20_000, 79_500))))).state
        timerMachine.transition(resumed, expire).assertIgnored().assertNoCommands()
        timerMachine.transition(resumed, TimerEvent.Stop("b", 1_600_000))
            .assertCommands(TimerCommand.Record(Session("b", 1_560_500, 1_500,
                listOf(Span(20_000, 79_500), Span(120_000, 1_560_500)))))
    }

    @Test fun resetDoesNotAwardTime() {
        val reset = timerMachine.transition(running, TimerEvent.Reset)
            .assertState(ready).assertNoCommands().state
        timerMachine.transition(reset, expire).assertIgnored()
        timerMachine.transition(ready, TimerEvent.Reset).assertInvalid()
    }

    @Test fun exactlyAtDeadlineFocusCountsOnceAndBreakNeverCounts() {
        val finished = timerMachine.transition(running, expire)
            .assertPhase(TimerPhase.Finished)
            .assertCommands(TimerCommand.Record(Session("a", 1_520_000, 1_500))).state
        timerMachine.transition(finished, expire).assertIgnored().assertNoCommands()
        val rest = timerMachine.transition(finished, TimerEvent.Start("c", Moment(0, 1_000)))
            .assertPhase(TimerPhase.Running(Run("c", 300_000, 301_000))).state
        val done = timerMachine.transition(rest, TimerEvent.Stop("c", 300_010))
            .assertPhase(TimerPhase.Finished)
            .assertCommands(TimerCommand.RecordRest(Session("c", 301_000, 300))).state
        timerMachine.transition(done, start).assertState(running)
    }
}
