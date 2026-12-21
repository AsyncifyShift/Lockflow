package com.example.widgets

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WidgetLiveSnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val nextAlarmLabel: String? = null,
    val nextCalendarEvent: String? = null,
    val weather: WeatherSnapshot? = null
) {
    val weatherSummaryLine: String?
        get() = weather?.let { "${it.temperatureC}° ${it.label}" }
}

class WidgetDataProvider(
    private val context: Context,
    private val weatherRepository: WeatherRepository
) {

    suspend fun loadSnapshot(refreshWeather: Boolean = false): WidgetLiveSnapshot {
        val battery = readBatteryState()
        val alarm = readNextAlarm()
        val event = readNextCalendarEvent()
        val weather = weatherRepository.fetchWeatherIfNeeded(force = refreshWeather)
        return WidgetLiveSnapshot(
            batteryPercent = battery.first,
            isCharging = battery.second,
            nextAlarmLabel = alarm,
            nextCalendarEvent = event,
            weather = weather
        )
    }

    private fun readBatteryState(): Pair<Int, Boolean> {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    private fun readNextAlarm(): String? {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val next = am.nextAlarmClock ?: return null
        val fmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        return fmt.format(Date(next.triggerTime))
    }

    private suspend fun readNextCalendarEvent(): String? = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext null

        val now = System.currentTimeMillis()
        val end = now + 24 * 60 * 60 * 1000L
        runCatching {
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN
            )
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(now.toString())
                .appendPath(end.toString())
                .build()
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val title = cursor.getString(0) ?: return@use null
                    val begin = cursor.getLong(1)
                    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(begin))
                    "$time $title"
                } else null
            }
        }.getOrNull()
    }
}
