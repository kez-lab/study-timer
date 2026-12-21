package io.github.kezlab.studytimer

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun TimerScreen(
    state: TimerState, remainingMs: Long, today: LocalDate, entries: List<Entry>, sync: SyncState,
    sound: Boolean, onSound: () -> Unit, onConfigure: (Plan) -> Unit, onStart: () -> Unit,
    onPause: () -> Unit, onReset: () -> Unit, onRetry: () -> Unit,
) {
    var edit by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    val ready = state.phase == TimerPhase.Ready
    val finished = state.phase == TimerPhase.Finished
    val running = state.phase is TimerPhase.Running
    val active = !ready && !finished

    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("공부 타이머", Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.6).sp, color = colors.onSurface)
            IconButton(onClick = onSound) {
                Icon(painterResource(if (sound) R.drawable.ic_sound else R.drawable.ic_muted),
                    if (sound) "종료음 끄기" else "종료음 켜기", tint = colors.onSurfaceVariant)
            }
        }
    }
    val modes: @Composable () -> Unit = {
        ModeTabs(state.data.mode, !active) { onConfigure(state.data.copy(mode = it)) }
    }
    val actions: @Composable (Boolean) -> Unit = { compact ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                ready -> Presets(state.data, onConfigure, onEdit = { edit = true })
                finished -> TextButton(onClick = { onConfigure(state.data) }) {
                    Text(if (state.data.mode == Mode.Focus) "집중 시간 다시 설정" else "휴식 시간 다시 설정",
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                else -> StatusLine(state)
            }
            Spacer(Modifier.height(if (compact) 12.dp else 22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (active) {
                    FilledTonalIconButton(
                        onClick = { reset = true }, modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.surfaceVariant, contentColor = colors.onSurface),
                    ) { Icon(painterResource(R.drawable.ic_restart), "초기화") }
                }
                val action = when {
                    running -> "일시정지"
                    state.phase is TimerPhase.Paused -> "계속하기"
                    (state.data.mode == Mode.Focus) != finished -> "집중 시작"
                    else -> "휴식 시작"
                }
                Button(
                    onClick = if (running) onPause else onStart,
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Icon(painterResource(if (running) R.drawable.ic_pause else R.drawable.ic_play),
                        null, Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(action, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
            }
        }
    }
    val summary: @Composable (Boolean) -> Unit = { compact ->
        TodayBar(today, entries, sync, compact) { history = true }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        val scroll = rememberScrollState()
        if (maxWidth >= 600.dp && maxWidth > maxHeight) {
            val width = minOf(maxWidth, 860.dp)
            val height = minOf(maxHeight, 460.dp)
            val dial = minOf((width - 72.dp) / 2, height - 16.dp, 338.dp)
            Row(
                Modifier.width(width).height(height).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    TimerDial(state, remainingMs, dial)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(scroll).heightIn(min = height).padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    header()
                    modes()
                    Spacer(Modifier.height(8.dp))
                    actions(true)
                    summary(true)
                }
            }
        } else {
            val compact = maxWidth < 360.dp || maxHeight < 700.dp
            val width = minOf(maxWidth, 480.dp)
            val height = minOf(maxHeight, 920.dp)
            val padding = if (compact) 16.dp else 26.dp
            val dial = minOf(width - padding * 2, height * .4f, 338.dp).coerceAtLeast(180.dp)
            Column(
                Modifier.width(width).height(height).verticalScroll(scroll)
                    .heightIn(min = height).padding(horizontal = padding, vertical = if (compact) 4.dp else 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                header()
                modes()
                Box(Modifier.padding(vertical = if (compact) 7.dp else 12.dp)) {
                    TimerDial(state, remainingMs, dial)
                }
                actions(compact)
                summary(compact)
            }
        }
    }

    if (edit && ready) DurationDialog(state.data, onDismiss = { edit = false }) {
        edit = false
        onConfigure(it)
    }
    if (history) HistorySheet(entries, sync, onRetry) { history = false }
    LaunchedEffect(active) { if (!active) reset = false }
    if (reset && active) {
        AlertDialog(
            onDismissRequest = { reset = false },
            title = { Text("타이머를 초기화할까요?") },
            text = { Text("이번 구간은 기록에 남지 않아요.") },
            confirmButton = { TextButton(onClick = { reset = false; onReset() }) { Text("초기화") } },
            dismissButton = { TextButton(onClick = { reset = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun ModeTabs(mode: Mode, enabled: Boolean, select: (Mode) -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).widthIn(max = 230.dp).fillMaxWidth()
            .background(colors.surfaceVariant, CircleShape).padding(4.dp).selectableGroup(),
    ) {
        Mode.entries.forEach { tab ->
            val chosen = tab == mode
            Surface(
                shape = CircleShape, color = if (chosen) colors.surface else Color.Transparent,
                shadowElevation = if (chosen) 1.dp else 0.dp,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    Modifier.selectable(selected = chosen, enabled = enabled, role = Role.Tab,
                        onClick = { select(tab) }).heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (tab == Mode.Focus) "집중" else "휴식", fontSize = 16.sp,
                        color = if (chosen) colors.primary else colors.onSurfaceVariant,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun Presets(plan: Plan, choose: (Plan) -> Unit, onEdit: () -> Unit) {
    val minutes = if (plan.mode == Mode.Focus) listOf(15, 25, 50) else listOf(5, 10, 15)
    val custom = plan.seconds !in minutes.map { it * 60 }
    val scale = LocalDensity.current.fontScale
    Row(
        Modifier.widthIn(max = 362.dp).fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        minutes.forEach { value ->
            val selected = plan.seconds == value * 60
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = if (selected) colors.primaryContainer else colors.surface,
                border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
            ) {
                Box(
                    Modifier.selectable(
                        selected, role = Role.RadioButton, onClick = { choose(plan.withSeconds(value * 60)) },
                    ).heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${value}분", fontSize = minOf(16f, 23f / scale).sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                }
            }
        }
        OutlinedIconButton(
            onClick = onEdit, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (custom) colors.primary else colors.outlineVariant),
            colors = IconButtonDefaults.outlinedIconButtonColors(
                containerColor = if (custom) colors.primaryContainer else colors.surface,
                contentColor = if (custom) colors.onPrimaryContainer else colors.onSurfaceVariant),
        ) {
            Icon(painterResource(R.drawable.ic_sliders), "시간 직접 설정", Modifier.size(22.dp))
        }
    }
}

@Composable
private fun StatusLine(state: TimerState) {
    val run = (state.phase as? TimerPhase.Running)?.run
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_clock), null, Modifier.size(19.dp), colors.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            if (run != null) "${clockText(run.endEpochMs)} 종료 예정"
            else "설정 시간  ${durationText(state.data.seconds)}",
            color = colors.onSurfaceVariant, fontSize = 16.sp, fontWeight = FontWeight.Medium,
        )
    }
}
