package io.github.kezlab.studytimer

import afsm.test.*
import org.junit.Test

class SyncMachineTest {
    private val first = Session("a", 2_000_000, 1_500)
    private val second = Session("b", 4_000_000, 1_500)
    private val idle = syncMachine.initialState

    @Test fun retrySameSessionAndContinueWithNextOne() {
        val sending = syncMachine.transition(idle, SyncEvent.Enqueue(first))
            .assertCommands(Upload(first)).state
        syncMachine.transition(sending, SyncEvent.Retry).assertIgnored()
        syncMachine.transition(sending, SyncEvent.Result("b", true)).assertIgnored()
        val queued = syncMachine.transition(sending, SyncEvent.Enqueue(second)).assertNoCommands().state
        val failed = syncMachine.transition(queued, SyncEvent.Result("a", false))
            .assertPhase(SyncPhase.Offline).assertNoCommands().state
        val retry = syncMachine.transition(failed, SyncEvent.Retry)
            .assertCommands(Upload(first)).state
        val next = syncMachine.transition(retry, SyncEvent.Result("a", true))
            .assertCommands(Upload(second)).state
        syncMachine.transition(next, SyncEvent.Result("a", true)).assertIgnored()
        syncMachine.transition(next, SyncEvent.Result("b", true)).assertState(idle)
    }
}
