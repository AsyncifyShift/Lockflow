package com.example.widgets

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
    @Json(name = "current") val current: OpenMeteoCurrent? = null
)

@JsonClass(generateAdapter = true)
data class OpenMeteoCurrent(
    @Json(name = "temperature_2m") val temperature2m: Double? = null,
    @Json(name = "weather_code") val weatherCode: Int? = null
)

interface OpenMeteoService {
    @GET("v1/forecast")
    suspend fun getCurrentWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,weather_code"
    ): OpenMeteoResponse
}

data class WeatherSnapshot(
    val temperatureC: Int,
    val label: String,
    val iconType: WeatherIconType,
    val isLive: Boolean
)

enum class WeatherIconType {
    SUNNY,
    PARTLY_CLOUDY,
    CLOUDY,
    RAIN,
    SNOW,
    STORM
}

/**
 * Fetches live local weather from Open-Meteo (zero API key required).
 * Uses ACCESS_COARSE_LOCATION when granted; otherwise returns null gracefully.
 */
class WeatherRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val service: OpenMeteoService = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoService::class.java)

    private var cachedSnapshot: WeatherSnapshot? = null
    private var lastFetchTimeMs: Long = 0L

    @SuppressLint("MissingPermission")
    suspend fun fetchWeatherIfNeeded(force: Boolean = false): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && cachedSnapshot != null && (now - lastFetchTimeMs) < 15 * 60 * 1000L) {
            return@withContext cachedSnapshot
        }

        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCoarse) return@withContext cachedSnapshot

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull() ?: return@withContext cachedSnapshot

        runCatching {
            val response = service.getCurrentWeather(loc.latitude, loc.longitude)
            val temp = response.current?.temperature2m?.toInt() ?: return@runCatching null
            val code = response.current.weatherCode ?: 0
            val (label, icon) = mapWeatherCode(code)
            WeatherSnapshot(
                temperatureC = temp,
                label = label,
                iconType = icon,
                isLive = true
            ).also {
                cachedSnapshot = it
                lastFetchTimeMs = now
            }
        }.getOrNull() ?: cachedSnapshot
    }

    private fun mapWeatherCode(code: Int): Pair<String, WeatherIconType> = when (code) {
        0 -> "Clear" to WeatherIconType.SUNNY
        1, 2 -> "Partly cloudy" to WeatherIconType.PARTLY_CLOUDY
        3, 45, 48 -> "Cloudy" to WeatherIconType.CLOUDY
        in 51..67, in 80..82 -> "Rain" to WeatherIconType.RAIN
        in 71..77, in 85..86 -> "Snow" to WeatherIconType.SNOW
        in 95..99 -> "Storm" to WeatherIconType.STORM
        else -> "Clear" to WeatherIconType.SUNNY
    }
}
