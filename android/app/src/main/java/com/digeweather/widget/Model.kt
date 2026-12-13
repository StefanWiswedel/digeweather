package com.digeweather.widget

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

// ---------- Station (weather.json) ----------

/** One raw station reading. Times are epoch millis; values null when missing. */
data class Reading(
    val time: Long,
    val temp: Float?,
    val humidity: Float?,
    val wind: Float?,
    val gust: Float?,
    val windDir: Float?,
    val rain: Float?,
    val batteryLow: Boolean,
)

/**
 * Hourly aggregate. The server writes the entry labelled HH just after HH:00 from the
 * previous ~60 readings, so it describes the hour *before* its label; [start] is that
 * hour's start.
 */
data class HourAgg(
    val start: Long,
    val tempAvg: Float?, val tempMin: Float?, val tempMax: Float?,
    val windAvg: Float?, val windMax: Float?, val gustMax: Float?,
    val rain: Float?,
    val humidityAvg: Float?,
)

data class StationData(
    val current: Reading?,
    val history: List<Reading>,
    val hourly: List<HourAgg>,
    val summary: Snapshot,
) {
    /** Rain in the last hour from the cumulative gauge (same as the web dashboard). */
    fun rainLastHour(): Float {
        val r = history.mapNotNull { it.rain?.takeIf { v -> v >= 0 } }
        return if (r.size < 2) 0f else maxOf(0f, r.last() - r.first())
    }

    companion object {
        fun parse(j: JSONObject): StationData {
            val history = mutableListOf<Reading>()
            j.optJSONArray("history")?.let { a ->
                for (i in 0 until a.length()) parseReading(a.getJSONObject(i))?.let(history::add)
            }
            val hourly = mutableListOf<HourAgg>()
            j.optJSONArray("hourly")?.let { a ->
                for (i in 0 until a.length()) {
                    val h = a.getJSONObject(i)
                    val label = parseTs(h.optString("hour")) ?: continue
                    hourly += HourAgg(
                        start = label.minusHours(1).toEpochMs(),
                        tempAvg = h.f("tempAvg"), tempMin = h.f("tempMin"), tempMax = h.f("tempMax"),
                        windAvg = h.f("windAvg"), windMax = h.f("windMax"), gustMax = h.f("gustMax"),
                        rain = h.f("rainDelta")?.let { maxOf(0f, it) },
                        humidityAvg = h.f("humidityAvg"),
                    )
                }
            }
            return StationData(
                current = j.optJSONObject("current")?.let { parseReading(it) },
                history = history.sortedBy { it.time },
                hourly = hourly.sortedBy { it.start },
                summary = Weather.compute(j),
            )
        }

        private fun parseReading(o: JSONObject): Reading? {
            val t = parseTs(o.optString("timestamp")) ?: return null
            return Reading(
                time = t.toEpochMs(),
                temp = o.f("temperature"), humidity = o.f("humidity"),
                wind = o.f("windSpeed"), gust = o.f("windGust"), windDir = o.f("windDirection"),
                rain = o.f("rain"),
                batteryLow = o.optString("battery") == "LOW",
            )
        }
    }
}

fun LocalDateTime.toEpochMs(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun JSONObject.f(k: String): Float? =
    if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }?.toFloat()

// ---------- Forecast (MET Norway locationforecast/compact) ----------

data class ForecastHour(
    val time: LocalDateTime,
    val temp: Double,
    val symbol: String,
    val precip: Double,
    val wind: Double,
    val isNow: Boolean,
)

data class ForecastDay(
    val date: LocalDate,
    val min: Double,
    val max: Double,
    val precip: Double,
    val symbol: String,
    val humidity: Double?,
    val hours: List<ForecastHour>,
)

object Forecast {
    fun parse(j: JSONObject, now: LocalDateTime = LocalDateTime.now()): List<ForecastDay> {
        val series = j.optJSONObject("properties")?.optJSONArray("timeseries") ?: return emptyList()
        val zone = ZoneId.systemDefault()
        val today = now.toLocalDate()

        class Acc {
            var min = Double.MAX_VALUE
            var max = -Double.MAX_VALUE
            var precip = 0.0
            var noonDist = Int.MAX_VALUE
            var symbol = "cloudy"
            var humidity: Double? = null
            val hours = mutableListOf<ForecastHour>()
        }
        val days = linkedMapOf<LocalDate, Acc>()

        for (i in 0 until series.length()) {
            val e = series.getJSONObject(i)
            val time = try {
                LocalDateTime.ofInstant(Instant.parse(e.getString("time")), zone)
            } catch (ex: Exception) { continue }
            val date = time.toLocalDate()
            if (date.isBefore(today)) continue
            val data = e.getJSONObject("data")
            val d = data.getJSONObject("instant").getJSONObject("details")
            val n1 = data.optJSONObject("next_1_hours")
            val n6 = data.optJSONObject("next_6_hours")
            val n12 = data.optJSONObject("next_12_hours")
            val temp = d.optDouble("air_temperature")
            if (temp.isNaN()) continue
            val acc = days.getOrPut(date) { Acc() }
            acc.min = minOf(acc.min, temp)
            acc.max = maxOf(acc.max, temp)

            // Hourly steps for the first ~2 days carry next_1_hours; later steps are
            // 6-hourly and only carry next_6_hours. Count each period once.
            val p1 = n1?.optJSONObject("details")?.optDouble("precipitation_amount")?.takeIf { !it.isNaN() }
            val p6 = n6?.optJSONObject("details")?.optDouble("precipitation_amount")?.takeIf { !it.isNaN() }
            acc.precip += p1 ?: p6 ?: 0.0

            val sym = (n1 ?: n6 ?: n12)?.optJSONObject("summary")?.optString("symbol_code") ?: "cloudy"
            val hour = time.hour
            val dist = kotlin.math.abs(hour - 12)
            if (dist < acc.noonDist) {
                acc.noonDist = dist
                acc.symbol = (n6 ?: n12 ?: n1)?.optJSONObject("summary")?.optString("symbol_code") ?: sym
                acc.humidity = d.optDouble("relative_humidity").takeIf { !it.isNaN() }
            }
            val isNow = date == today && hour == now.hour
            val upcoming = !time.isBefore(now.withMinute(0).withSecond(0).withNano(0))
            if (upcoming && (hour % 3 == 0 || isNow || (date == today && n1 == null))) {
                acc.hours += ForecastHour(time, temp, sym, p1 ?: p6 ?: 0.0, d.optDouble("wind_speed", 0.0), isNow)
            }
        }
        return days.entries.take(10).map { (date, a) ->
            ForecastDay(date, a.min, a.max, a.precip, a.symbol, a.humidity, a.hours)
        }
    }

    private val icons = mapOf(
        "clearsky" to "☀", "fair" to "🌤", "partlycloudy" to "⛅", "cloudy" to "☁",
        "rain" to "🌧", "lightrain" to "🌦", "heavyrain" to "🌧",
        "rainshowers" to "🌦", "lightrainshowers" to "🌦", "heavyrainshowers" to "🌧",
        "sleet" to "🌨", "lightsleet" to "🌨", "heavysleet" to "🌨", "sleetshowers" to "🌨",
        "snow" to "❄", "lightsnow" to "❄", "heavysnow" to "❄", "snowshowers" to "🌨",
        "fog" to "🌫",
    )

    /** Same emoji set as the web dashboard; anything with thunder gets the storm icon. */
    fun icon(symbol: String): String {
        val base = symbol.replace(Regex("_(day|night|polartwilight)"), "")
        if (base.contains("thunder")) return "⛈"
        return icons[base] ?: icons[base.removePrefix("light").removePrefix("heavy")] ?: "◯"
    }
}

// ---------- Car (car.json) ----------

data class CarData(
    val reported: Instant?,
    val level: Int?,
    val rangeKm: Int?,
    val plugged: Boolean,
    val charging: Boolean,
    val minutesToFull: Int?,
    val climateOn: Boolean?,
    val insideTemp: Double?,
    val outsideTemp: Double?,
    val climateMinBattery: Double?,
    val tyresBar: List<Double?>?, // FL, FR, RL, RR
) {
    companion object {
        fun parse(j: JSONObject): CarData {
            fun int(o: JSONObject, k: String) = if (!o.has(k) || o.isNull(k)) null else o.optInt(k)
            fun dbl(o: JSONObject, k: String) =
                if (!o.has(k) || o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
            val c = j.optJSONObject("climate")
            val t = j.optJSONObject("tyres")
            val tyres = t?.let { o -> listOf("fl", "fr", "rl", "rr").map { k -> dbl(o, k)?.takeIf { it > 0 }?.div(1000) } }
            return CarData(
                reported = try { Instant.parse(j.optString("timestamp")) } catch (e: Exception) { null },
                level = int(j, "batteryLevel"),
                rangeKm = int(j, "range"),
                plugged = j.optBoolean("plugged"),
                charging = j.optBoolean("charging"),
                minutesToFull = int(j, "chargingRemainingMinutes"),
                climateOn = c?.let { o -> if (o.isNull("status")) null else o.optString("status") == "on" },
                insideTemp = c?.let { dbl(it, "insideTemp") },
                outsideTemp = c?.let { dbl(it, "outsideTemp") },
                climateMinBattery = c?.let { dbl(it, "minBattery") },
                tyresBar = tyres?.takeIf { l -> l.any { it != null } },
            )
        }
    }
}
