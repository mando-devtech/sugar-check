package com.sugarcheck.app.ui.dashboard

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sugarcheck.app.data.local.entity.LogEntryWithDetails
import com.sugarcheck.app.domain.model.ClinicalMetrics
import com.sugarcheck.app.domain.model.GlucoseRangeZone
import com.sugarcheck.app.ui.theme.ClinicalColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun MySugrChart(
    selectedDate: LocalDate,
    entries: List<LogEntryWithDetails>,
    lowBelow: Int,
    greenMax: Int,
    orangeMax: Int,
    modifier: Modifier = Modifier
) {
    val zoneId = ZoneId.systemDefault()
    val dayStart = selectedDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val dayDurationMs = 86_400_000f

    val glucosePoints = entries
        .mapNotNull { item -> item.glucose?.let { item.entry.occurredAt to it } }
        .sortedBy { it.first }

    val lineColor = MaterialTheme.colorScheme.onSurface
    val labelColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Curva glucémica diaria (mg/dL)", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "Objetivo $lowBelow–$greenMax",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            ) {
                val leftPad = 38.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val topPad = 14.dp.toPx()
                val chartWidth = size.width - leftPad - 8.dp.toPx()
                val chartHeight = size.height - topPad - bottomPad

                val minGlucose = 40f
                val maxGlucose = 320f

                fun yForValue(mgDl: Float): Float {
                    val clamped = mgDl.coerceIn(minGlucose, maxGlucose)
                    val ratio = (clamped - minGlucose) / (maxGlucose - minGlucose)
                    return topPad + chartHeight * (1f - ratio)
                }

                fun xForEpoch(epochMs: Long): Float {
                    val offset = (epochMs - dayStart).coerceIn(0L, 86_400_000L)
                    return leftPad + (offset / dayDurationMs) * chartWidth
                }

                val yHigh = yForValue(orangeMax.toFloat())
                val yOrange = yForValue(greenMax.toFloat())
                val yLow = yForValue(lowBelow.toFloat())

                // 4 clinical bands
                drawRect(
                    color = ClinicalColors.HighRed.copy(alpha = 0.12f),
                    topLeft = Offset(leftPad, topPad),
                    size = Size(chartWidth, yHigh - topPad)
                )
                drawRect(
                    color = ClinicalColors.ElevatedOrange.copy(alpha = 0.14f),
                    topLeft = Offset(leftPad, yHigh),
                    size = Size(chartWidth, yOrange - yHigh)
                )
                drawRect(
                    color = ClinicalColors.InRangeGreenBright.copy(alpha = 0.14f),
                    topLeft = Offset(leftPad, yOrange),
                    size = Size(chartWidth, yLow - yOrange)
                )
                drawRect(
                    color = ClinicalColors.LowRed.copy(alpha = 0.14f),
                    topLeft = Offset(leftPad, yLow),
                    size = Size(chartWidth, (topPad + chartHeight) - yLow)
                )

                val axisPaint = Paint().apply {
                    color = mutedColor.toArgb()
                    textSize = 10.dp.toPx()
                    isAntiAlias = true
                }
                listOf(lowBelow, greenMax, orangeMax).forEach { threshold ->
                    val y = yForValue(threshold.toFloat())
                    drawLine(
                        color = mutedColor.copy(alpha = 0.25f),
                        start = Offset(leftPad, y),
                        end = Offset(leftPad + chartWidth, y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        threshold.toString(),
                        4.dp.toPx(),
                        y + 4.dp.toPx(),
                        axisPaint
                    )
                }

                // Event markers along the bottom axis (doses and meals)
                val markerY = topPad + chartHeight + 8.dp.toPx()
                entries.forEach { item ->
                    val x = xForEpoch(item.entry.occurredAt)
                    if (item.doses.isNotEmpty()) {
                        val hasBasal = item.doses.any { it.insulinId == ClinicalMetrics.LANTUS_ID }
                        val markerColor = if (hasBasal) ClinicalColors.LantusBlue else ClinicalColors.HumalogPurple
                        drawCircle(color = markerColor, radius = 4.dp.toPx(), center = Offset(x, markerY))
                    } else if (item.meals.isNotEmpty()) {
                        drawCircle(color = ClinicalColors.ElevatedOrange, radius = 3.5.dp.toPx(), center = Offset(x, markerY))
                    }
                }

                // Connected glucose curve
                if (glucosePoints.size >= 2) {
                    val path = Path()
                    glucosePoints.forEachIndexed { idx, (epoch, reading) ->
                        val p = Offset(xForEpoch(epoch), yForValue(reading.valueMgDl.toFloat()))
                        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(
                        path = path,
                        color = lineColor.copy(alpha = 0.85f),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Colored dots + value labels
                val valuePaint = Paint().apply {
                    color = labelColor.toArgb()
                    textSize = 11.dp.toPx()
                    isFakeBoldText = true
                    isAntiAlias = true
                }
                glucosePoints.forEach { (epoch, reading) ->
                    val cx = xForEpoch(epoch)
                    val cy = yForValue(reading.valueMgDl.toFloat())
                    val zone = GlucoseRangeZone.fromDb(reading.rangeZone)
                    val dotColor = ClinicalColors.forZone(zone)
                    drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = dotColor, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
                    drawContext.canvas.nativeCanvas.drawText(
                        reading.valueMgDl.toString(),
                        (cx - 10.dp.toPx()).coerceAtLeast(leftPad),
                        (cy - 9.dp.toPx()).coerceAtLeast(topPad + 10.dp.toPx()),
                        valuePaint
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("00h", "06h", "12h", "18h", "24h").forEach { hour ->
                    Text(hour, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
