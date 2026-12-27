package io.github.kezlab.studytimer

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kezlab.inappmcp.SnapshotBudgetExceededException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class GuestCheckpointsTest {
    private val owner = ViewModelStore()
    private val disk = StudyModelTest.MemoryAccounts()
    private val api = StudyModelTest.FakeService()
    private val model by lazy {
        ViewModelProvider.create(owner, viewModelFactory {
            initializer { StudyModel(disk, api) { 0L } }
        })[StudyModel::class]
    }
    private val checkpoints = GuestCheckpoints(disk) { model }

    @Before fun before() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun after() {
        owner.clear()
        Dispatchers.resetMain()
    }

    @Test fun shopRestoreRebindsBothMachinesWithoutUploadingOrBuyingTwice() {
        val empty = checkpoints.capture(1024)
        val first = model.state.value.timer
        checkpoints.seed("shop")
        val withTime = model.state.value.timer
        assertNotSame(first, withTime)
        assertEquals(1, model.state.value.summary(0)["fixtureRows"])
        assertEquals(5L, model.state.value.summary(0)["points"])
        assertThrows(IllegalStateException::class.java) { checkpoints.seed("midnight") }
        assertThrows(SnapshotBudgetExceededException::class.java) { checkpoints.capture(1) }
        val before = checkpoints.capture(4096)
        repeat(2) { model.shop(Buddy.Otter, true) }
        model.shop(Buddy.Otter, false)
        assertEquals("otter", model.state.value.wallet.equipped)
        assertEquals(0L, model.state.value.summary(0)["points"])
        checkpoints.restore(before.payload)
        assertEquals(5L, model.state.value.summary(0)["points"])
        assertEquals(Wallet(), disk.wallet(null))
        checkpoints.restore(empty.payload)
        assertEquals(Notebook(), disk.notebook(null).load())
        assertEquals(0, model.state.value.summary(0)["fixtureRows"])
        assertEquals(0L, model.state.value.summary(0)["points"])
        assertTrue(model.state.value.timer.entries.value.isEmpty())
        assertEquals(SyncPhase.Idle, model.state.value.timer.sync.value.phase)
        assertTrue(api.uploads.isEmpty())
        observe("AC-10") {
            put("fixtureUploads", api.uploads.size)
            put("restoredPoints", model.state.value.summary(0).getValue("points") as Long)
        }
    }

    @Test fun midnightFixtureSplitsOneFocusWithoutCountingPauseOrRest() {
        val now = Instant.parse("2026-12-26T15:00:01Z").toEpochMilli()
        val zone = ZoneId.of("Asia/Seoul")
        val book = sampleNotebook("midnight", now, zone)
        assertTrue(book.entries.single().synced)
        val days = timeline(book.entries, book.rests, zone).toSortedMap().values.toList()
        assertEquals(listOf(120_000L, 180_000L), days.map { it.focusMs })
        assertEquals(listOf(0L, 60_000L), days.map { it.restMs })
        assertEquals(listOf(1, 1), days.map { it.count })
        assertEquals(5L, Wallet().withGuestTime(book.entries).points)
        assertTrue(book.rests.single().endedAtMs < now)
        assertThrows(IllegalStateException::class.java) { checkpoints.seed("freeMoney") }
    }

    @Test fun signingInBlocksCaptureAndEvenAPreviouslyAllowedRestore() {
        val empty = checkpoints.capture(1024)
        checkpoints.seed("shop")
        model.signIn("dummy01", "12341234", "학생")
        val account = model.state.value
        assertNotNull(account.profile)
        assertNotNull(checkpoints.restoreGuardError())
        assertThrows(IllegalStateException::class.java) { checkpoints.restore(empty.payload) }
        assertThrows(IllegalStateException::class.java) { checkpoints.capture(1024) }
        assertThrows(IllegalStateException::class.java) { checkpoints.seed("shop") }
        assertSame(account, model.state.value)
        assertFalse(account.summary(0).toString().contains("dummy01"))
        assertFalse(account.summary(0).toString().contains("학생"))
        model.logout()
        assertEquals(5L, model.state.value.summary(0)["points"])
    }

    @Test fun busyPausedAndOfflineGuestsCannotBeReplaced() {
        assertNotNull(model.state.value.copy(busy = true).blockedReason())
        val empty = checkpoints.capture(1024)
        val paused = Notebook(phase = TimerPhase.Paused(5_000))
        val offline = Notebook(entries = listOf(Entry(Session("pending", 123_000, 10))))
        for (book in listOf(paused, offline)) {
            disk.notebook(null).save(book)
            model.reopenNotebook()
            assertNotNull(checkpoints.restoreGuardError())
            assertThrows(IllegalStateException::class.java) { checkpoints.restore(empty.payload) }
            assertThrows(IllegalStateException::class.java) { checkpoints.seed("shop") }
            assertEquals(book, disk.notebook(null).load())
        }
    }
}
