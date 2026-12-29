package io.github.kezlab.studytimer

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * AFTER (Optimized):
 * Custom `Modifier.Node` + `ModifierNodeElement` replaces `Modifier.composed`,
 * eliminating per-card subcomposition and reusing draw nodes across LazyColumn recycling.
 */
private fun Modifier.planCardAccent(accentColor: Color, completed: Boolean): Modifier =
    this then PlanCardAccentElement(accentColor, completed)

private data class PlanCardAccentElement(
    val accentColor: Color,
    val completed: Boolean,
) : ModifierNodeElement<PlanCardAccentNode>() {
    override fun create(): PlanCardAccentNode = PlanCardAccentNode(accentColor, completed)

    override fun update(node: PlanCardAccentNode) {
        node.accentColor = accentColor
        node.completed = completed
    }
}

private class PlanCardAccentNode(
    var accentColor: Color,
    var completed: Boolean,
) : DrawModifierNode, Modifier.Node() {
    override fun ContentDrawScope.draw() {
        drawContent()
        val barWidth = 5.dp.toPx()
        val insetY = 8.dp.toPx()
        drawRoundRect(
            color = accentColor.copy(alpha = if (completed) 0.35f else 1f),
            topLeft = Offset(0f, insetY),
            size = Size(barWidth, (size.height - insetY * 2f).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(barWidth, barWidth),
        )
    }
}

@Composable
fun PlanTimerHero(
    timer: TimerState,
    remainingMsFlow: StateFlow<Long>,
    totalDurationMs: Long,
    selectedPresetId: String,
    isTipVisible: Boolean,
    onSelectPreset: (PlanPreset) -> Unit,
    onToggleTip: () -> Unit,
    onDismissTip: () -> Unit,
    showRecompBadges: Boolean,
) {
    val running = timer.phase is TimerPhase.Running
    val modeLabel = when (timer.phase) {
        TimerPhase.Ready -> if (timer.data.mode == Mode.Focus) "집중 준비" else "휴식 준비"
        is TimerPhase.Running -> if (timer.data.mode == Mode.Focus) "집중 진행 중" else "휴식 진행 중"
        is TimerPhase.Paused -> "일시정지"
        TimerPhase.Finished -> "구간 완료"
    }
    val tipOffsetPx = with(LocalDensity.current) { 38.dp.roundToPx() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .recompBadge("PlanTimerHero", showRecompBadges),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseStatusDot(isRunning = running)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = modeLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (running) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    OutlinedButton(
                        onClick = onToggleTip,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .semantics { contentDescription = "집중 팁 팝업 열기" },
                    ) {
                        Text(if (isTipVisible) "팁 닫기" else "? 집중 팁", fontSize = 12.sp)
                    }
                    if (isTipVisible) {
                        Popup(
                            alignment = Alignment.TopEnd,
                            offset = IntOffset(0, tipOffsetPx),
                            onDismissRequest = onDismissTip,
                        ) {
                            PlanTipPopup(
                                remainingMsFlow = remainingMsFlow,
                                onDismiss = onDismissTip,
                                showRecompBadges = showRecompBadges,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    PlanProgressRing(
                        remainingMsFlow = remainingMsFlow,
                        totalDurationMs = totalDurationMs,
                        showRecompBadges = showRecompBadges,
                    )
                    PlanPercentLabel(
                        remainingMsFlow = remainingMsFlow,
                        totalDurationMs = totalDurationMs,
                    )
                }
                Column(Modifier.weight(1f)) {
                    PlanTimerDigits(
                        remainingMsFlow = remainingMsFlow,
                        showRecompBadges = showRecompBadges,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "목표 ${timer.data.seconds / 60}분 · 타이머 탭과 실시간 연동",
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (i in PlanSeedData.presets.indices) {
                    val preset = PlanSeedData.presets[i]
                    val chosen = preset.id == selectedPresetId
                    FilterChip(
                        selected = chosen,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label, fontSize = 12.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PulseStatusDot(isRunning: Boolean) {
    val activeColor = colors.primary
    val idleColor = colors.outlineVariant
    if (!isRunning) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer { alpha = 0.5f }
                .background(idleColor, CircleShape),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "pulse")
    val scaleState = transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseScale",
    )
    val alphaState = transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    // Phase Deferral: animated state read inside graphicsLayer runs strictly in Draw phase
    Box(
        modifier = Modifier
            .size(10.dp)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
                alpha = alphaState.value
            }
            .background(activeColor, CircleShape),
    )
}

@Composable
fun PlanProgressRing(
    remainingMsFlow: StateFlow<Long>,
    totalDurationMs: Long,
    showRecompBadges: Boolean,
) {
    val remainingState = remainingMsFlow.collectAsStateWithLifecycle()
    val trackColor = colors.surfaceVariant
    val activeColor = colors.primary
    val safeTotal = totalDurationMs.coerceAtLeast(1L).toFloat()

    // drawWithCache + Path.rewind() + Draw-phase state read -> zero Composition passes on 50ms ticks!
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .recompBadge("Ring", showRecompBadges)
            .drawWithCache {
                val strokePx = 8.dp.toPx()
                val inset = strokePx / 2f
                val arcRect = Rect(
                    offset = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                )
                val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round)
                val cachedArcPath = Path()
                onDrawBehind {
                    val progress = (remainingState.value / safeTotal).coerceIn(0f, 1f)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcRect.topLeft,
                        size = arcRect.size,
                        style = strokeStyle,
                    )
                    cachedArcPath.rewind()
                    cachedArcPath.arcTo(
                        rect = arcRect,
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 360f * progress,
                        forceMoveTo = false,
                    )
                    drawPath(
                        path = cachedArcPath,
                        color = activeColor,
                        style = strokeStyle,
                    )
                }
            },
    )
}

@Composable
private fun PlanPercentLabel(
    remainingMsFlow: StateFlow<Long>,
    totalDurationMs: Long,
) {
    val remainingState = remainingMsFlow.collectAsStateWithLifecycle()
    val safeTotal = totalDurationMs.coerceAtLeast(1L)
    val percent by remember(remainingState, safeTotal) {
        computedStateOf { ((remainingState.value * 100L) / safeTotal).toInt().coerceIn(0, 100) }
    }
    Text(
        text = "$percent%",
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = colors.primary,
    )
}

@Composable
fun PlanTimerDigits(
    remainingMsFlow: StateFlow<Long>,
    showRecompBadges: Boolean,
) {
    val remainingState = remainingMsFlow.collectAsStateWithLifecycle()
    val tenthTick by remember(remainingState) {
        computedStateOf { remainingState.value.coerceAtLeast(0L) / 100L }
    }
    Text(
        text = formatPlanClockTenths(tenthTick),
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        color = colors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .recompBadge("Digits", showRecompBadges),
    )
}

@Composable
fun PlanTipPopup(
    remainingMsFlow: StateFlow<Long>,
    onDismiss: () -> Unit,
    showRecompBadges: Boolean,
) {
    Surface(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .padding(horizontal = 4.dp)
            .recompBadge("TipPopup", showRecompBadges),
        shape = RoundedCornerShape(16.dp),
        color = colors.primaryContainer,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.primary),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                LeafRemainingSecondsHeader(remainingMsFlow = remainingMsFlow)
                Text(
                    "과목 카드를 펼쳐 체크리스트를 확인하고 바로 해당 시간으로 집중을 시작해 보세요.",
                    fontSize = 12.sp,
                    color = colors.onPrimaryContainer,
                )
            }
            TextButton(onClick = onDismiss) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LeafRemainingSecondsHeader(remainingMsFlow: StateFlow<Long>) {
    val remainingState = remainingMsFlow.collectAsStateWithLifecycle()
    val remainingSec by remember(remainingState) {
        computedStateOf { (remainingState.value / 1_000L).coerceAtLeast(0L) }
    }
    Text(
        "집중 팁 · 남은 ${remainingSec}초",
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = colors.onPrimaryContainer,
    )
}

@Composable
fun PlanControlBar(
    isRunning: Boolean,
    isActive: Boolean,
    onStartOrPause: () -> Unit,
    onOpenGoalDialog: () -> Unit,
    onReset: () -> Unit,
    showRecompBadges: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .recompBadge("ControlBar", showRecompBadges),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onStartOrPause,
            modifier = Modifier
                .weight(1.3f)
                .height(48.dp)
                .semantics {
                    contentDescription = if (isRunning) "계획 타이머 일시정지" else "계획 타이머 집중 시작"
                },
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(
                painterResource(if (isRunning) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isRunning) "일시정지" else "집중 시작", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        OutlinedButton(
            onClick = onOpenGoalDialog,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .semantics { contentDescription = "목표 시간 설정 열기" },
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_sliders), null, Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("목표 설정", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        if (isActive) {
            FilledTonalIconButton(
                onClick = onReset,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_restart), "타이머 초기화")
            }
        }
    }
}

@Composable
fun PlanGoalInputSection(
    goalQuery: String,
    selectedCategory: PlanCategory,
    validationError: String?,
    validationErrorCount: Int,
    errorShakeTrigger: Int,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onAddGoal: () -> Unit,
    onSelectCategory: (PlanCategory) -> Unit,
    showRecompBadges: Boolean,
) {
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .recompBadge("GoalInput", showRecompBadges),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = goalQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "학습 목표 입력 필드" },
                    placeholder = { Text("과목 검색 · 새 목표 입력", fontSize = 13.sp, maxLines = 1) },
                    singleLine = true,
                    isError = validationError != null,
                    trailingIcon = {
                        if (goalQuery.isNotEmpty()) {
                            IconButton(onClick = onClearQuery) {
                                Icon(painterResource(R.drawable.ic_close), "입력 지우기", Modifier.size(18.dp))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(14.dp),
                )
                FilledTonalButton(
                    onClick = {
                        onAddGoal()
                        focusManager.clearFocus()
                    },
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("추가", fontWeight = FontWeight.Bold)
                }
            }
            if (validationError != null) {
                Spacer(Modifier.height(8.dp))
                PlanErrorBanner(
                    errorMessage = validationError,
                    errorCount = validationErrorCount,
                    shakeTrigger = errorShakeTrigger,
                    showRecompBadges = showRecompBadges,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val entries = PlanCategory.entries
                for (i in entries.indices) {
                    val category = entries[i]
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label, fontSize = 13.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanErrorBanner(
    errorMessage: String,
    errorCount: Int,
    shakeTrigger: Int,
    showRecompBadges: Boolean,
) {
    val shakePx = remember { Animatable(0f) }
    val amplitudePx = with(LocalDensity.current) { 7.dp.toPx() }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            shakePx.snapTo(0f)
            shakePx.animateTo(amplitudePx, tween(45))
            shakePx.animateTo(-amplitudePx, tween(45))
            shakePx.animateTo(amplitudePx * 0.5f, tween(40))
            shakePx.animateTo(0f, tween(45))
        }
    }
    // Phase Deferral: lambda offset runs strictly in Layout phase -> 0 recompositions during shake!
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(shakePx.value.roundToInt(), 0) }
            .recompBadge("ErrorBanner", showRecompBadges),
        shape = RoundedCornerShape(12.dp),
        color = colors.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$errorMessage (검증 경고 ${errorCount}회)",
                color = colors.onErrorContainer,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun PlanSummaryCard(
    completedCount: Int,
    totalCount: Int,
    totalPlannedMinutes: Int,
    todayFocusMs: Long,
    showRecompBadges: Boolean,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .recompBadge("Summary", showRecompBadges),
        shape = RoundedCornerShape(18.dp),
        color = colors.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    "오늘 집중 ${durationMs(todayFocusMs)} · 완료 $completedCount/$totalCount",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.onPrimaryContainer,
                )
                Text(
                    "전체 계획 ${totalPlannedMinutes}분",
                    fontSize = 12.sp,
                    color = colors.onPrimaryContainer,
                )
            }
            Text(
                "${(completedCount * 100) / totalCount.coerceAtLeast(1)}%",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = colors.primary,
            )
        }
    }
}

@Composable
fun ExpandablePlanCard(
    index: Int,
    item: StudyPlanItem,
    isExpandedProvider: () -> Boolean,
    remainingMsFlow: StateFlow<Long>,
    fontScale: Float,
    zoneId: ZoneId,
    timestampFormatter: DateTimeFormatter,
    onToggleExpand: () -> Unit,
    onToggleComplete: () -> Unit,
    onStartWithPlan: () -> Unit,
    onImpression: () -> Unit,
    showRecompBadges: Boolean,
) {
    val timestampText = remember(item.createdAtMillis, zoneId, timestampFormatter) {
        Instant.ofEpochMilli(item.createdAtMillis).atZone(zoneId).format(timestampFormatter)
    }
    var loggedVisible by remember(item.id) { mutableStateOf(false) }

    val primaryColor = colors.primary
    val accentColor = when (item.category) {
        PlanCategory.DONE -> Color(0xFF16A34A)
        PlanCategory.REVIEW -> Color(0xFFD97706)
        else -> primaryColor
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onVisibilityChanged(minFractionVisible = 0.6f, minDurationMs = 400L) { visible ->
                if (visible && !loggedVisible) {
                    loggedVisible = true
                    onImpression()
                }
            }
            .planCardAccent(accentColor = accentColor, completed = item.completed)
            .clickable(onClick = onToggleExpand)
            .recompBadge("Card#${item.id}", showRecompBadges),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = item.completed,
                    onCheckedChange = { onToggleComplete() },
                )
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        text = "${index + 1}. ${item.title}",
                        fontSize = (15f / fontScale.coerceAtLeast(1f)).coerceAtLeast(13f).sp,
                        fontWeight = FontWeight.Bold,
                        color = if (item.completed) colors.onSurfaceVariant else colors.onSurface,
                        textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${item.category.label} · ${item.durationMinutes}분 · 몰입도 ${item.focusScore}점 · $timestampText",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
                ExpandChevronIcon(isExpandedProvider = isExpandedProvider)
            }

            PlanCardExpandedBody(
                item = item,
                isExpandedProvider = isExpandedProvider,
                remainingMsFlow = remainingMsFlow,
                onStartWithPlan = onStartWithPlan,
            )
        }
    }
}

@Composable
private fun ExpandChevronIcon(isExpandedProvider: () -> Boolean) {
    val expanded = isExpandedProvider()
    val rotationState = animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Icon(
        painter = painterResource(R.drawable.ic_chevron),
        contentDescription = if (expanded) "접기" else "펼치기",
        tint = colors.onSurfaceVariant,
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer { rotationZ = rotationState.value },
    )
}

@Composable
private fun PlanCardExpandedBody(
    item: StudyPlanItem,
    isExpandedProvider: () -> Boolean,
    remainingMsFlow: StateFlow<Long>,
    onStartWithPlan: () -> Unit,
) {
    if (!isExpandedProvider()) return
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
    Text(item.memo, fontSize = 13.sp, color = colors.onSurface, lineHeight = 19.sp)
    Spacer(Modifier.height(8.dp))
    for (stepIdx in item.checklist.indices) {
        val step = item.checklist[stepIdx]
        Row(
            modifier = Modifier.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("${stepIdx + 1}) $step", fontSize = 12.sp, color = colors.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeafCardRemainingText(remainingMsFlow = remainingMsFlow)
        FilledTonalButton(
            onClick = onStartWithPlan,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text("이 계획으로 ${item.durationMinutes}분 집중", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LeafCardRemainingText(remainingMsFlow: StateFlow<Long>) {
    val remainingState = remainingMsFlow.collectAsStateWithLifecycle()
    val sec by remember(remainingState) {
        computedStateOf { (remainingState.value / 1_000L).coerceAtLeast(0L) }
    }
    Text(
        "현재 타이머 남은 ${sec}초",
        fontSize = 12.sp,
        color = colors.onSurfaceVariant,
    )
}

@Composable
fun PlanGoalDialog(
    input: String,
    errorText: String?,
    onInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("목표 집중 시간 설정", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("1분에서 180분 사이로 타이머 집중 시간을 직접 지정합니다.", fontSize = 13.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    label = { Text("집중 시간 (분)") },
                    singleLine = true,
                    isError = errorText != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (errorText != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(errorText, color = colors.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("적용")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        },
    )
}

fun formatPlanClockTenths(totalTenths: Long): String {
    val clamped = totalTenths.coerceAtLeast(0L)
    val totalSeconds = clamped / 10L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = clamped % 10L
    return String.format(Locale.ROOT, "%02d:%02d.%d", minutes, seconds, tenths)
}
