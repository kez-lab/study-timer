package io.github.kezlab.studytimer

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.security.GeneralSecurityException

data class StudyState(
    val timer: TimerViewModel,
    val profile: Profile?,
    val wallet: Wallet,
    val dashboard: Dashboard? = null,
    val offline: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
)

class StudyModel(
    private val storage: AccountStore,
    private val api: StudyService,
    private val elapsed: () -> Long = { SystemClock.elapsedRealtime() },
) : ViewModel() {
    private val machines = ViewModelStore()
    private var auth = storage.access()
    private val current = MutableStateFlow(open(auth))
    val state = current.asStateFlow()
    private val network = Mutex()
    private val updates = Channel<Unit>(Channel.CONFLATED)
    private var pullHistory = true

    // Bind the upload function and both Afsm machines to one account for their entire lifetime.
    private fun open(session: Access?): StudyState {
        val owner = session?.profile?.id
        val factory = viewModelFactory {
            initializer {
                TimerViewModel(storage.notebook(owner), upload = { api.upload(it, session) })
            }
        }
        val timer = ViewModelProvider.create(machines, factory)[TimerViewModel::class]
        return StudyState(timer, session?.profile, storage.wallet(owner))
    }

    private fun switch(session: Access?, message: String? = null) {
        storage.setAccess(session)
        auth = session
        reopenNotebook(message)
    }

    // After a store change, discard both machines and bind fresh ones to the current owner.
    internal fun reopenNotebook(message: String? = null) {
        machines.clear()
        current.value = open(auth).copy(message = message)
        refresh(history = true)
    }

    override fun onCleared() = machines.clear()

    init {
        viewModelScope.launch {
            for (signal in updates) network.withLock {
                val session = auth ?: return@withLock
                val timer = current.value.timer
                try {
                    val board = api.dashboard(session, timer.timer.value.presence(elapsed()))
                    if (auth !== session || board.profile.id != session.profile.id) return@withLock
                    if (board.wallet != current.value.wallet) storage.saveWallet(session.profile.id, board.wallet)
                    current.value = current.value.copy(profile = board.profile, dashboard = board,
                        wallet = board.wallet, offline = false)
                    if (pullHistory) {
                        pullHistory = false
                        val rows = api.sessions(session)
                        if (auth === session) timer.restoreHistory(rows)
                    }
                } catch (e: IOException) {
                    if (auth !== session) return@withLock
                    pullHistory = true
                    if (e is ServiceProblem && e.status == 401) expire()
                    else current.value = current.value.copy(offline = true, dashboard = null)
                }
            }
        }
    }

    fun refresh(history: Boolean = false) {
        if (auth == null) return
        if (history) pullHistory = true
        updates.trySend(Unit)
    }

    fun dismissMessage() {
        current.value = current.value.copy(message = null)
    }

    private fun expire() = switch(null, "로그인이 만료됐어요. 다시 로그인해 주세요.")

    fun signIn(login: String, password: String, nickname: String?) {
        if (auth != null || current.value.busy) return
        current.value = current.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                val next = api.signIn(login, password, nickname)
                switch(next)
                current.value.timer.retry()
            } catch (e: IOException) {
                current.value = current.value.copy(busy = false, message = e.explanation())
            } catch (_: GeneralSecurityException) {
                current.value = current.value.copy(busy = false, message = "기기에 로그인을 저장하지 못했어요.")
            }
        }
    }

    fun logout() {
        val session = auth ?: return
        switch(null)
        val guest = current.value.timer
        viewModelScope.launch {
            try {
                api.logout(session)
            } catch (_: IOException) {
                if (current.value.timer === guest) {
                    current.value = current.value.copy(message = "이 기기에서 로그아웃했어요. 서버 연결을 확인해 주세요.")
                }
            }
        }
    }

    private fun change(action: suspend (Access) -> String) {
        val session = auth ?: return
        if (current.value.busy) return
        current.value = current.value.copy(busy = true, message = null)
        viewModelScope.launch {
            network.withLock {
                if (auth !== session) return@withLock
                try {
                    val notice = action(session)
                    if (auth !== session) return@withLock
                    current.value = current.value.copy(busy = false, message = notice)
                    refresh()
                } catch (e: IOException) {
                    if (auth !== session) return@withLock
                    if (e is ServiceProblem && e.status == 401) expire()
                    else {
                        current.value = current.value.copy(busy = false, message = e.explanation())
                        refresh()
                    }
                }
            }
        }
    }

    fun rename(name: String) = change { session ->
        val profile = api.nickname(session, name)
        if (auth === session) {
            current.value = current.value.copy(profile = profile)
            storage.setAccess(Access(session.token, profile))
        }
        "닉네임을 바꿨어요."
    }

    fun friend(action: String, target: String) = change { session ->
        api.friends(session, action, target)
        when (action) {
            "request" -> "친구 요청을 보냈어요."
            "accept" -> "친구가 되었어요."
            "remove" -> "친구 목록에서 삭제했어요."
            "decline" -> "요청을 거절했어요."
            else -> "요청을 취소했어요."
        }
    }

    fun shop(buddy: Buddy, buy: Boolean) {
        val notice = if (buy) "구매했어요. 함께할 캐릭터로 선택해 보세요." else "함께할 친구를 바꿨어요."
        if (auth == null) {
            val updated = current.value.wallet.withGuestTime(current.value.timer.entries.value)
                .localChange(buddy, buy)
            storage.saveWallet(null, updated)
            current.value = current.value.copy(wallet = updated, message = notice)
        } else change { session ->
            val updated = api.shop(session, buddy, buy)
            if (auth === session) {
                storage.saveWallet(session.profile.id, updated)
                current.value = current.value.copy(wallet = updated)
            }
            notice
        }
    }
}

private fun IOException.explanation(): String = when ((this as? ServiceProblem)?.reason) {
    "login_taken" -> "이미 사용 중인 아이디예요."
    "invalid_credentials" -> "아이디와 비밀번호를 확인해 주세요."
    "invalid_login" -> "아이디는 영문, 숫자, 밑줄로 4~24자까지 쓸 수 있어요."
    "invalid_password" -> "비밀번호는 8~128자로 입력해 주세요."
    "invalid_nickname" -> "닉네임은 한글, 영문, 숫자, 공백, 밑줄, 하이픈으로 1~16자까지 쓸 수 있어요."
    "self_request" -> "내 코드는 입력할 수 없어요."
    "unknown_code", "invalid_code" -> "친구 코드를 확인해 주세요."
    "already_requested" -> "이미 친구이거나 기다리는 요청이 있어요."
    "request_unavailable" -> "이미 처리된 요청이에요."
    "insufficient_points" -> "포인트가 부족해요."
    "not_owned" -> "먼저 캐릭터를 구매해 주세요."
    else -> "서버에 연결할 수 없어요. 연결을 확인하고 다시 시도해 주세요."
}
