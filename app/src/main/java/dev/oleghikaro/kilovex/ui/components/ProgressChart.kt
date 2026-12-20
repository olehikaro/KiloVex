package dev.oleghikaro.kilovex.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlin.math.abs

data class ChartPoint(
    val label: String,
    val value: Double
)

@Composable
fun ProgressChart(
    points: List<ChartPoint>,
    unit: String = "кг",
    accentColor: Color = KiloColors.Crimson,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KiloColors.Card),
            contentAlignment = Alignment.Center
        ) {
            Text("Недостаточно данных для графика", color = KiloColors.TextMuted, fontSize = 13.sp)
        }
        return
    }

    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex) }
    val safeIdx = selectedIdx.coerceIn(0, points.lastIndex)
    val selected = points[safeIdx]
    val minVal = points.minOf { it.value }
    val maxVal = points.maxOf { it.value }
    val range = (maxVal - minVal).takeIf { it > 0.01 } ?: (maxVal.coerceAtLeast(1.0) * 0.2)
    val padMin = (minVal - range * 0.15).coerceAtLeast(0.0)
    val padMax = maxVal + range * 0.15
    val totalRange = (padMax - padMin).coerceAtLeast(1.0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(KiloColors.Card)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${TrainingMath.formatWeight(selected.value)} $unit",
                color = KiloColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(text = selected.label, color = KiloColors.TextSecondary, fontSize = 12.sp)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(points) {
                    detectTapGestures { tap ->
                        if (points.size == 1) {
                            selectedIdx = 0
                            return@detectTapGestures
                        }
                        val step = size.width / (points.size - 1).toFloat()
                        val idx = (0..points.lastIndex).minByOrNull { abs(it * step - tap.x) } ?: 0
                        selectedIdx = idx
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val gridSteps = 3
            for (g in 0..gridSteps) {
                val gy = h * g / gridSteps
                drawLine(
                    color = KiloColors.Border.copy(alpha = 0.6f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f
                )
            }

            val coords = points.mapIndexed { i, p ->
                val x = if (points.size == 1) w / 2f else w * i / (points.size - 1).toFloat()
                val y = h - ((p.value - padMin) / totalRange * h).toFloat()
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h)
                    lineTo(coords.first().x, h)
                    close()
                }
                drawPath(
                    fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.32f), Color.Transparent),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    linePath,
                    color = accentColor,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            coords.forEachIndexed { idx, pt ->
                val isSel = idx == safeIdx
                drawCircle(
                    color = if (isSel) Color.White else accentColor,
                    radius = if (isSel) 7f else 4.2f,
                    center = pt
                )
                if (isSel) {
                    drawCircle(color = accentColor, radius = 4f, center = pt)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = points.first().label, color = KiloColors.TextMuted, fontSize = 11.sp)
            if (points.size > 1) {
                Text(text = points.last().label, color = KiloColors.TextMuted, fontSize = 11.sp)
            }
        }
    }
}
