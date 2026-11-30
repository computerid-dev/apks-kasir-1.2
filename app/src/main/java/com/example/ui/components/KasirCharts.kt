package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.services.Formatters
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceLow
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DailyTrendPoint
import com.example.ui.viewmodel.PaymentBreakdownItem
import kotlin.math.max

@Composable
fun RevenueProfitTrendChart(
    points: List<DailyTrendPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) {
        EmptyChartBox("Belum ada data tren penjualan untuk periode ini.", modifier)
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = MoneyEmerald, label = "Omzet")
            LegendDot(color = MoneyEmeraldBright, label = "Laba Bersih")
        }
        Spacer(Modifier.height(12.dp))

        val maxVal = max(1L, points.maxOf { max(it.revenue, it.profit) })
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 12f
            val padBottom = 14f
            val chartH = (h - padTop - padBottom).coerceAtLeast(10f)

            // Subtle horizontal grid lines
            for (i in 0..3) {
                val gy = padTop + (chartH / 3f) * i
                drawLine(
                    color = ObsidianOutline.copy(alpha = 0.45f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1.5f
                )
            }

            val stepX = if (points.size > 1) w / (points.size - 1).toFloat() else w / 2f
            fun xAt(idx: Int) = if (points.size == 1) w / 2f else idx * stepX
            fun yAt(value: Long): Float {
                val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                return padTop + chartH * (1f - ratio)
            }

            if (points.size >= 2) {
                val revLine = Path()
                val revArea = Path()
                val profitLine = Path()

                points.forEachIndexed { idx, pt ->
                    val x = xAt(idx)
                    val yRev = yAt(pt.revenue)
                    val yProf = yAt(pt.profit.coerceAtLeast(0L))
                    if (idx == 0) {
                        revLine.moveTo(x, yRev)
                        revArea.moveTo(x, padTop + chartH)
                        revArea.lineTo(x, yRev)
                        profitLine.moveTo(x, yProf)
                    } else {
                        val prevX = xAt(idx - 1)
                        val prevYRev = yAt(points[idx - 1].revenue)
                        val prevYProf = yAt(points[idx - 1].profit.coerceAtLeast(0L))
                        val midX = (prevX + x) / 2f
                        revLine.cubicTo(midX, prevYRev, midX, yRev, x, yRev)
                        revArea.cubicTo(midX, prevYRev, midX, yRev, x, yRev)
                        profitLine.cubicTo(midX, prevYProf, midX, yProf, x, yProf)
                    }
                    if (idx == points.lastIndex) {
                        revArea.lineTo(x, padTop + chartH)
                        revArea.close()
                    }
                }

                drawPath(
                    path = revArea,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MoneyEmerald.copy(alpha = 0.28f),
                            MoneyEmerald.copy(alpha = 0.01f)
                        )
                    )
                )
                drawPath(
                    path = revLine,
                    color = MoneyEmerald,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
                drawPath(
                    path = profitLine,
                    color = MoneyEmeraldBright,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
            }

            points.forEachIndexed { idx, pt ->
                val x = xAt(idx)
                drawCircle(color = MoneyEmerald, radius = 6f, center = Offset(x, yAt(pt.revenue)))
                drawCircle(
                    color = MoneyEmeraldBright,
                    radius = 5f,
                    center = Offset(x, yAt(pt.profit.coerceAtLeast(0L)))
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val labels = if (points.size <= 4) points else listOf(points.first(), points[points.size / 2], points.last())
            labels.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun PaymentDonutChart(
    items: List<PaymentBreakdownItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        EmptyChartBox("Belum ada transaksi pembayaran tercatat.", modifier)
        return
    }

    val palette = listOf(
        MoneyEmerald,
        StatusInfo,
        MoneyEmeraldBright,
        StatusWarning,
        Color(0xFFA78BFA)
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Canvas(modifier = Modifier.size(116.dp)) {
            val stroke = 22f
            var startAngle = -90f
            items.forEachIndexed { idx, item ->
                val sweep = (item.sharePercent / 100f) * 360f
                drawArc(
                    color = palette[idx % palette.size],
                    startAngle = startAngle,
                    sweepAngle = sweep.coerceAtLeast(2f),
                    useCenter = false,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
                startAngle += sweep
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val color = palette[idx % palette.size]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${item.method.label} (${item.count}x)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${item.sharePercent.toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun HourlySalesBarChart(
    buckets: List<Pair<Int, Long>>,
    modifier: Modifier = Modifier
) {
    val active = buckets.filter { it.second > 0L }
    if (active.isEmpty()) {
        EmptyChartBox("Distribusi jam sibuk muncul setelah ada transaksi.", modifier)
        return
    }
    val maxRev = max(1L, buckets.maxOf { it.second })

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val count = buckets.size.coerceAtLeast(1)
            val gap = 6f
            val barW = ((size.width - gap * (count - 1)) / count.toFloat()).coerceAtLeast(4f)
            buckets.forEachIndexed { idx, (_, amt) ->
                val ratio = (amt.toFloat() / maxRev.toFloat()).coerceIn(0f, 1f)
                val barH = (size.height * ratio).coerceAtLeast(if (amt > 0) 8f else 3f)
                val left = idx * (barW + gap)
                val top = size.height - barH
                drawRoundRect(
                    color = if (amt > 0) MoneyEmerald else ObsidianOutline.copy(alpha = 0.4f),
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val firstH = buckets.firstOrNull()?.first ?: 8
            val midH = buckets.getOrNull(buckets.size / 2)?.first ?: 14
            val lastH = buckets.lastOrNull()?.first ?: 21
            listOf(firstH, midH, lastH).forEach { h ->
                Text(
                    text = "${h.toString().padStart(2, '0')}:00",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
        val peak = active.maxByOrNull { it.second }
        if (peak != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Jam tersibuk: ${peak.first.toString().padStart(2, '0')}:00 (${Formatters.rupiah(peak.second)})",
                style = MaterialTheme.typography.bodySmall,
                color = MoneyEmeraldBright
            )
        }
    }
}

@Composable
fun DeterministicQrisMatrix(
    payload: String,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(164.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(12.dp)
    ) {
        val grid = 21
        val cell = size.width / grid.toFloat()

        fun drawFinder(startX: Int, startY: Int) {
            for (y in 0 until 7) {
                for (x in 0 until 7) {
                    val isBorder = x == 0 || x == 6 || y == 0 || y == 6
                    val isCenter = x in 2..4 && y in 2..4
                    if (isBorder || isCenter) {
                        drawRect(
                            color = Color(0xFF0A0E0C),
                            topLeft = Offset((startX + x) * cell, (startY + y) * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(grid - 7, 0)
        drawFinder(0, grid - 7)

        val hashSeed = payload.hashCode()
        for (y in 0 until grid) {
            for (x in 0 until grid) {
                val inTopLeft = x < 8 && y < 8
                val inTopRight = x >= grid - 8 && y < 8
                val inBottomLeft = x < 8 && y >= grid - 8
                if (inTopLeft || inTopRight || inBottomLeft) continue

                val charVal = payload[(x * 7 + y * 13).mod(payload.length.coerceAtLeast(1))].code
                val bit = ((charVal xor (hashSeed shr ((x + y) % 16))) + x * y) % 2 == 0
                if (bit) {
                    drawRect(
                        color = Color(0xFF0A0E0C),
                        topLeft = Offset(x * cell, y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun EmptyChartBox(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurfaceLow)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}
