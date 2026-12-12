package kz.sitetracker.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Our own backend (backend/ in this repository). */
interface SiteTrackerApi {

    // ---- auth & profile ----
    @POST("api/auth/signup")
    suspend fun signup(@Body body: SignupRequest): AuthEnvelope

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthEnvelope

    @POST("api/auth/logout")
    suspend fun logout()

    @GET("api/auth/me")
    suspend fun me(): Envelope<UserDto>

    @PATCH("api/users/me")
    suspend fun updateProfile(@Body body: UpdateProfileRequest): Envelope<UserDto>

    @DELETE("api/users/me")
    suspend fun deleteAccount()

    // ---- sites ----
    @GET("api/sites")
    suspend fun sites(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("sort") sort: String = "createdAt",
        @Query("order") order: String = "desc",
        @Query("search") search: String? = null,
        @Query("status") status: String? = null,
        @Query("city") city: String? = null,
        /** "true" returns only the caller's own sites; the server rejects it for guests. */
        @Query("mine") mine: String? = null
    ): Envelope<List<SiteDto>>

    @GET("api/sites/stats")
    suspend fun stats(): Envelope<StatsDto>

    @GET("api/sites/{id}")
    suspend fun site(@Path("id") id: Int): Envelope<SiteDto>

    @POST("api/sites")
    suspend fun createSite(@Body body: SiteRequest): Envelope<SiteDto>

    @PUT("api/sites/{id}")
    suspend fun updateSite(@Path("id") id: Int, @Body body: SiteRequest): Envelope<SiteDto>

    @DELETE("api/sites/{id}")
    suspend fun deleteSite(@Path("id") id: Int)

    // ---- issues ----
    @GET("api/sites/{siteId}/issues")
    suspend fun siteIssues(
        @Path("siteId") siteId: Int,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("sort") sort: String = "createdAt",
        @Query("order") order: String = "desc",
        @Query("status") status: String? = null,
        @Query("severity") severity: String? = null,
        @Query("search") search: String? = null
    ): Envelope<List<IssueDto>>

    @POST("api/sites/{siteId}/issues")
    suspend fun createIssue(@Path("siteId") siteId: Int, @Body body: IssueRequest): Envelope<IssueDto>

    /** `scope` is "reported" (issues I wrote, default) or "mysites" (issues on sites I own). */
    @GET("api/issues")
    suspend fun myIssues(
        @Query("scope") scope: String = "reported",
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("sort") sort: String = "createdAt",
        @Query("order") order: String = "desc"
    ): Envelope<List<IssueDto>>

    @PUT("api/issues/{id}")
    suspend fun updateIssue(@Path("id") id: Int, @Body body: IssueRequest): Envelope<IssueDto>

    @DELETE("api/issues/{id}")
    suspend fun deleteIssue(@Path("id") id: Int)
}
