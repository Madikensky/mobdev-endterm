package kz.sitetracker.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Wire formats of the Site Tracker REST API (see docs/API.md). Plain strings for enums: unknown values must not crash. */

@Serializable
data class Envelope<T>(val data: T, val meta: PageMetaDto? = null)

@Serializable
data class PageMetaDto(val page: Int, val limit: Int, val total: Int, val totalPages: Int)

/** Signup / login response. [token] is present because the app sends `X-Client: mobile`. */
@Serializable
data class AuthEnvelope(val data: UserDto, val token: String? = null)

@Serializable
data class UserDto(
    val id: Int,
    val email: String,
    val name: String,
    val role: String = "USER",
    val createdAt: String
)

@Serializable
data class PersonDto(val id: Int, val name: String)

@Serializable
data class IssueCountDto(val issues: Int = 0)

@Serializable
data class SiteDto(
    val id: Int,
    val name: String,
    val address: String? = null,
    val city: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val ownerId: Int,
    val owner: PersonDto? = null,
    @SerialName("_count") val count: IssueCountDto? = null
)

@Serializable
data class IssueSiteDto(val id: Int, val name: String, val ownerId: Int)

@Serializable
data class IssueDto(
    val id: Int,
    val title: String,
    val description: String? = null,
    val severity: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val siteId: Int,
    val authorId: Int,
    val author: PersonDto? = null,
    val site: IssueSiteDto? = null
)

@Serializable
data class StatsDto(val sites: Map<String, Int> = emptyMap(), val totalSites: Int = 0, val openIssues: Int = 0)

// ---- requests (null fields are omitted, see NetworkModule.json) ----

@Serializable
data class SignupRequest(val email: String, val name: String, val password: String)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class UpdateProfileRequest(
    val name: String? = null,
    val currentPassword: String? = null,
    val newPassword: String? = null
)

@Serializable
data class SiteRequest(
    val name: String? = null,
    val address: String? = null,
    val city: String? = null,
    val status: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class IssueRequest(
    val title: String? = null,
    val description: String? = null,
    val severity: String? = null,
    val status: String? = null
)

// ---- errors ----

@Serializable
data class ApiErrorEnvelope(val error: ApiErrorBody)

@Serializable
data class ApiErrorBody(val message: String, val details: List<ApiErrorDetail> = emptyList())

@Serializable
data class ApiErrorDetail(val field: String? = null, val message: String)
