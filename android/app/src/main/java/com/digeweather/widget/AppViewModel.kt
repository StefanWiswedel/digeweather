package com.digeweather.widget

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UiState(
    val station: StationData? = null,
    val forecast: List<ForecastDay>? = null,
    val forecastFailed: Boolean = false,
    val car: CarData? = null,
    val preheatLast: JSONObject? = null,
    val refreshing: Boolean = false,
    val offline: Boolean = false,
    val lastRefresh: Long = 0,
    // Morning pre-heat settings: what's saved on GitHub, and what's being edited.
    val settingsSaved: PreheatSettings? = null,
    val editEnabled: Boolean = true,
    val editFrost: Double = 5.0,
    val hasToken: Boolean = false,
    val saving: Boolean = false,
    val saveMessage: String? = null,
) {
    val settingsDirty: Boolean
        get() = settingsSaved != null && (settingsSaved.enabled != editEnabled || settingsSaved.frostTemp != editFrost)
}

class AppViewModel(app: Application) : AndroidViewModel(app), com.digeweather.widget.ui.CarActions {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        // Show the last known data immediately, then refresh.
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                Triple(
                    Repo.cachedWeather(ctx)?.let { safe { StationData.parse(it) } },
                    Cache.loadCarJson(ctx)?.let { safe { CarData.parse(it) } },
                    Repo.cachedPreheat(ctx),
                )
            }
            _state.update {
                it.copy(
                    station = it.station ?: cached.first,
                    car = it.car ?: cached.second,
                    preheatLast = it.preheatLast ?: cached.third,
                    hasToken = PreheatSettings.token(ctx).isNotBlank(),
                )
            }
        }
    }

    fun refresh(forceForecast: Boolean = false) {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { Repo.fetchAll(ctx) }
            val fc = withContext(Dispatchers.IO) { Repo.forecast(ctx, forceForecast) }
            val settings = withContext(Dispatchers.IO) { safe { PreheatSettings.fetch() } }
            _state.update { s ->
                val station = r.weather?.let { safe { StationData.parse(it) } } ?: s.station
                val days = fc?.let { safe { Forecast.parse(it) } }
                var next = s.copy(
                    station = station,
                    forecast = days ?: s.forecast,
                    forecastFailed = days == null && s.forecast == null,
                    car = r.car?.let { safe { CarData.parse(it) } } ?: s.car,
                    preheatLast = r.preheat ?: s.preheatLast,
                    refreshing = false,
                    offline = r.weather == null,
                    lastRefresh = System.currentTimeMillis(),
                )
                // Only take the saved settings into the editor when nothing is being edited.
                if (settings != null && !s.settingsDirty) {
                    next = next.copy(settingsSaved = settings, editEnabled = settings.enabled, editFrost = settings.frostTemp)
                } else if (settings != null) {
                    next = next.copy(settingsSaved = settings)
                }
                next
            }
        }
    }

    override fun setEnabled(on: Boolean) {
        _state.update { it.copy(editEnabled = on, saveMessage = null) }
    }


    override fun stepFrost(delta: Double) {
        _state.update { it.copy(editFrost = (it.editFrost + delta).coerceIn(-5.0, 10.0), saveMessage = null) }
    }

    override fun saveToken(token: String) {
        PreheatSettings.saveToken(ctx, token)
        _state.update { it.copy(hasToken = token.isNotBlank(), saveMessage = if (token.isBlank()) null else "GitHub key saved on this phone.") }
    }

    override fun saveSettings() {
        val s = _state.value
        if (s.saving) return
        val wanted = PreheatSettings(s.editEnabled, s.editFrost)
        _state.update { it.copy(saving = true, saveMessage = "Saving…") }
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    PreheatSettings.save(PreheatSettings.token(ctx), wanted)
                    null
                } catch (e: Exception) {
                    e.message ?: "Could not save."
                }
            }
            _state.update {
                if (msg == null) it.copy(saving = false, settingsSaved = wanted, saveMessage = "Saved.")
                else it.copy(saving = false, saveMessage = msg)
            }
        }
    }

    private inline fun <T> safe(block: () -> T): T? = try { block() } catch (e: Exception) { null }
}
