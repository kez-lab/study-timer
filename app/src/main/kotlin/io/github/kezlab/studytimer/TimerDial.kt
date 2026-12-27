package io.github.kezlab.studytimer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun TimerDial(state: TimerState, remainingMs: Long, diameter: Dp, buddy: Buddy?) {
    val finished = state.phase == TimerPhase.Finished
    val focus = state.data.mode == Mode.Focus
    val label = when (state.phase) {
        TimerPhase.Ready -> if (focus) "집중 준비" else "휴식 준비"
        is TimerPhase.Running -> if (focus) "집중 중" else "휴식 중"
        is TimerPhase.Paused -> "일시정지"
        TimerPhase.Finished -> if (focus) "집중 완료" else "휴식 완료"
    }
    val seconds = (remainingMs + 999) / 1_000
    val progress by animateFloatAsState(
        (remainingMs / (state.data.seconds * 1_000f)).coerceIn(0f, 1f),
        animationSpec = tween(200), label = "remaining",
    )
    val palette = colors
    Box(
        Modifier.size(diameter).clearAndSetSemantics {
            contentDescription = "$label, ${seconds / 60}분 ${seconds % 60}초" +
                if (buddy == null) "" else ", ${state.pose().label} ${buddy.title}"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2
            val weight = radius * .069f
            val edge = radius - weight * .78f
            drawCircle(palette.surface, edge)
            drawCircle(palette.outlineVariant, edge, style = Stroke(weight))
            if (progress > 0f) {
                drawArc(
                    palette.primary, -90f, -360 * progress, false,
                    topLeft = center - Offset(edge, edge),
                    size = Size(edge * 2, edge * 2), style = Stroke(weight, cap = StrokeCap.Round),
                )
                rotate(-360 * progress) {
                    val point = Offset(center.x, center.y - edge)
                    drawCircle(palette.primary, weight * .76f, point)
                    drawCircle(palette.surface, weight * .37f, point)
                }
            }
            repeat(60) { minute ->
                val major = minute % 5 == 0
                rotate(minute * 6f) {
                    val top = radius * .16f
                    drawLine(
                        if (major) palette.onSurfaceVariant.copy(alpha = .84f) else palette.outlineVariant,
                        Offset(center.x, top),
                        Offset(center.x, top + radius * if (major) .058f else .025f),
                        strokeWidth = if (major) 2.dp.toPx() else 1.3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        val density = LocalDensity.current
        // Android's large-font scaling is nonlinear. Fit digits to the physical dial.
        val digitSize = diameter * if (density.fontScale > 1f) .236f else .218f
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (buddy != null) {
                Portrait(buddy, state.pose(), Modifier.size(diameter * .255f))
            } else Image(
                painterResource(if (focus) R.drawable.focus_book else R.drawable.rest_cup),
                contentDescription = null, modifier = Modifier.height(diameter * .138f),
            )
            Spacer(Modifier.height(diameter * if (buddy == null) .027f else .004f))
            Text(
                String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                fontSize = with(density) { digitSize.toSp() }, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-.025f).em,
                lineHeight = 1.15.em, color = palette.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(diameter * .02f))
            Text(
                label, color = if (finished) palette.primary else palette.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                fontSize = with(density) { minOf(16.sp.toDp(), diameter * .075f).toSp() },
            )
        }
    }
}
