package com.local.batterymonitor.insights

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.local.batterymonitor.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class WeatherFetchResult(
    val tempC: Float? = null,
    val weatherCode: Int = -1,
    val errorMessage: String? = null
)

/**
 * Optional, user-initiated Open-Meteo weather fetcher.
 * - Uses ONLY approximate (coarse) location while the app is open.
 * - Sends ONLY latitude/longitude rounded to ~1 km + current=temperature_2m,weather_code.
 * - Stores NO GPS coordinates on disk.
 */
object WeatherClient {

    fun hasCoarseLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun fetchCurrentWeather(context: Context): WeatherFetchResult = withContext(Dispatchers.IO) {
        if (!hasCoarseLocationPermission(context)) {
            return@withContext WeatherFetchResult(errorMessage = "Location permission denied")
        }

        val loc = getApproximateLocation(context)
            ?: return@withContext WeatherFetchResult(errorMessage = "Location unavailable")

        // Round to 2 decimals (~1.1 km) for privacy — send nothing else
        val lat = String.format(Locale.US, "%.2f", loc.latitude)
        val lon = String.format(Locale.US, "%.2f", loc.longitude)
        val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 7_000
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext WeatherFetchResult(errorMessage = "Weather service error ($code)")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val current = json.optJSONObject("current")
                ?: return@withContext WeatherFetchResult(errorMessage = "Unexpected weather response")
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val wCode = current.optInt("weather_code", -1)
            if (temp.isNaN()) {
                return@withContext WeatherFetchResult(errorMessage = "Temperature unavailable")
            }
            WeatherFetchResult(tempC = temp.toFloat(), weatherCode = wCode)
        } catch (_: Throwable) {
            WeatherFetchResult(errorMessage = "No internet connection")
        } finally {
            conn?.disconnect()
        }
    }

    @Suppress("MissingPermission")
    private fun getApproximateLocation(context: Context): Location? {
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val networkLoc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (networkLoc != null) return@runCatching networkLoc
            val passiveLoc = lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            passiveLoc
        }.getOrNull()
    }

    fun persist(prefs: AppPreferences, result: WeatherFetchResult) {
        if (result.tempC != null) {
            prefs.weatherTempC = result.tempC
            prefs.weatherCode = result.weatherCode
            prefs.weatherUpdatedMs = System.currentTimeMillis()
        }
    }

    fun loadCached(prefs: AppPreferences): WeatherState {
        return WeatherState(
            enabled = prefs.weatherEnabled,
            outdoorTempC = prefs.weatherTempC,
            weatherCode = prefs.weatherCode,
            updatedMs = prefs.weatherUpdatedMs
        )
    }

    fun weatherSymbol(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2, 3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Rain"
        71, 73, 75, 85, 86 -> "Snow"
        95, 96, 99 -> "Storm"
        else -> "Outside"
    }
}
