package kz.sitetracker.data

import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import kotlinx.coroutines.test.runTest
import kz.sitetracker.data.remote.IssueRequest
import kz.sitetracker.data.remote.LoginRequest
import kz.sitetracker.data.remote.NetworkModule
import kz.sitetracker.data.remote.SiteRequest
import kz.sitetracker.data.remote.SignupRequest
import kz.sitetracker.data.remote.UpdateProfileRequest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SiteTrackerApiTest {

    private val server = MockWebServer()
    private var token: String? = null
    private var rejected = 0

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun api() = NetworkModule.createSiteTrackerApi(
        baseUrl = server.url("/").toString(),
        token = { token },
        onSessionRejected = { rejected++ }
    )

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun signupSendsMobileHeaderAndReadsTokenAndUser() = runTest {
        server.enqueue(json(SIGNUP_OK, 201))

        val result = api().signup(SignupRequest("a@b.dev", "Ann", "password123"))

        assertEquals("jwt-token", result.token)
        assertEquals("Ann", result.data.name)
        assertEquals("USER", result.data.role)
        val request = server.takeRequest()
        assertEquals("/api/auth/signup", request.path)
        assertEquals("mobile", request.getHeader("X-Client"))
        assertNull("no token before login", request.getHeader("Authorization"))
        assertTrue(request.body.readUtf8().contains(""""email":"a@b.dev""""))
    }

    @Test
    fun savedTokenIsSentAsBearer() = runTest {
        token = "jwt-token"
        server.enqueue(json("""{"data":{"id":1,"email":"a@b.dev","name":"Ann","role":"ADMIN","createdAt":"2026-12-01T10:00:00.000Z"}}"""))

        val me = api().me()

        assertEquals("ADMIN", me.data.role)
        assertEquals("Bearer jwt-token", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun siteListParsesEnvelopeCountsAndNullableFields() = runTest {
        server.enqueue(json(SITES_PAGE))

        val page = api().sites(search = "tower", status = "ACTIVE")

        val site = page.data.single()
        assertEquals("Tower A", site.name)
        assertNull(site.address)
        assertEquals(43.2389, site.latitude!!, 0.0)
        assertEquals(3, site.count?.issues)
        assertEquals("Ann", site.owner?.name)
        assertEquals(1, page.meta?.totalPages)
        val path = server.takeRequest().path!!
        assertTrue(path, path.startsWith("/api/sites?"))
        assertTrue(path, "search=tower" in path && "status=ACTIVE" in path && "mine" !in path)
    }

    @Test
    fun nullRequestFieldsAreOmitted() = runTest {
        server.enqueue(json(SITES_ONE))
        api().updateSite(1, SiteRequest(name = "Renamed"))
        assertEquals("""{"name":"Renamed"}""", server.takeRequest().body.readUtf8())
    }

    @Test
    fun profilePatchSendsOnlyProvidedFields() = runTest {
        server.enqueue(json("""{"data":{"id":1,"email":"a@b.dev","name":"New","role":"USER","createdAt":"2026-12-01T10:00:00.000Z"}}"""))
        api().updateProfile(UpdateProfileRequest(name = "New"))
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("""{"name":"New"}""", request.body.readUtf8())
    }

    @Test
    fun noContentResponsesAreAccepted() = runTest {
        token = "t"
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(MockResponse().setResponseCode(204))
        api().logout()
        api().deleteSite(5)
        assertEquals("/api/auth/logout", server.takeRequest().path)
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun createIssueTargetsTheSiteAndUnknownEnumsDoNotCrashParsing() = runTest {
        server.enqueue(json(ISSUE_OK, 201))

        val issue = api().createIssue(7, IssueRequest(title = "Cracked mast", severity = "HIGH")).data

        assertEquals("/api/sites/7/issues", server.takeRequest().path)
        assertEquals("SOMETHING_NEW", issue.status)
        assertEquals(7, issue.site?.id)
    }

    @Test
    fun expiredSessionIsReportedOnlyWhenATokenWasSent() = runTest {
        server.enqueue(json("""{"error":{"message":"Authentication required"}}""", 401))
        try { api().me() } catch (_: Exception) { }
        assertEquals("no token, no session to end", 0, rejected)

        token = "stale"
        server.enqueue(json("""{"error":{"message":"Authentication required"}}""", 401))
        try { api().me() } catch (_: Exception) { }
        assertEquals(1, rejected)
    }

    @Test
    fun loginErrorMessageComesFromTheServer() = runTest {
        server.enqueue(json("""{"error":{"message":"Invalid email or password"}}""", 401))
        try {
            api().login(LoginRequest("a@b.dev", "wrong"))
            fail("expected 401")
        } catch (e: Exception) {
            assertEquals("Invalid email or password", e.toUserMessage())
        }
        assertEquals("bad credentials are not an expired session", 0, rejected)
    }

    @Test
    fun validationDetailsAreShownToTheUser() = runTest {
        server.enqueue(
            json(
                """{"error":{"message":"Validation failed","details":[{"field":"password","message":"Too small: expected string to have >=8 characters"},{"message":"Bad body"}]}}""",
                400
            )
        )
        try {
            api().signup(SignupRequest("a@b.dev", "Ann", "short"))
            fail("expected 400")
        } catch (e: Exception) {
            val message = e.toUserMessage()
            assertTrue(message, message.startsWith("Validation failed ("))
            assertTrue(message, "password: Too small" in message && "Bad body" in message)
        }
    }

    @Test
    fun forbiddenAndConflictUseServerWording() = runTest {
        server.enqueue(json("""{"error":{"message":"Email is already registered"}}""", 409))
        try {
            api().signup(SignupRequest("a@b.dev", "Ann", "password123")); fail()
        } catch (e: Exception) {
            assertEquals("Email is already registered", e.toUserMessage())
        }
        server.enqueue(MockResponse().setResponseCode(403).setBody("<html>proxy</html>"))
        try {
            api().deleteSite(1); fail()
        } catch (e: Exception) {
            assertEquals("You don't have permission to do that.", e.toUserMessage())
        }
    }

    @Test
    fun statsParse() = runTest {
        server.enqueue(json("""{"data":{"sites":{"ACTIVE":2,"PAUSED":1,"COMPLETED":0},"totalSites":3,"openIssues":4}}"""))
        val stats = api().stats().data
        assertEquals(3, stats.totalSites)
        assertEquals(2, stats.sites["ACTIVE"])
        assertEquals(4, stats.openIssues)
        assertFalse(stats.sites.containsKey("OTHER"))
    }

    private companion object {
        const val USER = """{"id":1,"email":"a@b.dev","name":"Ann","role":"USER","createdAt":"2026-12-01T10:00:00.000Z"}"""
        const val SIGNUP_OK = """{"data":$USER,"token":"jwt-token"}"""
        const val SITE = """{"id":1,"name":"Tower A","address":null,"city":"Almaty","latitude":43.2389,"longitude":76.8897,"status":"ACTIVE","createdAt":"2026-12-01T10:00:00.000Z","updatedAt":"2026-12-02T10:00:00.000Z","ownerId":1,"owner":{"id":1,"name":"Ann"},"_count":{"issues":3},"extraFieldFromTheFuture":true}"""
        const val SITES_PAGE = """{"data":[$SITE],"meta":{"page":1,"limit":50,"total":1,"totalPages":1}}"""
        const val SITES_ONE = """{"data":$SITE}"""
        const val ISSUE_OK = """{"data":{"id":9,"title":"Cracked mast","description":null,"severity":"HIGH","status":"SOMETHING_NEW","createdAt":"2026-12-01T10:00:00.000Z","updatedAt":"2026-12-01T10:00:00.000Z","siteId":7,"authorId":1,"author":{"id":1,"name":"Ann"},"site":{"id":7,"name":"Tower A","ownerId":1}}}"""
    }

    @Test
    fun errorMessageCanBeReadMoreThanOnce() {
        val body = """{"error":{"message":"Validation failed","details":[{"field":"title","message":"Too small"}]}}"""
        val error = retrofit2.HttpException(
            retrofit2.Response.error<Unit>(400, body.toResponseBody("application/json".toMediaType()))
        )

        assertEquals("Validation failed (title: Too small)", error.toUserMessage())
        assertEquals("Validation failed (title: Too small)", error.toUserMessage())
    }
}
