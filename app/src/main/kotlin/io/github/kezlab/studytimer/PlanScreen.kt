package io.github.kezlab.studytimer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.packInts
import androidx.compose.ui.util.unpackInt1
import androidx.compose.ui.util.unpackInt2
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * AFTER (Optimized with jetpack-compose-performance):
 * 1. Root never reads 50ms [PlanViewModel.remainingMs]; only leaf Draw/Text scopes subscribe.
 * 2. Backwards write (`visibleCardCount`) and root `firstVisibleItemScrollOffset` read removed.
 * 3. Scroll-to-top FAB isolated with Compose 1.13+ `computedStateOf`.
 * 4. `itemsIndexed` with primitive `Long` `key` + `contentType`, `mutableStateSetOf`, and per-card `computedStateOf`.
 * 5. `LocalDensity`, `ZoneId`, and `DateTimeFormatter` hoisted once at screen scope.
 */
@Composable
fun PlanScreen(
    timer: TimerState,
    todaySummary: StudyDay,
    onProfile: () -> Unit,
    onConfigure: (Plan) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    showRecompBadges: Boolean = false,
    planViewModel: PlanViewModel = viewModel(),
) {
    LaunchedEffect(timer) {
        planViewModel.syncTimer(timer)
    }

    // In-memory ViewModel StateFlow without cold upstream work -> collectAsState avoids Lifecycle observer overhead
    val uiState by planViewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Hoist CompositionLocals and heavy formatters out of LazyColumn items
    val fontScale = LocalDensity.current.fontScale
    val zoneId = remember { ZoneId.systemDefault() }
    val timestampFormatter = remember { DateTimeFormatter.ofPattern("MM.dd HH:mm", Locale.KOREA) }

    // Explicit `remember` keys cache O(N) list filtering across unrelated state updates
    val filteredPlans = remember(uiState.plans, uiState.selectedCategory, uiState.goalQuery) {
        val query = uiState.goalQuery.trim()
        uiState.plans.filter { item ->
            val matchesCategory = when (uiState.selectedCategory) {
                PlanCategory.ALL -> true
                PlanCategory.DONE -> item.completed
                else -> item.category == uiState.selectedCategory && !item.completed
            }
            val matchesQuery = query.isEmpty() ||
                item.title.contains(query, ignoreCase = true) ||
                item.subject.contains(query, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    // Zero-allocation primitive packing instead of Pair<Int, Int>
    val packedSummary = remember(uiState.plans) {
        var done = 0
        var minutes = 0
        for (i in uiState.plans.indices) {
            val plan = uiState.plans[i]
            if (plan.completed) done += 1
            minutes += plan.durationMinutes
        }
        packInts(done, minutes)
    }
    val completedCount = unpackInt1(packedSummary)
    val totalPlannedMinutes = unpackInt2(packedSummary)

    // O(1) SnapshotStateSet instead of O(N) mutableStateListOf
    val expandedIds = remember { mutableStateSetOf<Long>() }
    val validationError = remember(uiState.goalQuery) { validatePlanGoal(uiState.goalQuery) }

    val currentTimer by rememberUpdatedState(timer)
    val currentOnReset by rememberUpdatedState(onReset)
    val currentOnConfigure by rememberUpdatedState(onConfigure)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnPause by rememberUpdatedState(onPause)

    val applyMinutes: (Int) -> Unit = remember {
        { minutes ->
            val latest = currentTimer
            val wasRunning = latest.phase is TimerPhase.Running
            if (latest.phase != TimerPhase.Ready && latest.phase != TimerPhase.Finished) {
                currentOnReset()
            }
            currentOnConfigure(latest.data.copy(mode = Mode.Focus).withSeconds(minutes * 60))
            if (wasRunning) {
                currentOnStart()
            }
        }
    }

    val onStartOrPause: () -> Unit = remember {
        {
            if (currentTimer.phase is TimerPhase.Running) currentOnPause() else currentOnStart()
        }
    }
    val onOpenGoalDialog: () -> Unit = remember(planViewModel) {
        { planViewModel.openGoalDialog(currentTimer.data.seconds) }
    }
    val onAddGoal: () -> Unit = remember(planViewModel) {
        { planViewModel.addOrValidateGoal((currentTimer.data.seconds / 60).coerceAtLeast(15)) }
    }
    val onSelectPreset: (PlanPreset) -> Unit = remember(applyMinutes) {
        { preset -> applyMinutes(preset.minutes) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .recompBadge("PlanScreen", showRecompBadges),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header_section", contentType = "header") {
                PageTitle("공부 계획", onProfile) {
                    PlanImpressionText(
                        impressionCountFlow = planViewModel.impressionCount,
                        filteredCount = filteredPlans.size,
                    )
                }
                Spacer(Modifier.height(6.dp))
                PlanTimerHero(
                    timer = timer,
                    remainingMsFlow = planViewModel.remainingMs,
                    totalDurationMs = uiState.totalDurationMs,
                    selectedPresetId = uiState.selectedPresetId,
                    isTipVisible = uiState.isTipPopupVisible,
                    onSelectPreset = onSelectPreset,
                    onToggleTip = planViewModel::toggleTipPopup,
                    onDismissTip = planViewModel::dismissTipPopup,
                    showRecompBadges = showRecompBadges,
                )
                Spacer(Modifier.height(10.dp))
                PlanControlBar(
                    isRunning = uiState.isRunning,
                    isActive = timer.phase != TimerPhase.Ready && timer.phase != TimerPhase.Finished,
                    onStartOrPause = onStartOrPause,
                    onOpenGoalDialog = onOpenGoalDialog,
                    onReset = onReset,
                    showRecompBadges = showRecompBadges,
                )
                Spacer(Modifier.height(10.dp))
                PlanGoalInputSection(
                    goalQuery = uiState.goalQuery,
                    selectedCategory = uiState.selectedCategory,
                    validationError = validationError,
                    validationErrorCount = uiState.validationErrorCount,
                    errorShakeTrigger = uiState.errorShakeTrigger,
                    onQueryChange = planViewModel::onGoalQueryChange,
                    onClearQuery = planViewModel::clearGoalQuery,
                    onAddGoal = onAddGoal,
                    onSelectCategory = planViewModel::selectCategory,
                    showRecompBadges = showRecompBadges,
                )
                Spacer(Modifier.height(10.dp))
                PlanSummaryCard(
                    completedCount = completedCount,
                    totalCount = uiState.plans.size,
                    totalPlannedMinutes = totalPlannedMinutes,
                    todayFocusMs = todaySummary.focusMs,
                    showRecompBadges = showRecompBadges,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle("과목 체크리스트", Modifier.weight(1f))
                    Hint("${filteredPlans.size}개 항목")
                }
            }

            if (filteredPlans.isEmpty()) {
                item(key = "empty_hint", contentType = "empty") {
                    Hint(
                        "조건에 맞는 공부 계획이 없어요. 검색어나 필터를 바꿔 보세요.",
                        Modifier.padding(vertical = 20.dp),
                    )
                }
            }

            itemsIndexed(
                items = filteredPlans,
                key = { _, item -> item.id },
                contentType = { _, item -> item.type },
            ) { index, item ->
                // Per-card computedStateOf isolates expansion reads from the outer itemsIndexed scope
                val isExpandedState = remember(item.id, expandedIds) {
                    computedStateOf { item.id in expandedIds }
                }
                val onToggleExpand = remember(item.id, expandedIds) {
                    {
                        if (!expandedIds.add(item.id)) {
                            expandedIds.remove(item.id)
                        }
                    }
                }
                val onToggleComplete = remember(item.id, planViewModel) {
                    { planViewModel.togglePlanCompleted(item.id) }
                }
                val onStartWithPlan = remember(item.id, item.durationMinutes, applyMinutes) {
                    {
                        applyMinutes(item.durationMinutes)
                        currentOnStart()
                    }
                }
                ExpandablePlanCard(
                    index = index,
                    item = item,
                    isExpandedProvider = { isExpandedState.value },
                    remainingMsFlow = planViewModel.remainingMs,
                    fontScale = fontScale,
                    zoneId = zoneId,
                    timestampFormatter = timestampFormatter,
                    onToggleExpand = onToggleExpand,
                    onToggleComplete = onToggleComplete,
                    onStartWithPlan = onStartWithPlan,
                    onImpression = planViewModel::recordCardImpression,
                    showRecompBadges = showRecompBadges,
                )
            }
        }

        ScrollToTopFab(
            listState = listState,
            onScrollToTop = { coroutineScope.launch { listState.animateScrollToItem(0) } },
            showRecompBadges = showRecompBadges,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        )
    }

    if (uiState.isGoalDialogOpen) {
        PlanGoalDialog(
            input = uiState.customMinutesInput,
            errorText = uiState.dialogError,
            onInputChange = planViewModel::onCustomMinutesChange,
            onDismiss = planViewModel::dismissGoalDialog,
            onConfirm = {
                planViewModel.confirmCustomMinutes()?.let { minutes ->
                    applyMinutes(minutes)
                }
            },
        )
    }
}

@Composable
private fun PlanImpressionText(
    impressionCountFlow: kotlinx.coroutines.flow.StateFlow<Int>,
    filteredCount: Int,
) {
    val impressions by impressionCountFlow.collectAsState()
    Text(
        text = "노출 ${impressions}회 · 항목 ${filteredCount}개",
        fontSize = 12.sp,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun ScrollToTopFab(
    listState: LazyListState,
    onScrollToTop: () -> Unit,
    showRecompBadges: Boolean,
    modifier: Modifier = Modifier,
) {
    // Compose 1.13+ computedStateOf: fast synchronous threshold check without cache invalidation overhead
    val isVisible by remember(listState) {
        computedStateOf { listState.firstVisibleItemIndex > 1 }
    }
    if (isVisible) {
        ExtendedFloatingActionButton(
            onClick = onScrollToTop,
            modifier = modifier.recompBadge("ScrollTopFab", showRecompBadges),
            shape = CircleShape,
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
        ) {
            Text("맨 위로", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}
