package io.github.kezlab.studytimer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * BEFORE (Unoptimized):
 * Intentionally combines common Compose recomposition bottlenecks on a realistic Study Timer Plan tab:
 * 1. Root reads 50ms [PlanUiState.remainingMs] and re-filters [plans] on every tick without `remember`.
 * 2. Backwards Write (`Read -> Write`) updating [visibleCardCount] after reading it earlier in Composition.
 * 3. `produceState` + `snapshotFlow` + raw `firstVisibleItemScrollOffset` read at root for FAB state.
 * 4. `onGloballyPositioned` writing `MutableState` coordinates for [PlanTipPopup].
 * 5. `LazyColumn` missing `key` & `contentType`, `indexOf` O(N^2) lookup, `mutableStateListOf` read in `items`.
 */
@Suppress("FrequentlyChangingValue")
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

    // Bottleneck 1: Monolithic state read at screen root (invalidates 20 times/sec while running)
    val uiState by planViewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Bottleneck 2: O(N) list filtering inside root composition without `remember` keys
    val query = uiState.goalQuery.trim()
    val filteredPlans = uiState.plans.filter { item ->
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

    // Bottleneck 3: Backwards Write (Read -> Write in the same composition pass)
    var visibleCardCount by remember { mutableIntStateOf(0) }
    val scrollOffsetPx = listState.firstVisibleItemScrollOffset

    // Bottleneck 4: Async produceState + snapshotFlow for a simple scroll threshold boolean
    val showScrollTopFab by produceState(initialValue = false, listState) {
        snapshotFlow { listState.firstVisibleItemScrollOffset }
            .collect { offset ->
                value = listState.firstVisibleItemIndex > 1 || offset > 260
            }
    }

    // Bottleneck 5: mutableStateListOf O(N) linear contains() for expand/collapse tracking
    val expandedIds = remember { mutableStateListOf<Long>() }
    var tipAnchorBottomPx by remember { mutableIntStateOf(0) }

    val progress = (uiState.remainingMs.toFloat() / uiState.totalDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val validationError = validatePlanGoal(uiState.goalQuery)
    val completedCount = uiState.plans.count { it.completed }
    val totalPlannedMinutes = uiState.plans.sumOf { it.durationMinutes }

    val applyMinutes: (Int) -> Unit = { minutes ->
        val wasRunning = timer.phase is TimerPhase.Running
        if (timer.phase != TimerPhase.Ready && timer.phase != TimerPhase.Finished) {
            onReset()
        }
        onConfigure(timer.data.copy(mode = Mode.Focus).withSeconds(minutes * 60))
        if (wasRunning) {
            onStart()
        }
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
            item {
                PageTitle("공부 계획", onProfile) {
                    Text(
                        text = "노출 ${uiState.impressionCount}회 · 화면 ${visibleCardCount}개",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            tipAnchorBottomPx = coords.boundsInParent().bottom.roundToInt()
                        },
                ) {
                    PlanTimerHero(
                        timer = timer,
                        remainingMs = uiState.remainingMs,
                        progress = progress,
                        selectedPresetId = uiState.selectedPresetId,
                        isTipVisible = uiState.isTipPopupVisible,
                        onSelectPreset = { preset -> applyMinutes(preset.minutes) },
                        onToggleTip = planViewModel::toggleTipPopup,
                        showRecompBadges = showRecompBadges,
                    )
                    if (uiState.isTipPopupVisible) {
                        val tipOffsetPx = with(LocalDensity.current) { 54.dp.roundToPx() }
                        PlanTipPopup(
                            offsetY = (tipAnchorBottomPx * 0) + tipOffsetPx,
                            remainingMs = uiState.remainingMs,
                            onDismiss = planViewModel::dismissTipPopup,
                            showRecompBadges = showRecompBadges,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PlanControlBar(
                    isRunning = uiState.isRunning,
                    isActive = timer.phase != TimerPhase.Ready && timer.phase != TimerPhase.Finished,
                    remainingSecondsHint = (uiState.remainingMs / 1_000L).toInt(),
                    onStartOrPause = { if (uiState.isRunning) onPause() else onStart() },
                    onOpenGoalDialog = { planViewModel.openGoalDialog(timer.data.seconds) },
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
                    onAddGoal = { planViewModel.addOrValidateGoal((timer.data.seconds / 60).coerceAtLeast(15)) },
                    onSelectCategory = planViewModel::selectCategory,
                    showRecompBadges = showRecompBadges,
                )
                Spacer(Modifier.height(10.dp))
                PlanSummaryCard(
                    completedCount = completedCount,
                    totalCount = uiState.plans.size,
                    totalPlannedMinutes = totalPlannedMinutes,
                    todayFocusMs = todaySummary.focusMs,
                    scrollOffsetHint = scrollOffsetPx,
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
                item {
                    Hint(
                        "조건에 맞는 공부 계획이 없어요. 검색어나 필터를 바꿔 보세요.",
                        Modifier.padding(vertical = 20.dp),
                    )
                }
            }

            // Bottleneck 6: No `key`, no `contentType`, O(N^2) `indexOf`, and outer `expandedIds.contains`
            items(filteredPlans) { item ->
                val index = filteredPlans.indexOf(item)
                val isExpanded = expandedIds.contains(item.id)
                ExpandablePlanCard(
                    index = index,
                    item = item,
                    isExpanded = isExpanded,
                    liveRemainingSec = (uiState.remainingMs / 1_000L).toInt(),
                    onToggleExpand = {
                        if (expandedIds.contains(item.id)) {
                            expandedIds.remove(item.id)
                        } else {
                            expandedIds.add(item.id)
                        }
                    },
                    onToggleComplete = { planViewModel.togglePlanCompleted(item.id) },
                    onStartWithPlan = {
                        applyMinutes(item.durationMinutes)
                        onStart()
                    },
                    onImpression = planViewModel::recordCardImpression,
                    showRecompBadges = showRecompBadges,
                )
            }
        }

        // Intentional Backwards Write: writing to `visibleCardCount` AFTER it was read in PageTitle above!
        visibleCardCount = listState.layoutInfo.visibleItemsInfo.size

        if (showScrollTopFab) {
            ExtendedFloatingActionButton(
                onClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .recompBadge("ScrollTopFab", showRecompBadges),
                shape = CircleShape,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Text("맨 위로", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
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
