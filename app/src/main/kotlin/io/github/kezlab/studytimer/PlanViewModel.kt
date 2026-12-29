package io.github.kezlab.studytimer

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * BEFORE (Unoptimized):
 * High-frequency 50ms [remainingMs] updates live inside the monolithic [PlanUiState],
 * invalidating every reader of [uiState] 20 times per second while the timer is running.
 */
data class PlanUiState(
    val remainingMs: Long = 25 * 60 * 1_000L,
    val totalDurationMs: Long = 25 * 60 * 1_000L,
    val isRunning: Boolean = false,
    val selectedPresetId: String = "p25",
    val goalQuery: String = "",
    val selectedCategory: PlanCategory = PlanCategory.ALL,
    val plans: List<StudyPlanItem> = PlanSeedData.createInitialPlans(),
    val isGoalDialogOpen: Boolean = false,
    val isTipPopupVisible: Boolean = false,
    val errorShakeTrigger: Int = 0,
    val validationErrorCount: Int = 0,
    val impressionCount: Int = 0,
    val customMinutesInput: String = "25",
    val dialogError: String? = null,
)

class PlanViewModel(
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PlanUiState())
    val uiState: StateFlow<PlanUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var latestTimer: TimerState? = null
    private var lastValidationError: String? = null

    fun syncTimer(timer: TimerState) {
        latestTimer = timer
        val totalMs = (timer.data.seconds * 1_000L).coerceAtLeast(1_000L)
        val running = timer.phase is TimerPhase.Running
        val matchedPreset = PlanSeedData.presets.firstOrNull { it.minutes * 60 == timer.data.seconds }?.id.orEmpty()
        _uiState.update {
            it.copy(
                remainingMs = timer.remainingAt(elapsedRealtime()),
                totalDurationMs = totalMs,
                isRunning = running,
                selectedPresetId = matchedPreset,
                customMinutesInput = if (it.isGoalDialogOpen) it.customMinutesInput else (timer.data.seconds / 60).coerceAtLeast(1).toString(),
            )
        }
        if (running) {
            startTicker()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (true) {
                delay(50L)
                val snapshot = latestTimer ?: break
                if (snapshot.phase !is TimerPhase.Running) break
                _uiState.update {
                    it.copy(remainingMs = snapshot.remainingAt(elapsedRealtime()))
                }
            }
        }
    }

    fun onGoalQueryChange(newValue: String) {
        val nextError = validatePlanGoal(newValue)
        val incremented = nextError != null && nextError != lastValidationError
        lastValidationError = nextError
        _uiState.update {
            it.copy(
                goalQuery = newValue,
                validationErrorCount = if (incremented) it.validationErrorCount + 1 else it.validationErrorCount,
                errorShakeTrigger = if (incremented) it.errorShakeTrigger + 1 else it.errorShakeTrigger,
            )
        }
    }

    fun clearGoalQuery() {
        lastValidationError = null
        _uiState.update { it.copy(goalQuery = "") }
    }

    fun selectCategory(category: PlanCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun addOrValidateGoal(targetMinutes: Int) {
        val current = _uiState.value
        val trimmed = current.goalQuery.trim()
        val error = if (trimmed.isEmpty()) "추가할 공부 목표를 입력해 주세요." else validatePlanGoal(current.goalQuery)
        if (error != null) {
            _uiState.update {
                it.copy(
                    validationErrorCount = it.validationErrorCount + 1,
                    errorShakeTrigger = it.errorShakeTrigger + 1,
                )
            }
            return
        }
        val nextId = (current.plans.maxOfOrNull { it.id } ?: 0L) + 1L
        val created = StudyPlanItem(
            id = nextId,
            title = trimmed,
            subject = "직접 추가",
            category = PlanCategory.FOCUS,
            durationMinutes = targetMinutes.coerceAtLeast(5),
            focusScore = 95,
            completed = false,
            memo = "새로 추가한 공부 목표입니다. 집중 타이머와 함께 진행 상태를 체크하세요.",
            checklist = listOf("목표 범위 확인", "집중 타이머 실행", "핵심 요약 기록"),
            createdAtMillis = System.currentTimeMillis(),
        )
        lastValidationError = null
        _uiState.update {
            it.copy(
                goalQuery = "",
                plans = listOf(created) + it.plans,
            )
        }
    }

    fun togglePlanCompleted(id: Long) {
        _uiState.update { state ->
            state.copy(
                plans = state.plans.map { item ->
                    if (item.id == id) {
                        val nextDone = !item.completed
                        item.copy(
                            completed = nextDone,
                            category = if (nextDone) PlanCategory.DONE else PlanCategory.FOCUS,
                        )
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun toggleTipPopup() {
        _uiState.update { it.copy(isTipPopupVisible = !it.isTipPopupVisible) }
    }

    fun dismissTipPopup() {
        _uiState.update { it.copy(isTipPopupVisible = false) }
    }

    fun openGoalDialog(currentSeconds: Int) {
        _uiState.update {
            it.copy(
                isGoalDialogOpen = true,
                customMinutesInput = (currentSeconds / 60).coerceAtLeast(1).toString(),
                dialogError = null,
            )
        }
    }

    fun dismissGoalDialog() {
        _uiState.update { it.copy(isGoalDialogOpen = false, dialogError = null) }
    }

    fun onCustomMinutesChange(input: String) {
        val digitsOnly = input.filter { it.isDigit() }.take(3)
        val parsed = digitsOnly.toIntOrNull()
        val err = when {
            digitsOnly.isEmpty() -> "분 단위를 입력해 주세요."
            parsed == null || parsed !in 1..180 -> "1분에서 180분 사이로 설정해 주세요."
            else -> null
        }
        _uiState.update { it.copy(customMinutesInput = digitsOnly, dialogError = err) }
    }

    fun confirmCustomMinutes(): Int? {
        val parsed = _uiState.value.customMinutesInput.toIntOrNull()
        if (parsed == null || parsed !in 1..180) {
            _uiState.update { it.copy(dialogError = "1분에서 180분 사이로 설정해 주세요.") }
            return null
        }
        _uiState.update { it.copy(isGoalDialogOpen = false, dialogError = null) }
        return parsed
    }

    fun recordCardImpression() {
        _uiState.update { it.copy(impressionCount = it.impressionCount + 1) }
    }
}
