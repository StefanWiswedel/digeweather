package com.digeweather.widget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ChartPoint(val t: Long, val v: Float)

enum class SeriesKind { LINE, BARS }

data class ChartSeries(
    val label: String,
    val points: List<ChartPoint>,
    val color: Color,
    val kind: SeriesKind = SeriesKind.LINE,
    val fill: Boolean = false,
    val dashed: Boolean = false,
    val width: Dp = 2.dp,
    /** For bars: how much time one bar covers (bar is drawn across that span). */
    val barSpanMs: Long = 3_600_000,
)

/**
 * Time-series chart in the dashboard's style: faint grid, small serif labels, smooth
 * lines with a soft gradient fill, dashed secondary lines, and gaps where data is
 * missing. Press and drag to read values; the page still scrolls vertically.
 */
@Composable
fun TimeChart(
    series: List<ChartSeries>,
    xMin: Long,
    xMax: Long,
    xTicks: List<Long>,
    xLabel: (Long) -> String,
    tipTime: (Long) -> String,
    valueText: (Float) -> String,
    modifier: Modifier = Modifier,
    yMinFixed: Float? = null,
    yMaxFixed: Float? = null,
    height: Dp = 150.dp,
    /** For screenshots only: pretend a finger is at this fraction of the width. */
    previewTouch: Float? = null,
) {
    val measurer = rememberTextMeasurer()
    var touchX by remember { mutableStateOf<Float?>(null) }
    val labelStyle = remember { body(9.sp, Pal.textTertiary) }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchX = down.position.x
                    var startY = down.position.y
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull() ?: break
                        if (!c.pressed) break
                        // A clearly vertical drag is a page scroll: hide the readout.
                        if (abs(c.position.y - startY) > 40f && abs(c.position.y - startY) > abs(c.position.x - (touchX ?: c.position.x)) * 2) {
                            touchX = null
                            break
                        }
                        touchX = c.position.x
                    }
                    touchX = null
                }
            }
    ) {
        val left = 30.dp.toPx()
        val bottom = 16.dp.toPx()
        val top = 4.dp.toPx()
        val w = size.width - left
        val h = size.height - bottom - top
        if (w <= 0 || h <= 0 || xMax <= xMin) return@Canvas

        val visible = series.map { s -> s.copy(points = s.points.filter { it.t in xMin..xMax }) }
        val values = visible.flatMap { s -> s.points.map { it.v } }
        if (values.isEmpty()) {
            drawLabel(measurer, "No data for this period", Offset(left + w / 2, top + h / 2), labelStyle, center = true)
            return@Canvas
        }
        var lo = yMinFixed ?: values.min()
        var hi = yMaxFixed ?: values.max()
        if (hi - lo < 0.5f) { hi += 0.5f; if (yMinFixed == null) lo -= 0.5f }
        val ticks = niceTicks(lo, hi, 4)
        if (yMinFixed == null) lo = min(lo, ticks.first())
        if (yMaxFixed == null) hi = max(hi, ticks.last())

        fun px(t: Long) = left + (t - xMin).toFloat() / (xMax - xMin) * w
        fun py(v: Float) = top + h - (v - lo) / (hi - lo) * h

        // Grid + axis labels
        for (v in ticks) {
            if (v < lo - 1e-3 || v > hi + 1e-3) continue
            val y = py(v)
            drawLine(Pal.grid, Offset(left, y), Offset(size.width, y), 1f)
            drawLabel(measurer, fmtTick(v), Offset(left - 6.dp.toPx(), y), labelStyle, rightAlign = true)
        }
        for (t in xTicks) {
            if (t < xMin || t > xMax) continue
            val x = px(t)
            drawLine(Pal.grid, Offset(x, top), Offset(x, top + h), 1f)
            drawLabel(measurer, xLabel(t), Offset(x, size.height - bottom / 2), labelStyle, center = true)
        }

        // Series (bars first so lines sit on top)
        for (s in visible.sortedBy { if (it.kind == SeriesKind.BARS) 0 else 1 }) {
            if (s.points.isEmpty()) continue
            when (s.kind) {
                SeriesKind.BARS -> {
                    val bw = max(1.5f, (s.barSpanMs.toFloat() / (xMax - xMin)) * w * 0.7f)
                    for (p in s.points) {
                        if (p.v <= 0f) continue
                        val cx = px(p.t + s.barSpanMs / 2)
                        val y = py(p.v)
                        drawRoundRect(
                            s.color.copy(alpha = 0.75f),
                            topLeft = Offset(cx - bw / 2, y),
                            size = Size(bw, top + h - y),
                            cornerRadius = CornerRadius(min(bw / 2, 3.dp.toPx())),
                        )
                    }
                }
                SeriesKind.LINE -> {
                    for (seg in splitAtGaps(s.points)) {
                        val pts = seg.map { Offset(px(it.t), py(it.v)) }
                        val path = smoothPath(pts, top, top + h)
                        if (s.fill && pts.size > 1) {
                            val area = Path().apply {
                                addPath(path)
                                lineTo(pts.last().x, top + h)
                                lineTo(pts.first().x, top + h)
                                close()
                            }
                            drawPath(area, Brush.verticalGradient(listOf(s.color.copy(alpha = 0.14f), s.color.copy(alpha = 0f)), top, top + h))
                        }
                        if (pts.size == 1) {
                            drawCircle(s.color, 2.dp.toPx(), pts[0])
                        } else {
                            drawPath(
                                path, if (s.dashed) s.color.copy(alpha = 0.45f) else s.color,
                                style = Stroke(
                                    width = s.width.toPx(), cap = StrokeCap.Round,
                                    pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Touch readout
        val tx = touchX ?: previewTouch?.let { left + it * w } ?: return@Canvas
        val t = xMin + ((tx - left) / w * (xMax - xMin)).toLong()
        val readings = visible.mapNotNull { s ->
            val near = s.points.minByOrNull { abs(it.t + (if (s.kind == SeriesKind.BARS) s.barSpanMs / 2 else 0) - t) } ?: return@mapNotNull null
            val nt = near.t + if (s.kind == SeriesKind.BARS) s.barSpanMs / 2 else 0
            if (abs(nt - t) > max((xMax - xMin) / 20, s.barSpanMs)) null else Triple(s, near, nt)
        }
        if (readings.isEmpty()) return@Canvas
        val main = readings.first()
        val x = px(main.third)
        drawLine(Pal.borderSubtle.copy(alpha = 0.5f), Offset(x, top), Offset(x, top + h), 1.dp.toPx())
        for ((s, p, nt) in readings) {
            if (s.kind == SeriesKind.LINE) {
                drawCircle(Pal.bgSurface, 4.dp.toPx(), Offset(px(nt), py(p.v)))
                drawCircle(s.color, 4.dp.toPx(), Offset(px(nt), py(p.v)), style = Stroke(2.dp.toPx()))
            }
        }
        val lines = buildString {
            append(tipTime(main.second.t))
            for ((s, p, _) in readings) append("\n").append(if (readings.size > 1) "${s.label} " else "").append(valueText(p.v))
        }
        val tip = measurer.measure(lines, TextStyle(fontFamily = Fraunces, fontSize = 11.sp, color = Pal.textPrimary, lineHeight = 14.sp))
        val pad = 8.dp.toPx()
        val boxW = tip.size.width + pad * 2
        val boxH = tip.size.height + pad * 2
        val bx = (if (x + 10.dp.toPx() + boxW < size.width) x + 10.dp.toPx() else x - 10.dp.toPx() - boxW).coerceAtLeast(0f)
        drawRoundRect(Color(0xF2211E19), Offset(bx, top), Size(boxW, boxH), CornerRadius(8.dp.toPx()))
        drawRoundRect(Pal.borderSubtle, Offset(bx, top), Size(boxW, boxH), CornerRadius(8.dp.toPx()), style = Stroke(1f))
        drawText(tip, topLeft = Offset(bx + pad, top + pad))
    }
}

private fun DrawScope.drawLabel(
    m: TextMeasurer, text: String, at: Offset, style: TextStyle,
    center: Boolean = false, rightAlign: Boolean = false,
) {
    val r = m.measure(text, style)
    val x = when {
        center -> at.x - r.size.width / 2f
        rightAlign -> at.x - r.size.width
        else -> at.x
    }.coerceIn(0f, max(0f, size.width - r.size.width))
    drawText(r, topLeft = Offset(x, at.y - r.size.height / 2f))
}

/** Smooth curve through the points (like Chart.js tension 0.4), kept inside [yTop, yBottom]. */
private fun smoothPath(p: List<Offset>, yTop: Float, yBottom: Float): Path {
    val path = Path()
    if (p.isEmpty()) return path
    path.moveTo(p[0].x, p[0].y)
    if (p.size == 2) { path.lineTo(p[1].x, p[1].y); return path }
    val k = 0.2f
    for (i in 0 until p.size - 1) {
        val p0 = p[max(0, i - 1)]
        val p1 = p[i]
        val p2 = p[i + 1]
        val p3 = p[min(p.size - 1, i + 2)]
        val c1 = Offset(p1.x + (p2.x - p0.x) * k, (p1.y + (p2.y - p0.y) * k).coerceIn(yTop, yBottom))
        val c2 = Offset(p2.x - (p3.x - p1.x) * k, (p2.y - (p3.y - p1.y) * k).coerceIn(yTop, yBottom))
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
    }
    return path
}

/**
 * Break a line where readings are missing: an interval more than twice as long as
 * both its neighbours (the web dashboard's rule, which copes with mixed hourly and
 * per-minute data), or longer than 3 hours.
 */
fun splitAtGaps(points: List<ChartPoint>): List<List<ChartPoint>> {
    val pts = points.sortedBy { it.t }
    if (pts.size < 3) return listOf(pts)
    val iv = (0 until pts.size - 1).map { pts[it + 1].t - pts[it].t }
    val out = mutableListOf<MutableList<ChartPoint>>(mutableListOf(pts[0]))
    for (i in iv.indices) {
        val prev = if (i > 0) iv[i - 1] else iv.getOrElse(i + 1) { iv[i] }
        val next = if (i < iv.size - 1) iv[i + 1] else iv.getOrElse(i - 1) { iv[i] }
        val gap = (iv[i] > prev * 2 && iv[i] > next * 2) || iv[i] > 3 * 3_600_000L
        if (gap) out += mutableListOf<ChartPoint>()
        out.last() += pts[i + 1]
    }
    return out.filter { it.isNotEmpty() }
}

private fun niceTicks(lo: Float, hi: Float, count: Int): List<Float> {
    val span = (hi - lo).toDouble()
    val raw = span / count
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    val start = floor(lo / step) * step
    val end = ceil(hi / step) * step
    val out = mutableListOf<Float>()
    var v = start
    while (v <= end + step / 2) { out += v.toFloat(); v += step }
    return out
}

private fun fmtTick(v: Float): String =
    if (abs(v - Math.round(v)) < 0.01f) Math.round(v).toString() else String.format(java.util.Locale.US, "%.1f", v)
