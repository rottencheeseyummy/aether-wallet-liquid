package com.aether.wallet.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Smooth minimalist cubic-bezier balance pulse sparkline for the dashboard.
 */
@Composable
fun CashflowSparkline(
    points: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 74.dp
) {
    val safePoints = if (points.size >= 2) points else listOf(100L, 120L, 115L, 140L)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val minVal = safePoints.minOrNull()?.toFloat() ?: 0f
        val maxVal = safePoints.maxOrNull()?.toFloat() ?: 1f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val padY = 10.dp.toPx()
        val usableH = (size.height - padY * 2).coerceAtLeast(1f)
        val stepX = size.width / (safePoints.size - 1).coerceAtLeast(1)

        val coords = safePoints.mapIndexed { idx, v ->
            val x = idx * stepX
            val normalized = (v.toFloat() - minVal) / range
            val y = size.height - padY - normalized * usableH
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.lastIndex) {
                val curr = coords[i]
                val next = coords[i + 1]
                val ctrlX = (curr.x + next.x) / 2f
                cubicTo(ctrlX, curr.y, ctrlX, next.y, next.x, next.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent)
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )

        val last = coords.last()
        drawCircle(
            color = lineColor.copy(alpha = 0.25f),
            radius = 8.dp.toPx(),
            center = last
        )
        drawCircle(
            color = lineColor,
            radius = 3.8.dp.toPx(),
            center = last
        )
    }
}
