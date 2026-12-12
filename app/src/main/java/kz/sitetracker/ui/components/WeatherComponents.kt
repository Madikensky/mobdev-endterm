package kz.sitetracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.sitetracker.data.DailyForecast
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.data.WorkSafety
import kz.sitetracker.ui.formatDay
import kz.sitetracker.ui.formatPrecip
import kz.sitetracker.ui.formatTemp
import kz.sitetracker.ui.formatTime
import kz.sitetracker.ui.formatWind
import kz.sitetracker.ui.theme.Good
import kz.sitetracker.ui.theme.Warning

@Composable
fun safetyColor(safety: WorkSafety): Color = when (safety) {
    WorkSafety.SAFE -> Good
    WorkSafety.CAUTION -> Warning
    WorkSafety.UNSAFE -> MaterialTheme.colorScheme.error
}

@Composable
fun SafetyChip(safety: WorkSafety, modifier: Modifier = Modifier) =
    Pill(safety.title, safetyColor(safety), modifier)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteConditionCard(
    conditions: SiteConditions,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val site = conditions.site
    val now = conditions.current
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(now.kind.emoji, fontSize = 32.sp)
                Text(
                    formatTemp(now.temperature),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(site.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    site.locationText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${now.kind.title} · wind ${formatWind(now.windSpeed)}, gusts ${formatWind(now.windGusts)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafetyChip(now.safety)
                    Pill(site.status.title, siteStatusColor(site.status))
                }
            }
        }
    }
}

@Composable
fun CurrentConditionsCard(conditions: SiteConditions, modifier: Modifier = Modifier) {
    val now = conditions.current
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(now.kind.emoji, fontSize = 44.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        formatTemp(now.temperature),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${now.kind.title}, feels like ${formatTemp(now.feelsLike)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            SafetyChip(now.safety)
            InfoRow("Wind", formatWind(now.windSpeed))
            InfoRow("Gusts", formatWind(now.windGusts))
            InfoRow("Humidity", "${now.humidity}%")
            InfoRow("Precipitation", formatPrecip(now.precipitation))
            conditions.elevation?.let { InfoRow("Elevation", "${it.toInt()} m") }
            Text(
                "Updated at ${formatTime(now.time)} (local time of the site)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun DayForecastCard(day: DailyForecast, modifier: Modifier = Modifier) {
    val color = safetyColor(day.safety)
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(formatDay(day.date), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(day.kind.emoji, fontSize = 30.sp)
            Text(day.kind.title, style = MaterialTheme.typography.bodySmall)
            Text(
                "${formatTemp(day.temperatureMax)} / ${formatTemp(day.temperatureMin)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Gusts ${formatWind(day.windGustsMax)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Precip. ${formatPrecip(day.precipitationSum)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Pill(day.safety.name.lowercase().replaceFirstChar { it.uppercase() }, color)
        }
    }
}
