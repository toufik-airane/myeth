package app.ethnet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

@Composable
internal fun ValueChart(data: Portfolio, totalEth: BigDecimal) {
    val latest = data.latest ?: return
    val currency = data.currency
    val price = data.currentPrice ?: return
    var period by rememberSaveable { mutableStateOf(Period.Day) }
    val points = remember(data.history, data.priorPrices, currency, period) { data.series(period) }
    val cursor = remember(points) { mutableStateOf<Int?>(null) }
    val focus = cursor.value?.let(points::get)
    val value = currency.format(focus?.amount ?: (totalEth * price))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val font = minOf(48f, maxWidth.value / (value.length * .57f * LocalDensity.current.fontScale))
        Text(value, style = MaterialTheme.typography.headlineLarge, fontSize = font.sp,
            lineHeight = 54.sp, letterSpacing = (-.045 * font).sp, maxLines = 1)
    }
    Spacer(Modifier.height(6.dp))
    if (latest.eth.compareTo(totalEth) != 0) {
        Text("Chart updates at the next refresh.", fontSize = 14.sp, color = Muted)
        return
    }
    val trend = points.last().amount.compareTo(points.first().amount)
    val color = when {
        trend > 0 -> Gain
        trend < 0 -> Loss
        else -> Muted
    }
    Box(Modifier.heightIn(min = 28.dp), contentAlignment = Alignment.CenterStart) {
        if (focus != null) {
            val kind = if (focus.estimated) "Estimate" else "Recorded"
            Text("$kind  ·  ${timestamp(focus.time, "MMM d, yyyy  HH:mm:ss")}", style = MaterialTheme.typography.bodyMedium, color = Muted)
        } else if (points.size >= 2) {
            Change(points.first(), points.last(), period, color, currency)
        } else {
            Text("One reading in this range", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
    Spacer(Modifier.height(14.dp))
    if (points.size >= 2) {
        Plot(points, cursor, color, currency)
    } else {
        Box(Modifier.fillMaxWidth().height(160.dp).background(Wash, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            val hint = if (data.history.size > 1) "Choose a longer range to see earlier readings."
                else "Your chart starts with the next reading."
            Text(hint, Modifier.padding(20.dp), textAlign = TextAlign.Center, color = Muted, fontSize = 14.sp)
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        for (option in Period.entries) {
            val selected = option == period
            Box(
                Modifier.weight(1f).height(46.dp).clip(CircleShape)
                    .selectable(selected, role = Role.Tab, onClick = { period = option }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.title,
                    Modifier.background(if (selected) Ink else Color.Transparent, CircleShape)
                        .padding(horizontal = 17.dp, vertical = 8.dp),
                    color = if (selected) Paper else Muted, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    val firstReading = data.history.first().time
    val showPriceNote = remember(points, firstReading) {
        points.first().time >= firstReading && points.any { it.estimated }
    }
    if (showPriceNote) {
        Text(
            "Dashed: saved ETH balances at historical $currency prices.",
            Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center,
            color = Muted, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Change(start: ChartPoint, end: ChartPoint, period: Period, color: Color, currency: Fiat) {
    val difference = end.amount - start.amount
    val sign = when (difference.signum()) { 1 -> "+"; -1 -> "−"; else -> "" }
    val label = when {
        start.estimated && period == Period.Recorded -> "Estimate"
        start.estimated -> if (compactWidth) "Estimate" else "${period.title} estimate"
        period == Period.Recorded -> "Since tracking"
        else -> period.title
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (start.amount.signum() != 0) {
            val amount = difference.abs().movePointRight(2).divide(start.amount, 2, RoundingMode.HALF_UP)
            Row(
                Modifier.background(color.copy(.1f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (difference.signum() != 0) {
                    Canvas(Modifier.size(12.dp)) {
                        val a = size.width * .16f
                        val b = size.width - a
                        val up = difference.signum() > 0
                        val tip = Offset(b, if (up) a else b)
                        val base = if (up) b else a
                        val stroke = 1.6.dp.toPx()
                        drawLine(color, Offset(a, base), tip, stroke, StrokeCap.Round)
                        drawLine(color, Offset(a, tip.y), tip, stroke, StrokeCap.Round)
                        drawLine(color, Offset(b, base), tip, stroke, StrokeCap.Round)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text("$amount%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
            }
            Spacer(Modifier.width(8.dp))
        }
        Text("$sign${currency.format(difference.abs())}", color = color, style = MaterialTheme.typography.labelLarge, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

private fun List<ChartPoint>.nearest(time: Long): Int {
    val index = binarySearchBy(time) { it.time }
    if (index >= 0) return index
    val right = -index - 1
    if (right == size) return lastIndex
    if (right == 0) return 0
    return if (time - this[right - 1].time < this[right].time - time) right - 1 else right
}

@Composable
private fun Plot(points: List<ChartPoint>, cursor: MutableState<Int?>, color: Color, currency: Fiat) {
    val start = points.first().time
    val span = points.last().time - start
    val low = remember(points) { points.minOf { it.amount } }
    val high = remember(points) { points.maxOf { it.amount } }
    val description = "Portfolio value from ${currency.format(points.first().amount)} to ${currency.format(points.last().amount)}. " +
        "Low ${currency.format(low)}, high ${currency.format(high)}."
    Column {
        Box(
            Modifier.fillMaxWidth().height(175.dp).semantics { contentDescription = description }
                .pointerInput(points) {
                    val inset = 7.dp.toPx()
                    fun select(x: Float) {
                        val fraction = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                        cursor.value = points.nearest(start + (span * fraction.toDouble()).toLong())
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        select(down.position.x)
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || change.isConsumed) break
                                val delta = change.position - down.position
                                if (abs(delta.x) > abs(delta.y)) change.consume()
                                select(change.position.x)
                            }
                        } finally {
                            cursor.value = null
                        }
                    }
                }.drawWithCache {
                    val inset = 7.dp.toPx()
                    val margin = 15.dp.toPx()
                    val range = (high - low).toDouble()
                    val line = Path()
                    val area = Path()
                    val estimated = Path()
                    val width = 2.25.dp.toPx()
                    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val dashes = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 4.dp.toPx())))
                    val guide = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
                    val fill = Brush.verticalGradient(listOf(color.copy(.12f), color.copy(.045f), Color.Transparent))
                    fun position(point: ChartPoint): Offset {
                        val x = inset + (size.width - 2 * inset) * ((point.time - start).toDouble() / span).toFloat()
                        val fraction = if (range == 0.0) .5f else ((point.amount - low).toDouble() / range).toFloat()
                        return Offset(x, size.height - margin - (size.height - 2 * margin) * fraction)
                    }
                    area.moveTo(inset, size.height)
                    points.forEachIndexed { i, point ->
                        val (x, y) = position(point)
                        area.lineTo(x, y)
                        if (i == 0) {
                            line.moveTo(x, y)
                            estimated.moveTo(x, y)
                        } else if (point.estimated || points[i - 1].estimated) {
                            estimated.lineTo(x, y)
                            line.moveTo(x, y)
                        } else {
                            line.lineTo(x, y)
                            estimated.moveTo(x, y)
                        }
                    }
                    area.lineTo(size.width - inset, size.height)
                    area.close()
                    val baseline = position(points.first()).y
                    onDrawBehind {
                        drawLine(Muted.copy(.4f), Offset(0f, baseline), Offset(size.width, baseline), .8.dp.toPx(), pathEffect = guide)
                        drawPath(area, fill)
                        drawPath(estimated, color, style = dashes)
                        drawPath(line, color, style = stroke)
                        val selected = cursor.value
                        val marker = position(points[selected ?: points.lastIndex])
                        if (selected != null) drawLine(Muted, Offset(marker.x, 0f), Offset(marker.x, size.height), 1.dp.toPx())
                        drawCircle(color.copy(.15f), 7.dp.toPx(), marker)
                        drawCircle(color, 3.6.dp.toPx(), marker)
                    }
                },
        )
        Row(Modifier.fillMaxWidth()) {
            val format = when {
                span < 2 * 60_000L -> "HH:mm:ss"
                span < DAY -> "HH:mm"
                span < 2 * DAY -> "MMM d HH:mm"
                span < 365 * DAY -> "MMM d"
                else -> "MMM d, yyyy"
            }
            for (i in 0..2) {
                Text(timestamp(start + i * span / 2, format), Modifier.weight(1f),
                    textAlign = when (i) { 0 -> TextAlign.Start; 1 -> TextAlign.Center; else -> TextAlign.End },
                    color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
