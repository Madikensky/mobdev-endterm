package kz.sitetracker.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ForecastResponse(
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val elevation: Double? = null,
    @SerialName("current_units") val currentUnits: CurrentUnitsDto? = null,
    val current: CurrentWeatherDto,
    val daily: DailyForecastDto
)

@Serializable
data class CurrentUnitsDto(
    @SerialName("temperature_2m") val temperature: String = "°C",
    @SerialName("wind_speed_10m") val windSpeed: String = "m/s"
)

@Serializable
data class CurrentWeatherDto(
    val time: String,
    @SerialName("temperature_2m") val temperature: Double,
    @SerialName("apparent_temperature") val apparentTemperature: Double,
    @SerialName("relative_humidity_2m") val humidity: Int,
    val precipitation: Double,
    @SerialName("weather_code") val weatherCode: Int,
    @SerialName("wind_speed_10m") val windSpeed: Double,
    @SerialName("wind_gusts_10m") val windGusts: Double
)

@Serializable
data class DailyForecastDto(
    val time: List<String>,
    @SerialName("weather_code") val weatherCode: List<Int>,
    @SerialName("temperature_2m_max") val temperatureMax: List<Double>,
    @SerialName("temperature_2m_min") val temperatureMin: List<Double>,
    @SerialName("precipitation_sum") val precipitationSum: List<Double>,
    @SerialName("wind_gusts_10m_max") val windGustsMax: List<Double>
)

@Serializable
data class ApiErrorDto(
    val error: Boolean = true,
    val reason: String = ""
)
