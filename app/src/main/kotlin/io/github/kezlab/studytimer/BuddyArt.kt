package io.github.kezlab.studytimer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

enum class Pose(val label: String) {
    Ready("준비하는"), Read("책을 읽는"), Rest("쉬는"), Pause("잠시 눈을 감은"), Done("기뻐하는")
}

fun TimerState.pose() = when (phase) {
    TimerPhase.Finished -> Pose.Done
    is TimerPhase.Paused -> Pose.Pause
    is TimerPhase.Running -> if (data.mode == Mode.Break) Pose.Rest else Pose.Read
    else -> if (data.mode == Mode.Break) Pose.Rest else Pose.Ready
}

private val ink = Color(0xFF26354F)
private val cream = Color(0xFFFFF7DD)
private val blush = Color(0xFFF69C91)
private val page = Color(0xFFFFFEF4)
private val Buddy.fur get() = when (this) {
    Buddy.Bunny -> Color(0xFFFFFDFA)
    Buddy.Otter -> Color(0xFFC28A5B)
    Buddy.Owl -> Color(0xFF7485B7)
    Buddy.Fox -> Color(0xFFFA9552)
}
val Buddy.accent get() = when (this) {
    Buddy.Bunny -> Color(0xFF4379F7)
    Buddy.Otter -> Color(0xFF1B9989)
    Buddy.Owl -> Color(0xFFEAA133)
    Buddy.Fox -> Color(0xFFD95952)
}

private fun DrawScope.shape(fill: Color, width: Float = 3.4f, path: Path.() -> Unit) {
    val outline = Path().apply(path)
    drawPath(outline, fill)
    if (width > 0) drawPath(outline, ink, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.dot(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r, Offset(x, y))
private fun DrawScope.line(x: Float, y: Float, x2: Float, y2: Float, w: Float = 3f, color: Color = ink) =
    drawLine(color, Offset(x, y), Offset(x2, y2), w, StrokeCap.Round)

private fun DrawScope.head(buddy: Buddy) {
    val fur = buddy.fur
    when (buddy) {
        Buddy.Bunny -> {
            shape(fur) {
                moveTo(33f, 49f)
                cubicTo(12f, -4f, 46f, -8f, 54f, 39f)
                lineTo(73f, 39f)
                cubicTo(80f, -10f, 117f, 1f, 94f, 49f)
                close()
            }
            line(36f, 19f, 42f, 36f, 7f, Color(0xFFFFBCB6))
            line(91f, 18f, 85f, 36f, 7f, Color(0xFFFFBCB6))
            line(82f, 25f, 98f, 30f, 8f, ink)
            line(82f, 25f, 98f, 30f, 4.5f, Color(0xFFFFBD3F))
        }
        Buddy.Otter -> for (x in listOf(26f, 102f)) {
            dot(x, 44f, 14f, ink)
            dot(x, 44f, 10.5f, fur)
            dot(x, 44f, 6f, Color(0xFF965839))
        }
        Buddy.Fox, Buddy.Owl -> for (x in listOf(0f, 1f)) {
            withTransform({ scale(if (x == 0f) 1f else -1f, 1f, Offset(64f, 64f)) }) {
                shape(fur) {
                    moveTo(23f, 62f)
                    quadraticTo(14f, 43f, 21f, 17f)
                    quadraticTo(40f, 19f, 56f, 41f)
                    close()
                }
                shape(if (buddy == Buddy.Owl) Color(0xFF485986) else cream, 0f) {
                    moveTo(27f, 51f); lineTo(26f, 28f); lineTo(44f, 43f); close()
                }
            }
        }
    }
    shape(fur) {
        moveTo(64f, 34f)
        cubicTo(34f, 34f, 20f, 47f, 18f, 70f)
        cubicTo(14f, 100f, 42f, 105f, 64f, 105f)
        cubicTo(86f, 105f, 114f, 100f, 110f, 70f)
        cubicTo(108f, 47f, 94f, 34f, 64f, 34f)
    }
    if (buddy == Buddy.Fox || buddy == Buddy.Otter) {
        shape(cream, 0f) {
            moveTo(20f, 73f)
            quadraticTo(38f, 62f, 64f, 77f)
            quadraticTo(90f, 62f, 108f, 73f)
            cubicTo(111f, 112f, 17f, 112f, 20f, 73f)
        }
    }
    if (buddy == Buddy.Owl) for (x in listOf(44f, 84f)) {
        dot(x, 67f, 21.5f, ink)
        dot(x, 67f, 18.7f, cream)
    }
}

private fun DrawScope.expression(buddy: Buddy, pose: Pose) {
    for (x in listOf(44f, 84f)) {
        val y = if (pose == Pose.Read) 72f else 67f
        if (pose == Pose.Pause || pose == Pose.Done) {
            val bend = if (pose == Pose.Done) -9f else 8f
            shape(Color.Transparent, 3.6f) {
                moveTo(x - 6f, y)
                quadraticTo(x, y + bend, x + 6f, y)
            }
        } else {
            dot(x, y, if (buddy == Buddy.Owl) 7f else 4.6f, ink)
            dot(x - 1.4f, y - 1.4f, 1.4f, Color.White)
        }
        drawOval(blush, Offset(x + (if (x < 64) -14f else 2f), 76f), Size(12f, 6f))
    }
    if (buddy == Buddy.Owl) {
        shape(Color(0xFFFFB439), 2.3f) {
            moveTo(57f, 74f); lineTo(64f, 83f); lineTo(71f, 74f); quadraticTo(64f, 69f, 57f, 74f)
        }
    } else {
        drawOval(ink, Offset(59.5f, 73f), Size(9f, 6f))
        shape(Color.Transparent, 2.5f) {
            moveTo(56f, 80f); quadraticTo(61f, 85f, 64f, 78f); quadraticTo(67f, 85f, 72f, 80f)
        }
    }
}

private fun DrawScope.desk(buddy: Buddy, pose: Pose) {
    val color = buddy.accent
    when (pose) {
        Pose.Rest -> {
            dot(85f, 103f, 12f, ink)
            dot(85f, 103f, 8f, color)
            dot(85f, 103f, 4.5f, page)
            shape(color) {
                moveTo(40f, 89f); lineTo(84f, 89f)
                quadraticTo(85f, 119f, 72f, 119f)
                lineTo(54f, 119f); quadraticTo(40f, 119f, 40f, 89f)
            }
            line(43f, 93f, 80f, 93f, 3f, page)
            dot(63f, 105f, 4.3f, page)
        }
        Pose.Read -> {
            shape(color) {
                moveTo(21f, 89f); lineTo(64f, 96f); lineTo(107f, 89f)
                lineTo(107f, 114f); lineTo(64f, 123f); lineTo(21f, 114f); close()
            }
            shape(page, 2.5f) {
                moveTo(28f, 86f); quadraticTo(52f, 85f, 64f, 94f)
                quadraticTo(76f, 85f, 100f, 86f); lineTo(100f, 92f)
                lineTo(64f, 100f); lineTo(28f, 92f); close()
            }
            line(64f, 100f, 64f, 121f)
            line(79f, 96f, 79f, 106f, 5f, Color(0xFFFFCA59))
        }
        else -> {
            drawRoundRect(color, Offset(23f, 99f), Size(82f, 20f), CornerRadius(8f))
            drawRoundRect(ink, Offset(23f, 99f), Size(82f, 20f), CornerRadius(8f), style = Stroke(3.4f))
            line(32f, 109f, 98f, 109f, 8f, page)
            line(76f, 110f, 76f, 122f, 6f, Color(0xFFFFB83D))
        }
    }
    for (x in listOf(0, 1)) {
        val dx = when (pose) { Pose.Read -> 43f; Pose.Rest -> 26f; Pose.Done -> 49f; else -> 28f }
        val px = 64f + if (x == 0) -dx else dx
        val py = if (pose == Pose.Done) 80f else if (pose == Pose.Ready || pose == Pose.Pause) 98f else 105f
        dot(px, py, 10.5f, ink)
        dot(px, py, 7.4f, buddy.fur)
    }
}

@Composable
fun Portrait(buddy: Buddy, pose: Pose, modifier: Modifier, describe: Boolean = false) {
    val label = if (describe) Modifier.semantics {
        contentDescription = "${pose.label} ${buddy.title}"
    } else Modifier
    Canvas(modifier.then(label)) {
        val unit = size.minDimension / 128f
        withTransform({
            translate((size.width - 128 * unit) / 2, (size.height - 128 * unit) / 2)
            scale(unit, unit, Offset.Zero)
        }) {
            head(buddy)
            expression(buddy, pose)
            desk(buddy, pose)
        }
    }
}
