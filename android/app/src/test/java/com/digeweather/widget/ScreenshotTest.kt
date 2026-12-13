package com.digeweather.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.digeweather.widget.ui.CarActions
import com.digeweather.widget.ui.CarScreen
import com.digeweather.widget.ui.DigeTheme
import com.digeweather.widget.ui.Pal
import com.digeweather.widget.ui.WeatherScreen
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test

/** Renders the app's screens with real sample data, to check the layout without a phone. */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 5600, density = Density.XXHIGH, softButtons = false),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 100.0,
        useDeviceResolution = true,
    )

    private fun res(name: String) = JSONObject(javaClass.classLoader!!.getResource(name).readText())

    private val state = UiState(
        station = StationData.parse(res("weather.json")),
        forecast = Forecast.parse(res("forecast.json")),
        car = CarData.parse(res("car.json")),
        preheatLast = JSONObject("""{"date":"2026-12-11","time":"05:45","result":"sent","overnightLow":-2.3,"battery":92,"attempts":1}"""),
        settingsSaved = PreheatSettings(true, 5.0),
        editEnabled = true, editFrost = 5.0, hasToken = true,
    )

    private val noActions = object : CarActions {
        override fun setEnabled(on: Boolean) {}
        override fun stepFrost(delta: Double) {}
        override fun saveSettings() {}
        override fun saveToken(token: String) {}
    }

    @Test fun weather() = paparazzi.snapshot {
        DigeTheme { Box(Modifier.fillMaxSize().background(Pal.bgBase)) { WeatherScreen(state, PaddingValues()) } }
    }

    @Test fun weekWithTouch() = paparazzi.snapshot {
        DigeTheme { Box(Modifier.fillMaxSize().background(Pal.bgBase)) { WeatherScreen(state, PaddingValues(), previewTouch = 0.55f, previewRange = "7D") } }
    }

    @Test fun car() = paparazzi.snapshot {
        DigeTheme { Box(Modifier.fillMaxSize().background(Pal.bgBase)) { CarScreen(state, noActions, PaddingValues()) } }
    }
}
