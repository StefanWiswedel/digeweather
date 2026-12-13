package com.digeweather.widget

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Single place that downloads the repo's data files. Used by the app, the widgets
 * and the background worker, so a refresh anywhere updates the widgets, the low
 * battery reminder and the pre-heat notification too.
 */
object Repo {
    data class Result(val weather: JSONObject?, val car: JSONObject?, val preheat: JSONObject?)

    fun fetchAll(ctx: Context): Result {
        val weather = try {
            fetchJson("weather.json").also {
                Cache.save(ctx, Weather.compute(it))
                writeFile(ctx, "weather.json", it.toString())
            }
        } catch (e: Exception) {
            null
        }
        val car = try {
            fetchJson("car.json").also {
                Cache.saveCarJson(ctx, it)
                LowBattery.check(ctx, CarStatus.parse(it))
            }
        } catch (e: Exception) {
            null // keep last known value
        }
        val preheat = try {
            fetchJson("preheat.json").also {
                ctx.getSharedPreferences("preheat", Context.MODE_PRIVATE).edit()
                    .putString("last", it.toString()).apply()
                PreheatNotify.check(ctx, it)
            }
        } catch (e: Exception) {
            null // no pre-heat has happened yet
        }
        BaseWidget.drawAll(ctx)
        return Result(weather, car, preheat)
    }

    /** Last downloaded weather.json, so the app has something to show straight away. */
    fun cachedWeather(ctx: Context): JSONObject? = readFile(ctx, "weather.json")?.let {
        try { JSONObject(it) } catch (e: Exception) { null }
    }

    fun cachedPreheat(ctx: Context): JSONObject? =
        ctx.getSharedPreferences("preheat", Context.MODE_PRIVATE).getString("last", null)
            ?.let { try { JSONObject(it) } catch (e: Exception) { null } }

    // ---- MET Norway forecast (fetched at most every 30 min, as their terms ask) ----

    private const val FORECAST_URL =
        "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=55.6761&lon=12.5683"
    private const val FORECAST_MAX_AGE_MS = 30 * 60_000L

    fun forecast(ctx: Context, force: Boolean = false): JSONObject? {
        val file = File(ctx.filesDir, "forecast.json")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < FORECAST_MAX_AGE_MS
        if (fresh && !force) return readFile(ctx, "forecast.json")?.let { JSONObject(it) }
        return try {
            val conn = URL(FORECAST_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "DigeweatherApp/1.0 github.com/StefanWiswedel/digeweather")
            try {
                if (conn.responseCode != 200) throw RuntimeException("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                writeFile(ctx, "forecast.json", body)
                JSONObject(body)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            readFile(ctx, "forecast.json")?.let { try { JSONObject(it) } catch (e2: Exception) { null } }
        }
    }

    private fun writeFile(ctx: Context, name: String, text: String) {
        try { File(ctx.filesDir, name).writeText(text) } catch (e: Exception) { }
    }

    private fun readFile(ctx: Context, name: String): String? = try {
        File(ctx.filesDir, name).takeIf { it.exists() }?.readText()
    } catch (e: Exception) {
        null
    }
}
