package io.github.kezlab.studytimer

import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class CommunityTest {
    @Test fun tiesShareRankAndTheWindowChangesTheOrder() {
        val rows = listOf(
            Member("a", "도", "bunny", "idle", 10, 35),
            Member("b", "나", "fox", "studying", 20, 20),
            Member("c", "가", "owl", "offline", 20, 40),
        )
        assertEquals(listOf(1, 1, 3), standings(rows, false).map { it.rank })
        assertEquals(listOf("c", "b", "a"), standings(rows, false).map { it.member.id })
        assertEquals(listOf("c", "a", "b"), standings(rows, true).map { it.member.id })
    }

    @Test fun presenceExpiresAtTheDeadlineAndPauseIsIdle() {
        val ready = timerMachine.initialState
        val focus = timerMachine.transition(ready, TimerEvent.Start("a", Moment(0, 0))).state
        assertEquals(Presence("studying", 1_499_000), focus.presence(1000))
        assertEquals(Presence("idle", 0), focus.presence(1_500_000))
        val paused = timerMachine.transition(focus, TimerEvent.Stop("a", 500)).state
        assertEquals("idle", paused.presence(600).activity)
        val rest = timerMachine.transition(ready, TimerEvent.Configure(Plan(Mode.Break))).state
        val active = timerMachine.transition(rest, TimerEvent.Start("b", Moment(0, 0))).state
        assertEquals(Presence("resting", 300_000), active.presence(0))
    }

    @Test fun companionFollowsTheActualTimerPhase() {
        val ready = timerMachine.initialState
        assertEquals(Pose.Ready, ready.pose())
        val active = timerMachine.transition(ready, TimerEvent.Start("a", Moment(0, 0))).state
        assertEquals(Pose.Read, active.pose())
        val paused = timerMachine.transition(active, TimerEvent.Stop("a", 1)).state
        assertEquals(Pose.Pause, paused.pose())
        val finished = timerMachine.transition(active, TimerEvent.Stop("a", 1_500_000)).state
        assertEquals(Pose.Done, finished.pose())
        val rest = timerMachine.transition(finished, TimerEvent.Start("b", Moment(1_500_000, 1_500_000))).state
        assertEquals(Pose.Rest, rest.pose())
        observe("AC-08") {
            put("pose", if (active.pose() == Pose.Read) "reading" else active.pose().name)
        }
    }

    @Test fun guestCreditUsesCompletedMinutesAndCannotDoubleCharge() {
        val first = Entry(Session("a", 1_000_000, 299))
        val second = Entry(Session("b", 1_001_000, 1))
        val wallet = Wallet().withGuestTime(listOf(first))
        assertEquals(4, wallet.points)
        assertEquals(wallet, wallet.localChange(Buddy.Otter, true))
        assertEquals(wallet, wallet.localChange(Buddy.Otter, false))
        val earned = wallet.withGuestTime(listOf(first, second, first))
        assertEquals(5, earned.points)
        val spent = earned.localChange(Buddy.Otter, true)
        assertEquals(0, spent.points)
        assertEquals(spent, spent.localChange(Buddy.Otter, true))
        assertEquals("otter", spent.localChange(Buddy.Otter, false).equipped)
        assertEquals(0, spent.withGuestTime(listOf(first, second)).points)
    }
}
