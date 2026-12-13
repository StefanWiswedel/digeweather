package com.digeweather.widget.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digeweather.widget.ForecastDay
import com.digeweather.widget.ForecastHour
import com.digeweather.widget.Forecast
import com.digeweather.widget.StationData
import com.digeweather.widget.UiState
import com.digeweather.widget.toEpochMs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
private val DAY = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)
private val TIP_DAY = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ENGLISH)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

private fun local(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
private fun f1(v: Float?) = v?.let { String.format(Locale.US, "%.1f", it) } ?: "--"

@Composable
fun WeatherScreen(state: UiState, contentPadding: PaddingValues, previewTouch: Float? = null, previewRange: String? = null) {
    val now = rememberNow()
    var range by rememberSaveable { mutableStateOf(previewRange ?: "24H") }
    val st = state.station
    val cur = st?.current
    val ageMs = cur?.let { now - it.time }
    val live = ageMs != null && ageMs < 5 * 60_000 && !state.offline

    LazyColumn(
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        item {
            Header("Copenhagen", "Digeweather Station") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cur?.batteryLow == true) {
                        Text("Low battery", style = body(11.sp, Pal.warn))
                        Spacer(Modifier.width(8.dp))
                    }
                    StatusPip(live, when {
                        state.offline && st == null -> "Offline"
                        live -> "Live"
                        else -> "Stale"
                    })
                }
            }
        }
        item { Hero(st, ageMs) }
        item { Metrics(st) }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("History", style = body(13.sp, Pal.textTertiary, FontWeight.Medium), modifier = Modifier.weight(1f).padding(start = 2.dp))
                RangeSelector(listOf("24H", "7D"), range) { range = it }
            }
        }
        item { HistoryCharts(st, range, now, previewTouch) }
        item { Spacer(Modifier.height(16.dp)); SectionLabel("10-Day Forecast") }
        val days = state.forecast
        if (days.isNullOrEmpty()) {
            item {
                Text(
                    if (state.forecastFailed) "Forecast unavailable" else "Loading forecast…",
                    style = body(13.sp, Pal.textTertiary, italic = true),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val lo = days.minOf { it.min }
            val hi = days.maxOf { it.max }
            items(days, key = { it.date.toString() }) { d ->
                ForecastRow(d, lo, hi, d.date == LocalDate.now(), d.date == LocalDate.now().plusDays(1))
                Spacer(Modifier.height(4.dp))
            }
        }
        item { Footer("Forecast by MET Norway", "Bresser 5-in-1 · ESP32 + CC1101") }
    }
}

@Composable
private fun Hero(st: StationData?, ageMs: Long?) {
    val t = st?.current?.temp
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row {
            Text(f1(t), style = display(80.sp, FontWeight.Bold).copy(letterSpacing = (-2).sp, lineHeight = 80.sp))
            Text("°", style = display(30.sp, FontWeight.Light, Pal.textTertiary), modifier = Modifier.padding(start = 3.dp, top = 6.dp))
        }
        val condition = when {
            t == null -> "Loading"
            t < 0 -> "Freezing"
            t < 10 -> "Cold"
            t < 20 -> "Mild"
            t < 25 -> "Warm"
            else -> "Hot"
        }
        Text(condition, style = body(15.sp, Pal.textSecondary, italic = true))
        Spacer(Modifier.height(8.dp))
        Row {
            Text("Updated ", style = body(12.sp, Pal.textGhost))
            Text(
                ageMs?.let { agoText(it) } ?: "--",
                style = body(12.sp, if (ageMs != null && ageMs > 86_400_000) Pal.err else Pal.textTertiary),
            )
        }
    }
}

@Composable
private fun Metrics(st: StationData?) {
    val c = st?.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 12.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCard("Humidity", c?.humidity?.roundToInt()?.toString() ?: "--", "%", Pal.humidity, Modifier.weight(1f))
        MetricCard("Wind", f1(c?.wind), "m/s", Pal.wind, Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniCompass(c?.windDir ?: 0f)
                Spacer(Modifier.width(4.dp))
                Text(c?.windDir?.let { compassName(it) } ?: "--", style = body(9.sp, Pal.textTertiary))
            }
        }
        MetricCard("Gust", f1(c?.gust), "m/s", Pal.gust, Modifier.weight(1f)) {
            Text("24h max ${f1(st?.summary?.gust24h?.takeIf { !it.isNaN() }?.toFloat())}", style = body(10.sp, Pal.textGhost))
        }
        MetricCard("Rain 24h", f1(st?.summary?.rain24h?.toFloat()), "mm", Pal.rain, Modifier.weight(1f)) {
            Text("1h: ${f1(st?.rainLastHour())}mm", style = body(10.sp, Pal.textGhost))
        }
    }
}

private fun compassName(deg: Float): String {
    val dirs = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    return dirs[((deg / 22.5f).roundToInt() % 16 + 16) % 16]
}

// ---------- History charts ----------

@Composable
private fun HistoryCharts(st: StationData?, range: String, now: Long, previewTouch: Float?) {
    val day = range == "24H"
    val xMax = now
    val xMin = now - if (day) 24 * 3_600_000L else 7 * 24 * 3_600_000L
    val ticks = remember(range, now / 600_000) { timeTicks(xMin, xMax, day) }
    val xLabel: (Long) -> String = { t -> if (day) local(t).format(HHMM) else local(t).format(DAY) }
    val tip: (Long) -> String = { t -> if (day) local(t).format(HHMM) else local(t).format(TIP_DAY) }

    val hourly = st?.hourly.orEmpty()
    val history = st?.history.orEmpty()
    val histStart = history.firstOrNull()?.time ?: Long.MAX_VALUE
    // Hourly averages are plotted mid-hour; for 24H the minute readings take over where they start.
    val hours = if (day) hourly.filter { it.start + 3_600_000 <= histStart } else hourly
    fun mid(h: com.digeweather.widget.HourAgg) = h.start + 1_800_000

    val temp = hours.mapNotNull { h -> h.tempAvg?.let { ChartPoint(mid(h), it) } } +
        (if (day) history.mapNotNull { r -> r.temp?.let { ChartPoint(r.time, it) } } else emptyList())
    val wind = hours.mapNotNull { h -> h.windAvg?.let { ChartPoint(mid(h), it) } } +
        (if (day) history.mapNotNull { r -> r.wind?.let { ChartPoint(r.time, it) } } else emptyList())
    val hum = hours.mapNotNull { h -> h.humidityAvg?.let { ChartPoint(mid(h), it) } } +
        (if (day) history.mapNotNull { r -> r.humidity?.let { ChartPoint(r.time, it) } } else emptyList())

    ChartCard("Temperature", if (!day) listOf("Avg" to Pal.temp, "Min" to Pal.rain, "Max" to Pal.temp) else emptyList()) {
        TimeChart(
            series = buildList {
                add(ChartSeries(if (day) "Temp" else "Avg", temp, Pal.temp, fill = true))
                if (!day) {
                    add(ChartSeries("Min", hourly.mapNotNull { h -> h.tempMin?.let { ChartPoint(mid(h), it) } }, Pal.rain, dashed = true, width = 1.dp))
                    add(ChartSeries("Max", hourly.mapNotNull { h -> h.tempMax?.let { ChartPoint(mid(h), it) } }, Pal.temp, dashed = true, width = 1.dp))
                }
            },
            xMin = xMin, xMax = xMax, xTicks = ticks, xLabel = xLabel, tipTime = tip,
            valueText = { "${f1(it)}°" }, previewTouch = previewTouch,
        )
    }
    ChartCard("Wind Speed", if (!day) listOf("Avg" to Pal.wind, "Gust" to Pal.gust) else emptyList()) {
        TimeChart(
            series = buildList {
                add(ChartSeries(if (day) "Wind" else "Avg", wind, Pal.wind, fill = true))
                if (!day) add(ChartSeries("Gust", hourly.mapNotNull { h -> (h.gustMax ?: h.windMax)?.let { ChartPoint(mid(h), it) } }, Pal.gust, dashed = true, width = 1.dp))
            },
            xMin = xMin, xMax = xMax, xTicks = ticks, xLabel = xLabel, tipTime = tip,
            valueText = { "${f1(it)} m/s" }, yMinFixed = 0f,
        )
    }
    ChartCard(if (day) "Rainfall per hour" else "Rainfall per day") {
        val bars = if (day) hourlyRain(st) else dailyRain(st)
        TimeChart(
            series = listOf(ChartSeries("Rain", bars, Pal.rain, kind = SeriesKind.BARS, barSpanMs = if (day) 3_600_000 else 86_400_000)),
            xMin = xMin, xMax = xMax, xTicks = ticks, xLabel = xLabel,
            tipTime = { t -> if (day) local(t).format(HHMM) + "–" + local(t + 3_600_000).format(HHMM) else local(t).format(DAY) },
            valueText = { "${f1(it)} mm" }, yMinFixed = 0f,
        )
    }
    ChartCard("Humidity") {
        TimeChart(
            series = listOf(ChartSeries("Humidity", hum, Pal.humidity, fill = true)),
            xMin = xMin, xMax = xMax, xTicks = ticks, xLabel = xLabel, tipTime = tip,
            valueText = { "${it.roundToInt()}%" }, yMinFixed = 0f, yMaxFixed = 100f,
        )
    }
}

/** Rain per clock hour: minute readings where we have them, hourly totals before that. */
private fun hourlyRain(st: StationData?): List<ChartPoint> {
    if (st == null) return emptyList()
    val byHour = sortedMapOf<Long, Float>()
    for (h in st.hourly) h.rain?.let { byHour[h.start] = it }
    val groups = st.history.filter { it.rain != null && it.rain >= 0 }
        .groupBy { local(it.time).truncatedTo(ChronoUnit.HOURS) }
    for ((hourStart, rs) in groups) {
        var sum = 0f
        for (i in 1 until rs.size) {
            val d = rs[i].rain!! - rs[i - 1].rain!!
            if (d > 0 && rs[i].time - rs[i - 1].time <= 10 * 60_000) sum += d
        }
        byHour[hourStart.toEpochMs()] = sum
    }
    return byHour.map { (t, v) -> ChartPoint(t, v) }
}

private fun dailyRain(st: StationData?): List<ChartPoint> {
    if (st == null) return emptyList()
    return hourlyRain(st)
        .groupBy { local(it.t).toLocalDate() }
        .map { (d, pts) -> ChartPoint(d.atStartOfDay().toEpochMs(), pts.sumOf { it.v.toDouble() }.toFloat()) }
        .sortedBy { it.t }
}

private fun timeTicks(xMin: Long, xMax: Long, day: Boolean): List<Long> {
    val out = mutableListOf<Long>()
    var t = local(xMin).truncatedTo(if (day) ChronoUnit.HOURS else ChronoUnit.DAYS)
    while (true) {
        t = t.plusHours(if (day) 1 else 24)
        val ms = t.toEpochMs()
        if (ms > xMax) break
        if (!day || t.hour % 6 == 0) out += ms
    }
    return out
}

@Composable
private fun ChartCard(title: String, legend: List<Pair<String, androidx.compose.ui.graphics.Color>> = emptyList(), chart: @Composable () -> Unit) {
    DCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), radius = 16.dp, padding = 0.dp) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = display(14.sp, FontWeight.Medium, Pal.textSecondary), modifier = Modifier.weight(1f))
                for ((name, color) in legend) {
                    Box(Modifier.width(10.dp).height(2.dp).background(color.copy(alpha = if (name == "Avg") 1f else 0.5f)))
                    Text(" $name  ", style = body(9.sp, Pal.textTertiary))
                }
            }
            chart()
        }
    }
}

// ---------- Forecast ----------

@Composable
private fun ForecastRow(d: ForecastDay, lo: Double, hi: Double, isToday: Boolean, isTomorrow: Boolean) {
    var open by rememberSaveable(d.date.toString()) { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    DCard(Modifier.fillMaxWidth(), radius = 12.dp, raised = open, padding = 0.dp, onClick = { open = !open }) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(52.dp)) {
                    Text(
                        when { isToday -> "Today"; isTomorrow -> "Tmrw"; else -> d.date.format(WEEKDAY) },
                        style = display(13.sp, FontWeight.Medium, Pal.textSecondary),
                    )
                    Text(d.date.format(MONTH_DAY), style = body(10.sp, Pal.textTertiary))
                }
                Text(Forecast.icon(d.symbol), fontSize = 20.sp, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
                Spacer(Modifier.width(8.dp))
                TempBar(d.min, d.max, lo, hi, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.width(64.dp), horizontalAlignment = Alignment.End) {
                    Row {
                        Text("${d.max.roundToInt()}°", style = display(14.sp, FontWeight.SemiBold))
                        Spacer(Modifier.width(6.dp))
                        Text("${d.min.roundToInt()}°", style = display(14.sp, FontWeight.Medium, Pal.textTertiary))
                    }
                    if (d.precip > 0.1) Text(String.format(Locale.US, "%.1fmm", d.precip), style = body(10.sp, Pal.rain))
                }
                Text("▾", style = body(12.sp, Pal.textGhost), modifier = Modifier.padding(start = 6.dp).rotate(chevron))
            }
            AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ForecastDetails(d)
            }
        }
    }
}

@Composable
private fun TempBar(min: Double, max: Double, lo: Double, hi: Double, modifier: Modifier) {
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    val start = ((min - lo) / span).toFloat()
    val width = ((max - min) / span).toFloat().coerceAtLeast(0.04f)
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Pal.bgRaised)) {
        Row(Modifier.fillMaxHeight().fillMaxWidth()) {
            if (start > 0f) Spacer(Modifier.weight(start))
            Box(
                Modifier.weight(width).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                    .background(Brush.horizontalGradient(listOf(Pal.rain, Pal.accent)))
            )
            val rest = 1f - start - width
            if (rest > 0.001f) Spacer(Modifier.weight(rest))
        }
    }
}

@Composable
private fun ForecastDetails(d: ForecastDay) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            for ((h, w) in listOf("Time" to 1.3f, "Temp" to 0.8f, "Rain mm" to 1f, "Wind m/s" to 1f)) {
                Text(h, style = body(10.sp, Pal.textGhost), modifier = Modifier.weight(w))
            }
        }
        for (h in d.hours) HourRow(h)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Humidity ${d.humidity?.roundToInt() ?: "--"}%", style = body(11.sp, Pal.textTertiary))
            Text("Total rain ${String.format(Locale.US, "%.1f", d.precip)}mm", style = body(11.sp, Pal.textTertiary))
        }
    }
}

@Composable
private fun HourRow(h: ForecastHour) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (h.isNow) Pal.accent.copy(alpha = 0.06f) else androidx.compose.ui.graphics.Color.Transparent)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (if (h.isNow) "Now" else h.time.format(HHMM)) + "  " + Forecast.icon(h.symbol),
            style = body(12.sp, if (h.isNow) Pal.accent else Pal.textSecondary), modifier = Modifier.weight(1.3f),
        )
        Text("${h.temp.roundToInt()}°", style = display(12.sp, FontWeight.Medium), modifier = Modifier.weight(0.8f))
        Text(
            if (h.precip >= 0.1) String.format(Locale.US, "%.1f", h.precip) else "—",
            style = body(12.sp, if (h.precip >= 0.1) Pal.rain else Pal.textGhost), modifier = Modifier.weight(1f),
        )
        Text(String.format(Locale.US, "%.1f", h.wind), style = body(12.sp, Pal.textSecondary), modifier = Modifier.weight(1f))
    }
}
