package io.github.kezlab.studytimer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

private class RecompCounterRef(var count: Int = 0)

/**
 * Optional visual recomposition counter/border enabled only when MainActivity is launched
 * with `--ez recomp_badges true` for Before/After video comparison.
 * In ordinary user sessions and Perfetto profiling (`enabled == false`), this is a strict no-op.
 */
@Composable
fun Modifier.recompBadge(label: String, enabled: Boolean): Modifier {
    if (!enabled) return this

    val counter = remember { RecompCounterRef(0) }
    SideEffect {
        counter.count += 1
    }
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    return this.drawWithContent {
        drawContent()
        val count = counter.count
        val borderColor = when {
            count <= 2 -> Color(0xFF16A34A)
            count <= 10 -> Color(0xFFD97706)
            count <= 40 -> Color(0xFFEA580C)
            else -> Color(0xFFDC2626)
        }
        val strokeWidth = if (count > 10) 2.8.dp.toPx() else 1.6.dp.toPx()
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
            size = Size(
                width = (size.width - strokeWidth).coerceAtLeast(0f),
                height = (size.height - strokeWidth).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            style = Stroke(width = strokeWidth),
        )

        val badgeText = "$label #$count"
        val textWidth = textPaint.measureText(badgeText)
        val padH = 9f
        val badgeW = textWidth + padH * 2f
        val badgeH = 32f
        val left = (size.width - badgeW - 6f).coerceAtLeast(4f)
        val top = 4f
        drawRoundRect(
            color = borderColor.copy(alpha = 0.92f),
            topLeft = Offset(left, top),
            size = Size(badgeW, badgeH),
            cornerRadius = CornerRadius(8f, 8f),
        )
        drawContext.canvas.nativeCanvas.drawText(badgeText, left + padH, top + 23.5f, textPaint)
    }
}
