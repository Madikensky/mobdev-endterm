package kz.sitetracker.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

enum class SiteStatus(val title: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    COMPLETED("Completed");

    companion object {
        fun parse(value: String?): SiteStatus = entries.firstOrNull { it.name == value } ?: ACTIVE
    }
}

enum class Severity(val title: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun parse(value: String?): Severity = entries.firstOrNull { it.name == value } ?: LOW
    }
}

enum class IssueStatus(val title: String) {
    OPEN("Open"),
    IN_PROGRESS("In progress"),
    RESOLVED("Resolved");

    companion object {
        fun parse(value: String?): IssueStatus = entries.firstOrNull { it.name == value } ?: OPEN
    }
}

enum class Role {
    USER,
    ADMIN;

    companion object {
        fun parse(value: String?): Role = entries.firstOrNull { it.name == value } ?: USER
    }
}

data class User(
    val id: Int,
    val email: String,
    val name: String,
    val role: Role,
    val createdAt: Instant
)

/** Who is using the app: a guest (read-only) or a signed-in user. */
sealed interface Session {
    data object Guest : Session
    data class Authenticated(val user: User) : Session
}

val Session?.user: User? get() = (this as? Session.Authenticated)?.user

data class Site(
    val id: Int,
    val name: String,
    val address: String?,
    val city: String?,
    val latitude: Double?,
    val longitude: Double?,
    val status: SiteStatus,
    val ownerId: Int,
    val ownerName: String,
    val issueCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    val hasCoordinates: Boolean get() = latitude != null && longitude != null

    /** Weather can be loaded when we know the coordinates or at least the city to look them up from. */
    val hasLocation: Boolean get() = hasCoordinates || !city.isNullOrBlank()

    val place: String
        get() = listOfNotNull(address, city).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
}

data class Issue(
    val id: Int,
    val title: String,
    val description: String?,
    val severity: Severity,
    val status: IssueStatus,
    val siteId: Int,
    val siteName: String,
    val siteOwnerId: Int,
    val authorId: Int,
    val authorName: String,
    val createdAt: Instant,
    val updatedAt: Instant
)

/** An issue written while offline (or while the server was down); it is sent by the sync as soon as possible. */
data class PendingIssue(
    val localId: Long,
    val siteId: Int,
    val title: String,
    val description: String?,
    val severity: Severity,
    val createdAt: Instant,
    /** Set when the server refused it (e.g. the site was deleted); the user can retry or discard. */
    val error: String?
)

/** What the issue list of a site shows: confirmed issues and the user's not-yet-sent ones. */
sealed interface IssueItem {
    data class Synced(val issue: Issue) : IssueItem
    data class Queued(val pending: PendingIssue) : IssueItem
}

fun User?.canManage(site: Site): Boolean = this != null && (role == Role.ADMIN || site.ownerId == id)

fun User?.canManage(issue: Issue): Boolean =
    this != null && (role == Role.ADMIN || issue.authorId == id || issue.siteOwnerId == id)

/** Dashboard numbers, computed from the local cache so they also work offline. */
data class DashboardStats(
    val sitesByStatus: Map<SiteStatus, Int>,
    val openIssues: Int
) {
    val totalSites: Int get() = sitesByStatus.values.sum()
}

fun computeStats(user: User, sites: List<Site>, issues: List<Issue>) = DashboardStats(
    sitesByStatus = SiteStatus.entries.associateWith { status ->
        sites.count { it.ownerId == user.id && it.status == status }
    },
    openIssues = issues.count { it.siteOwnerId == user.id && it.status != IssueStatus.RESOLVED }
)

enum class WeatherKind(val title: String, val emoji: String) {
    CLEAR("Clear", "☀️"),
    PARTLY_CLOUDY("Partly cloudy", "⛅"),
    OVERCAST("Overcast", "☁️"),
    FOG("Fog", "🌫️"),
    DRIZZLE("Drizzle", "🌦️"),
    FREEZING_RAIN("Freezing rain", "🧊"),
    RAIN("Rain", "🌧️"),
    SNOW("Snow", "🌨️"),
    THUNDERSTORM("Thunderstorm", "⛈️"),
    UNKNOWN("Unknown", "❔");

    companion object {
        fun fromCode(code: Int): WeatherKind = when (code) {
            0 -> CLEAR
            1, 2 -> PARTLY_CLOUDY
            3 -> OVERCAST
            45, 48 -> FOG
            51, 53, 55 -> DRIZZLE
            56, 57, 66, 67 -> FREEZING_RAIN
            61, 63, 65, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> THUNDERSTORM
            else -> UNKNOWN
        }
    }
}

enum class WorkSafety(val title: String) {
    SAFE("Safe to work"),
    CAUTION("Work with caution"),
    UNSAFE("Unsafe – postpone");

    companion object {
        const val UNSAFE_GUSTS = 15.0
        const val CAUTION_GUSTS = 10.0
        const val COLD_LIMIT = -20.0
        const val HEAT_LIMIT = 35.0

        fun evaluate(gusts: Double, temperature: Double, kind: WeatherKind): WorkSafety = when {
            gusts >= UNSAFE_GUSTS || kind == WeatherKind.THUNDERSTORM -> UNSAFE
            gusts >= CAUTION_GUSTS ||
                temperature <= COLD_LIMIT ||
                temperature >= HEAT_LIMIT ||
                kind == WeatherKind.FREEZING_RAIN ||
                kind == WeatherKind.SNOW -> CAUTION
            else -> SAFE
        }
    }
}

data class CurrentWeather(
    val time: LocalDateTime,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val precipitation: Double,
    val windSpeed: Double,
    val windGusts: Double,
    val kind: WeatherKind
) {
    val safety: WorkSafety get() = WorkSafety.evaluate(windGusts, temperature, kind)
}

data class DailyForecast(
    val date: LocalDate,
    val kind: WeatherKind,
    val temperatureMax: Double,
    val temperatureMin: Double,
    val precipitationSum: Double,
    val windGustsMax: Double
) {
    val safety: WorkSafety get() = WorkSafety.evaluate(windGustsMax, temperatureMin, kind)
}

data class SiteConditions(
    val site: Site,
    val current: CurrentWeather,
    val forecast: List<DailyForecast>,
    val elevation: Double?,
    val fetchedAt: Instant
)
