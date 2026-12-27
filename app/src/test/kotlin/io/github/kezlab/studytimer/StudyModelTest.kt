package io.github.kezlab.studytimer

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class StudyModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owner = ViewModelStore()
    private val disk = MemoryAccounts()
    private val service = FakeService()
    private val model by lazy {
        ViewModelProvider.create(owner, viewModelFactory {
            initializer { StudyModel(disk, service) { 0L } }
        })[StudyModel::class]
    }

    @Before fun before() = Dispatchers.setMain(dispatcher)

    @After fun after() {
        owner.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun logoutWhileLoadingCannotReplaceTheNewOwnersRecords() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        service.gate = gate
        model.signIn("alice", "12341234", "가을")
        runCurrent()
        assertEquals("alice", model.state.value.profile?.id)
        assertTrue(service.started)
        model.logout()
        assertNull(disk.access())
        model.signIn("bobby", "12341234", "겨울")
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("bobby", model.state.value.profile?.id)
        assertEquals("bobby", model.state.value.dashboard?.profile?.id)
        assertEquals("bobby", model.state.value.timer.entries.value.single().session.id)
        assertEquals(listOf("alice"), service.revoked)
        model.logout()
        runCurrent()
        assertTrue(model.state.value.timer.entries.value.isEmpty())
    }

    @Test fun expiryReturnsToGuestButNetworkLossKeepsTheNotebook() = runTest(dispatcher) {
        model.signIn("alice", "12341234", "가을")
        runCurrent()
        service.error = IOException()
        model.refresh()
        runCurrent()
        assertTrue(model.state.value.offline)
        assertNull(model.state.value.dashboard)
        assertEquals("alice", model.state.value.timer.entries.value.single().session.id)
        service.error = ServiceProblem(401, "unauthorized")
        model.refresh()
        runCurrent()
        assertNull(model.state.value.profile)
        assertNull(disk.access())
        assertTrue(model.state.value.timer.entries.value.isEmpty())
        assertEquals("alice", disk.notebook("alice").load().entries.single().session.id)
    }

    @Test fun unsentWorkAndGuestPurchasesStayWithTheirOwner() = runTest(dispatcher) {
        disk.notebook(null).save(Notebook(entries = listOf(Entry(Session("guest", 800_000, 300)))))
        model.shop(Buddy.Otter, true)
        model.signIn("alice", "12341234", "가을")
        runCurrent()
        assertFalse("otter" in model.state.value.wallet.owned)
        assertTrue(service.uploads.isEmpty())
        model.logout()
        runCurrent()
        model.state.value.timer.retry()
        runCurrent()
        assertEquals(listOf("guest" to null), service.uploads)
        assertTrue("otter" in model.state.value.wallet.owned)
    }

    internal class MemoryAccounts : AccountStore {
        private var saved: Access? = null
        private val books = mutableMapOf<String?, Notebook>()
        private val wallets = mutableMapOf<String?, Wallet>()
        override fun access() = saved
        override fun setAccess(auth: Access?) { saved = auth }
        override fun notebook(owner: String?) = object : Store {
            override fun load() = books[owner] ?: Notebook()
            override fun save(notebook: Notebook) { books[owner] = notebook }
        }
        override fun wallet(owner: String?) = wallets[owner] ?: Wallet()
        override fun saveWallet(owner: String?, wallet: Wallet) { wallets[owner] = wallet }
    }

    internal class FakeService : StudyService {
        val revoked = mutableListOf<String>()
        val uploads = mutableListOf<Pair<String, String?>>()
        var gate: CompletableDeferred<Unit>? = null
        var started = false
        var error: IOException? = null
        override suspend fun upload(session: Session, auth: Access?): Boolean {
            uploads.add(session.id to auth?.profile?.id)
            return true
        }
        override suspend fun signIn(login: String, password: String, nickname: String?) =
            Access(login, Profile(login, nickname ?: login, "12345678"))
        override suspend fun logout(auth: Access) { revoked.add(auth.profile.id) }
        override suspend fun sessions(auth: Access): List<Session> {
            started = true
            gate?.await()
            return listOf(Session(auth.profile.id, 50_000, 10))
        }
        override suspend fun dashboard(auth: Access, presence: Presence): Dashboard {
            error?.let { throw it }
            return Dashboard(auth.profile, emptyList(), emptyList(), emptyList(), Wallet())
        }
        override suspend fun nickname(auth: Access, name: String) = auth.profile.copy(nickname = name)
        override suspend fun friends(auth: Access, action: String, target: String) = Unit
        override suspend fun shop(auth: Access, buddy: Buddy, buy: Boolean) = Wallet()
    }
}
