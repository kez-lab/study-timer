package io.github.kezlab.studytimer

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * BEFORE (Unoptimized):
 * Legacy `Modifier.composed` creates per-item subcomposition overhead for every card in LazyColumn.
 */
private fun Modifier.planCardAccent(accentColor: Color, completed: Boolean): Modifier = composed {
    val barAlpha by animateFloatAsState(if (completed) 0.35f else 1f, label = "accentAlpha")
    this.drawBehind {
        val barWidth = 5.dp.toPx()
        drawRoundRect(
            color = accentColor.copy(alpha = barAlpha),
            topLeft = Offset(0f, 8.dp.toPx()),
            size = Size(barWidth, (size.height - 16.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(barWidth, barWidth),
        )
    }
}

@Composable
fun PlanTimerHero(
    timer: TimerState,
    remainingMs: Long,
    progress: Float,
    selectedPresetId: String,
    isTipVisible: Boolean,
    onSelectPreset: (PlanPreset) -> Unit,
    onToggleTip: () -> Unit,
    showRecompBadges: Boolean,
) {
    val running = timer.phase is TimerPhase.Running
    val modeLabel = when (timer.phase) {
        TimerPhase.Ready -> if (timer.data.mode == Mode.Focus) "집중 준비" else "휴식 준비"
        is TimerPhase.Running -> if (timer.data.mode == Mode.Focus) "집중 진행 중" else "휴식 진행 중"
        is TimerPhase.Paused -> "일시정지"
        TimerPhase.Finished -> "구간 완료"
    }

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
                OutlinedButton(
                    onClick = onToggleTip,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .semantics { contentDescription = "집중 팁 팝업 열기" },
                ) {
                    Text(if (isTipVisible) "팁 닫기" else "? 집중 팁", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    PlanProgressRing(progress = progress, showRecompBadges = showRecompBadges)
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    PlanTimerDigits(remainingMs = remainingMs, showRecompBadges = showRecompBadges)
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
                PlanSeedData.presets.forEach { preset ->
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
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = if (isRunning) 1.25f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseScale",
    )
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    // Bottleneck: Reading animated scale & alpha in Composition instead of Draw-phase graphicsLayer
    Box(
        modifier = Modifier
            .size(10.dp)
            .scale(if (isRunning) scale else 1f)
            .alpha(if (isRunning) alpha else 0.5f)
            .background(if (isRunning) colors.primary else colors.outlineVariant, CircleShape),
    )
}

@Composable
fun PlanProgressRing(progress: Float, showRecompBadges: Boolean) {
    val trackColor = colors.surfaceVariant
    val activeColor = colors.primary
    // Bottleneck: Separate Canvas node + allocating Path() and Stroke() on every 50ms draw frame
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .recompBadge("Ring", showRecompBadges),
    ) {
        val strokePx = 8.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        val arcPath = Path().apply {
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(Offset(inset, inset), arcSize),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 360f * progress,
                forceMoveTo = false,
            )
        }
        drawPath(
            path = arcPath,
            color = activeColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun PlanTimerDigits(remainingMs: Long, showRecompBadges: Boolean) {
    Text(
        text = formatPlanClock(remainingMs),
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
    offsetY: Int,
    remainingMs: Long,
    onDismiss: () -> Unit,
    showRecompBadges: Boolean,
) {
    Surface(
        modifier = Modifier
            .offset { IntOffset(0, offsetY) }
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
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
                Text(
                    "집중 팁 · 남은 ${(remainingMs / 1_000L)}초",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = colors.onPrimaryContainer,
                )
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
fun PlanControlBar(
    isRunning: Boolean,
    isActive: Boolean,
    remainingSecondsHint: Int,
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
                    contentDescription = if (isRunning) "계획 타이머 일시정지 ($remainingSecondsHint)" else "계획 타이머 집중 시작"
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
                PlanCategory.entries.forEach { category ->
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
    val targetDp = if (shakeTrigger % 2 == 1) 6.dp else (-6).dp
    val animatedShakeDp by animateDpAsState(
        targetValue = if (shakeTrigger == 0) 0.dp else targetDp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
        label = "errorShake",
    )
    // Bottleneck: Reading animatedShakeDp in Composition via Modifier.offset(x = dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .offset(x = if (shakeTrigger == 0) 0.dp else animatedShakeDp, y = 0.dp)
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
    scrollOffsetHint: Int,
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
                    "전체 계획 ${totalPlannedMinutes}분" + if (scrollOffsetHint > 0) " · 탐색 중" else "",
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
    isExpanded: Boolean,
    liveRemainingSec: Int,
    onToggleExpand: () -> Unit,
    onToggleComplete: () -> Unit,
    onStartWithPlan: () -> Unit,
    onImpression: () -> Unit,
    showRecompBadges: Boolean,
) {
    // Bottleneck: Querying CompositionLocal + allocating DateTimeFormatter inside every LazyColumn item
    val fontScale = LocalDensity.current.fontScale
    val formatter = DateTimeFormatter.ofPattern("MM.dd HH:mm", Locale.KOREA)
    val timestampText = Instant.ofEpochMilli(item.createdAtMillis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)

    // Bottleneck: Firing LaunchedEffect(Unit) on pre-fetched items before they actually dwell on screen
    LaunchedEffect(Unit) {
        onImpression()
    }

    val accentColor = when (item.category) {
        PlanCategory.DONE -> Color(0xFF16A34A)
        PlanCategory.REVIEW -> Color(0xFFD97706)
        else -> colors.primary
    }
    val chevronRotation by animateFloatAsState(if (isExpanded) 180f else 0f, label = "chevron")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .planCardAccent(accentColor = accentColor, completed = item.completed)
            .clickable(onClick = onToggleExpand)
            .recompBadge("Card#${item.id}", showRecompBadges),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (isExpanded) colors.primary else colors.outlineVariant),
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
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = if (isExpanded) "접기" else "펼치기",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            if (isExpanded) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
                Text(item.memo, fontSize = 13.sp, color = colors.onSurface, lineHeight = 19.sp)
                Spacer(Modifier.height(8.dp))
                item.checklist.forEachIndexed { stepIdx, step ->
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
                    Text(
                        "현재 타이머 남은 ${liveRemainingSec}초",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onStartWithPlan,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("이 계획으로 ${item.durationMinutes}분 집중", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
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

fun formatPlanClock(remainingMs: Long): String {
    val clamped = remainingMs.coerceAtLeast(0L)
    val totalSeconds = clamped / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (clamped % 1_000L) / 100L
    return String.format(Locale.ROOT, "%02d:%02d.%d", minutes, seconds, tenths)
}
