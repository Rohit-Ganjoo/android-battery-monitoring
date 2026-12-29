package com.local.batterymonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.batterymonitor.data.AppPreferences
import com.local.batterymonitor.insights.InsightsRepository
import com.local.batterymonitor.insights.InsightsUiState
import com.local.batterymonitor.insights.WeatherClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class InsightsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = AppPreferences(appContext)
    private val repo = InsightsRepository(appContext)

    private val _uiState = MutableStateFlow(InsightsUiState(weather = WeatherClient.loadCached(prefs)))
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh(forecastHoursAhead: Int = _uiState.value.selectedForecastHoursAhead) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.computeInsights(forecastHoursAhead = forecastHoursAhead)
            val currentWeather = _uiState.value.weather
            _uiState.value = result.copy(
                weather = if (currentWeather.isLoading) currentWeather else WeatherClient.loadCached(prefs)
                    .copy(errorMessage = currentWeather.errorMessage)
            )
            if (prefs.weatherEnabled && WeatherClient.hasCoarseLocationPermission(appContext)) {
                val ageMs = System.currentTimeMillis() - prefs.weatherUpdatedMs
                if (ageMs >= WEATHER_REFRESH_MS || prefs.weatherTempC == null) {
                    fetchWeatherInternal()
                }
            }
        }
    }

    fun selectForecastHoursAhead(hours: Int) {
        refresh(forecastHoursAhead = hours.coerceIn(1, 24))
    }

    fun enableWeatherAndFetch() {
        prefs.weatherEnabled = true
        _uiState.value = _uiState.value.copy(
            weather = _uiState.value.weather.copy(enabled = true, isLoading = true, errorMessage = null)
        )
        viewModelScope.launch(Dispatchers.IO) {
            fetchWeatherInternal()
        }
    }

    fun onLocationPermissionDenied() {
        prefs.weatherEnabled = false
        _uiState.value = _uiState.value.copy(
            weather = _uiState.value.weather.copy(
                enabled = false,
                isLoading = false,
                errorMessage = "Location permission denied"
            )
        )
    }

    fun disableWeather() {
        prefs.weatherEnabled = false
        _uiState.value = _uiState.value.copy(
            weather = WeatherClient.loadCached(prefs).copy(enabled = false, isLoading = false, errorMessage = null)
        )
    }

    fun deleteSavedWeather() {
        prefs.clearSavedWeather()
        _uiState.value = _uiState.value.copy(
            weather = WeatherClient.loadCached(prefs).copy(errorMessage = null)
        )
    }

    fun refreshWeather() {
        if (!prefs.weatherEnabled) return
        viewModelScope.launch(Dispatchers.IO) {
            fetchWeatherInternal()
        }
    }

    private suspend fun fetchWeatherInternal() {
        _uiState.value = _uiState.value.copy(
            weather = _uiState.value.weather.copy(isLoading = true, errorMessage = null)
        )
        val res = WeatherClient.fetchCurrentWeather(appContext)
        if (res.tempC != null) {
            WeatherClient.persist(prefs, res)
            _uiState.value = _uiState.value.copy(
                weather = WeatherClient.loadCached(prefs).copy(isLoading = false, errorMessage = null)
            )
        } else {
            _uiState.value = _uiState.value.copy(
                weather = WeatherClient.loadCached(prefs).copy(
                    isLoading = false,
                    errorMessage = res.errorMessage ?: "Weather unavailable"
                )
            )
        }
    }

    companion object {
        private const val WEATHER_REFRESH_MS = 30L * 60L * 1_000L
    }
}
