package com.example.widgets

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.WidgetItemConfig
import com.example.core.model.WidgetType
import com.example.core.theme.LockFlowTokens

@Composable
fun WidgetsRow(
    widgets: List<WidgetItemConfig>,
    snapshot: WidgetLiveSnapshot,
    nowPlayingTitle: String?,
    isEditMode: Boolean,
    tintColor: Color = Color.White,
    onEditWidgetsClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (widgets.isEmpty() && !isEditMode) return

    Row(
        modifier = modifier
            .then(
                if (isEditMode) {
                    Modifier
                        .border(1.dp, LockFlowTokens.EditOutline, RoundedCornerShape(18.dp))
                        .clickable { onEditWidgetsClick() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                } else {
                    Modifier
                }
            )
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (widgets.isEmpty() && isEditMode) {
            Text(
                text = "+ Add widgets",
                style = MaterialTheme.typography.labelMedium,
                color = tintColor.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        widgets.forEach { item ->
            val (icon, label) = resolveWidgetVisual(item, snapshot, nowPlayingTitle)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = item.type.displayName,
                    tint = tintColor.copy(alpha = 0.92f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = tintColor.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun resolveWidgetVisual(
    item: WidgetItemConfig,
    snapshot: WidgetLiveSnapshot,
    nowPlayingTitle: String?
): Pair<ImageVector, String> {
    return when (item.type) {
        WidgetType.WEATHER -> {
            val weather = snapshot.weather
            if (weather != null) {
                val icon = when (weather.iconType) {
                    WeatherIconType.SUNNY -> Icons.Rounded.WbSunny
                    WeatherIconType.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
                    WeatherIconType.CLOUDY -> Icons.Rounded.Cloud
                    WeatherIconType.RAIN -> Icons.Rounded.WaterDrop
                    WeatherIconType.SNOW -> Icons.Rounded.AcUnit
                    WeatherIconType.STORM -> Icons.Rounded.Thunderstorm
                }
                icon to "${weather.temperatureC}°"
            } else {
                Icons.Rounded.WbSunny to "Weather"
            }
        }
        WidgetType.BATTERY -> {
            val icon = if (snapshot.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd
            icon to "${snapshot.batteryPercent}%"
        }
        WidgetType.NEXT_ALARM -> {
            Icons.Rounded.Alarm to (snapshot.nextAlarmLabel ?: "No alarm")
        }
        WidgetType.CALENDAR -> {
            Icons.Rounded.CalendarToday to (snapshot.nextCalendarEvent ?: "No events")
        }
        WidgetType.NOW_PLAYING -> {
            Icons.Rounded.MusicNote to (nowPlayingTitle?.take(18) ?: "Idle")
        }
        WidgetType.CUSTOM_TEXT -> {
            Icons.Rounded.EditNote to item.customText.ifBlank { "Note" }
        }
    }
}
