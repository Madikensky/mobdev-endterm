package kz.sitetracker.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import kz.sitetracker.data.CurrentWeather
import kz.sitetracker.data.DailyForecast
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.WeatherKind
import kz.sitetracker.data.remote.ForecastResponse
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** Latest observed weather for one site; replaced on every successful refresh. */
@Entity(
    tableName = "weather_current",
    foreignKeys = [
        ForeignKey(
            entity = SiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["siteId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class CurrentWeatherEntity(
    @PrimaryKey val siteId: Int,
    /** When this row was downloaded (epoch millis); drives the cache TTL. */
    val fetchedAt: Long,
    /** Coordinates the data was requested for; a mismatch with the site means the cache is stale. */
    val latitude: Double,
    val longitude: Double,
    val observedAt: String,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val precipitation: Double,
    val windSpeed: Double,
    val windGusts: Double,
    val weatherCode: Int,
    val elevation: Double?
)

@Entity(
    tableName = "forecast_days",
    primaryKeys = ["siteId", "epochDay"],
    foreignKeys = [
        ForeignKey(
            entity = SiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["siteId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ForecastDayEntity(
    val siteId: Int,
    val epochDay: Long,
    val weatherCode: Int,
    val temperatureMax: Double,
    val temperatureMin: Double,
    val precipitationSum: Double,
    val windGustsMax: Double
)

/** One-to-many: current weather + its forecast days, joined with the owning site. */
data class CachedConditions(
    @Embedded val current: CurrentWeatherEntity,
    @Relation(parentColumn = "siteId", entityColumn = "siteId")
    val days: List<ForecastDayEntity>,
    @Relation(parentColumn = "siteId", entityColumn = "id")
    val site: SiteEntity
)

/** Lightweight projection used to decide which sites need a refresh. */
data class CacheStamp(
    val siteId: Int,
    val fetchedAt: Long,
    val latitude: Double,
    val longitude: Double
)

fun ForecastResponse.toCurrentEntity(siteId: Int, latitude: Double, longitude: Double, fetchedAt: Long) =
    CurrentWeatherEntity(
        siteId = siteId,
        fetchedAt = fetchedAt,
        latitude = latitude,
        longitude = longitude,
        observedAt = current.time,
        temperature = current.temperature,
        feelsLike = current.apparentTemperature,
        humidity = current.humidity,
        precipitation = current.precipitation,
        windSpeed = current.windSpeed,
        windGusts = current.windGusts,
        weatherCode = current.weatherCode,
        elevation = elevation
    )

fun ForecastResponse.toDayEntities(siteId: Int): List<ForecastDayEntity> =
    daily.time.indices.map { i ->
        ForecastDayEntity(
            siteId = siteId,
            epochDay = LocalDate.parse(daily.time[i]).toEpochDay(),
            weatherCode = daily.weatherCode.getOrElse(i) { -1 },
            temperatureMax = daily.temperatureMax.getOrElse(i) { 0.0 },
            temperatureMin = daily.temperatureMin.getOrElse(i) { 0.0 },
            precipitationSum = daily.precipitationSum.getOrElse(i) { 0.0 },
            windGustsMax = daily.windGustsMax.getOrElse(i) { 0.0 }
        )
    }

fun CachedConditions.toDomain() = SiteConditions(
    site = site.toDomain(),
    current = CurrentWeather(
        time = LocalDateTime.parse(current.observedAt),
        temperature = current.temperature,
        feelsLike = current.feelsLike,
        humidity = current.humidity,
        precipitation = current.precipitation,
        windSpeed = current.windSpeed,
        windGusts = current.windGusts,
        kind = WeatherKind.fromCode(current.weatherCode)
    ),
    forecast = days.sortedBy { it.epochDay }.map {
        DailyForecast(
            date = LocalDate.ofEpochDay(it.epochDay),
            kind = WeatherKind.fromCode(it.weatherCode),
            temperatureMax = it.temperatureMax,
            temperatureMin = it.temperatureMin,
            precipitationSum = it.precipitationSum,
            windGustsMax = it.windGustsMax
        )
    },
    elevation = current.elevation,
    fetchedAt = Instant.ofEpochMilli(current.fetchedAt)
)
