package kz.sitetracker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.sitetracker.data.local.AppDatabase
import kz.sitetracker.data.remote.NetworkModule
import kz.sitetracker.data.remote.SiteTrackerApi
import kz.sitetracker.data.session.SessionStore
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Real Room (in-memory SQLite) + real Retrofit against a MockWebServer: the repositories exactly as the app wires them. */
@RunWith(AndroidJUnit4::class)
class RepositoriesInstrumentedTest {

    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var api: SiteTrackerApi
    private lateinit var store: FakeStore
    private lateinit var scope: CoroutineScope
    private lateinit var auth: AuthRepository
    private val user = User(1, "ann@test.dev", "Ann", Role.USER, Instant.EPOCH)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        server = MockWebServer().also { it.start() }
        store = FakeStore()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        api = NetworkModule.createSiteTrackerApi(server.url("/").toString(), store::token) { auth.onTokenRejected() }
        auth = newAuth()
    }

    @After
    fun tearDown() {
        scope.cancel()
        runCatching { server.shutdown() }
        db.close()
    }

    private fun newAuth() = AuthRepository(api, db.profileDao(), db.pendingIssueDao(), store, scope)

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun issues() = IssueRepository(api, db.issueDao(), db.pendingIssueDao(), db.siteDao())

    private suspend fun cacheSite(id: Int = 1) = db.siteDao().upsert(
        kz.sitetracker.data.local.SiteEntity(id, "Alpha", null, "Almaty", 43.0, 76.0, "ACTIVE", 1, "Ann", 0, 0, 0)
    )

    // ---------- auth & session ----------

    @Test
    fun signInStoresTheTokenAndTheProfileAndASecondLaunchStaysSignedIn() = runBlocking {
        server.enqueue(json(SIGNIN_OK))

        auth.signIn(" ann@test.dev ", "password123")

        assertEquals("jwt-1", store.token())
        assertEquals("Ann", auth.session.first { it is Session.Authenticated }.user?.name)
        assertEquals("""{"email":"ann@test.dev","password":"password123"}""", server.takeRequest().body.readUtf8())

        // "Restart": a brand-new repository over the same storage restores the session without any network call.
        val restarted = newAuth()
        assertEquals("Ann", restarted.session.first { it != null }.user?.name)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun wrongPasswordLeavesTheUserAGuest() = runBlocking {
        server.enqueue(json("""{"error":{"message":"Invalid email or password"}}""", 401))
        try {
            auth.signIn("ann@test.dev", "nope"); fail()
        } catch (e: Exception) {
            assertEquals("Invalid email or password", e.toUserMessage())
        }
        assertNull(store.token())
        assertEquals(Session.Guest, auth.session.first { it != null })
    }

    @Test
    fun aMissingTokenInTheResponseIsAnError() = runBlocking {
        server.enqueue(json("""{"data":{"id":1,"email":"a@b.dev","name":"Ann","role":"USER","createdAt":"2026-12-01T10:00:00.000Z"}}"""))
        try {
            auth.signIn("a@b.dev", "password123"); fail()
        } catch (e: IllegalStateException) {
            assertTrue(e.toUserMessage().contains("token"))
        }
        assertNull(store.token())
    }

    @Test
    fun signOutWorksEvenWithoutAConnection() = runBlocking {
        server.enqueue(json(SIGNIN_OK))
        auth.signIn("ann@test.dev", "password123")
        server.shutdown()

        auth.signOut()

        assertNull(store.token())
        assertEquals(Session.Guest, auth.session.first { it == Session.Guest })
        assertNull(db.profileDao().get())
    }

    @Test
    fun aRejectedTokenEndsTheSessionAndTellsTheUser() = runBlocking {
        server.enqueue(json(SIGNIN_OK))
        auth.signIn("ann@test.dev", "password123")
        server.enqueue(json("""{"error":{"message":"Authentication required"}}""", 401))

        try { auth.refreshProfile(); fail() } catch (_: Exception) { }

        assertNull("token is forgotten", store.token())
        assertEquals(Session.Guest, auth.session.first { it == Session.Guest })
    }

    // ---------- issues & the offline outbox ----------

    @Test
    fun reportingOnlineStoresTheIssueInRoom() = runBlocking {
        cacheSite()
        server.enqueue(json(ISSUE_CREATED, 201))

        val result = issues().report(user, 1, " Cracked mast ", "", Severity.HIGH)

        assertTrue(result is ReportResult.Sent)
        assertEquals(listOf("Cracked mast"), db.issueDao().observeForSite(1).first().map { it.title })
        assertEquals(0, db.pendingIssueDao().observe(1).first().size)
        assertTrue("blank description is omitted", !server.takeRequest().body.readUtf8().contains("description"))
    }

    @Test
    fun reportingOfflineQueuesTheIssueAndSendingLaterDeliversItOnce() = runBlocking {
        cacheSite()
        server.shutdown() // nothing listens any more: a connection error, like being offline

        val queued = issues().report(user, 1, "Leaning pole", "Looks unstable", Severity.MEDIUM)

        assertTrue(queued is ReportResult.Queued)
        val shown = issues().observeForSite(1, userId = 1).first()
        assertEquals("the user sees it right away", 1, shown.size)
        assertTrue(shown.single() is IssueItem.Queued)

        // Network is back.
        server = MockWebServer().also { it.start() }
        api = NetworkModule.createSiteTrackerApi(server.url("/").toString(), store::token) { }
        server.enqueue(json(ISSUE_CREATED, 201))
        val summary = IssueRepository(api, db.issueDao(), db.pendingIssueDao(), db.siteDao()).sendPending(user)

        assertEquals(SendSummary(sent = 1, failed = 0, remaining = 0), summary)
        assertEquals(0, db.pendingIssueDao().observe(1).first().size)
        assertEquals(1, db.issueDao().observeForSite(1).first().size)
        assertEquals("exactly one request, no duplicate", 1, server.requestCount)
    }

    @Test
    fun aServerRefusalMarksThatIssueFailedAndTheRestStillGoOut() = runBlocking {
        cacheSite()
        server.shutdown()
        val repo = issues()
        repo.report(user, 1, "First", "", Severity.LOW)
        repo.report(user, 1, "Second", "", Severity.LOW)
        server = MockWebServer().also { it.start() }
        api = NetworkModule.createSiteTrackerApi(server.url("/").toString(), store::token) { }
        server.enqueue(json("""{"error":{"message":"Site not found"}}""", 404))
        server.enqueue(json(ISSUE_CREATED, 201))

        val summary = IssueRepository(api, db.issueDao(), db.pendingIssueDao(), db.siteDao()).sendPending(user)

        assertEquals(SendSummary(sent = 1, failed = 1, remaining = 0), summary)
        val left = db.pendingIssueDao().observe(1).first().single()
        assertEquals("First", left.title)
        assertEquals("Site not found", left.error)
        // A refused issue is not retried by itself...
        assertEquals(0, db.pendingIssueDao().sendable(1).size)
        // ...until the user asks.
        repo.retryPending(left.localId)
        assertEquals(1, db.pendingIssueDao().sendable(1).size)
    }

    @Test
    fun aNetworkErrorWhileSendingKeepsEverythingQueued() = runBlocking {
        cacheSite()
        server.shutdown()
        val repo = issues()
        repo.report(user, 1, "A", "", Severity.LOW)
        repo.report(user, 1, "B", "", Severity.LOW)

        val summary = repo.sendPending(user)

        assertEquals(SendSummary(sent = 0, failed = 0, remaining = 2), summary)
        assertEquals(2, db.pendingIssueDao().observe(1).first().size)
    }

    @Test
    fun aValidationErrorWhileReportingIsShownAndNothingIsQueued() = runBlocking {
        cacheSite()
        server.enqueue(json("""{"error":{"message":"Validation failed","details":[{"field":"title","message":"Too small"}]}}""", 400))
        try {
            issues().report(user, 1, "x", "", Severity.LOW); fail()
        } catch (e: Exception) {
            assertTrue(e.toUserMessage(), e.toUserMessage().contains("title: Too small"))
        }
        assertEquals(0, db.pendingIssueDao().observe(1).first().size)
    }

    // ---------- sites ----------

    @Test
    fun refreshDownloadsEveryPageAndRemovesSitesDeletedOnTheServer() = runBlocking {
        cacheSite(id = 99) // a site that no longer exists on the server
        server.enqueue(json(sitesPage(listOf(1, 2), page = 1, pages = 2)))
        server.enqueue(json(sitesPage(listOf(3), page = 2, pages = 2)))
        val repo = SiteRepository(api, db.siteDao(), CoordinateResolver { null })

        repo.refresh()

        assertEquals(listOf(1, 2, 3), repo.observeAll().first().map { it.id }.sorted())
        assertEquals(2, server.requestCount)
        assertTrue(server.takeRequest().path!!.contains("page=1"))
        assertTrue(server.takeRequest().path!!.contains("page=2"))
    }

    @Test
    fun aFailedRefreshLeavesTheCacheUntouched() = runBlocking {
        cacheSite(id = 1)
        server.enqueue(json(sitesPage(listOf(5), page = 1, pages = 2)))
        server.enqueue(MockResponse().setResponseCode(503))
        val repo = SiteRepository(api, db.siteDao(), CoordinateResolver { null })

        try { repo.refresh(); fail() } catch (_: Exception) { }

        assertEquals(listOf(1), repo.observeAll().first().map { it.id })
    }

    @Test
    fun creatingASiteLooksUpTheCityAndSendsTheCoordinates() = runBlocking {
        server.enqueue(json(sitesOne(7), 201))
        val repo = SiteRepository(api, db.siteDao(), CoordinateResolver { if (it == "Almaty") Coordinates(43.2389, 76.8897) else null })

        val created = repo.create(SiteDraft("  New site ", "", "Almaty", SiteStatus.ACTIVE))

        assertEquals(7, created.id)
        assertNotNull(db.siteDao().getById(7))
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, """"name":"New site"""" in body && """"latitude":43.2389""" in body && "address" !in body)
    }

    @Test
    fun aGeocodingFailureDoesNotStopTheSiteFromBeingSaved() = runBlocking {
        server.enqueue(json(sitesOne(8), 201))
        val repo = SiteRepository(api, db.siteDao(), CoordinateResolver { throw java.io.IOException("geocoder offline") })

        repo.create(SiteDraft("Tower", "", "Almaty", SiteStatus.PAUSED))

        assertTrue(!server.takeRequest().body.readUtf8().contains("latitude"))
        assertNotNull(db.siteDao().getById(8))
    }

    @Test
    fun deletingASiteRemovesItFromTheCacheOnlyAfterTheServerAgreed() = runBlocking {
        cacheSite(1)
        val repo = SiteRepository(api, db.siteDao(), CoordinateResolver { null })

        server.enqueue(json("""{"error":{"message":"Only the owner can delete this site"}}""", 403))
        try { repo.delete(1); fail() } catch (e: Exception) { assertEquals("Only the owner can delete this site", e.toUserMessage()) }
        assertNotNull("still cached after a refusal", db.siteDao().getById(1))

        server.enqueue(MockResponse().setResponseCode(204))
        repo.delete(1)
        assertNull(db.siteDao().getById(1))
    }

    private class FakeStore : SessionStore {
        private var token: String? = null
        private var sync = 0L
        private var prompted = false
        override fun token() = token
        override fun saveToken(token: String) { this.token = token }
        override fun clear() { token = null; sync = 0 }
        override fun lastSyncAt() = sync
        override fun saveLastSyncAt(millis: Long) { sync = millis }
        override fun notificationPromptShown() = prompted
        override fun saveNotificationPromptShown() { prompted = true }
    }

    private companion object {
        const val USER = """{"id":1,"email":"ann@test.dev","name":"Ann","role":"USER","createdAt":"2026-12-01T10:00:00.000Z"}"""
        const val SIGNIN_OK = """{"data":$USER,"token":"jwt-1"}"""
        const val ISSUE_CREATED = """{"data":{"id":50,"title":"Cracked mast","description":null,"severity":"HIGH","status":"OPEN","createdAt":"2026-12-01T10:00:00.000Z","updatedAt":"2026-12-01T10:00:00.000Z","siteId":1,"authorId":1,"author":{"id":1,"name":"Ann"},"site":{"id":1,"name":"Alpha","ownerId":1}}}"""

        fun site(id: Int) =
            """{"id":$id,"name":"Site $id","address":null,"city":"Almaty","latitude":43.0,"longitude":76.0,"status":"ACTIVE","createdAt":"2026-12-01T10:00:00.000Z","updatedAt":"2026-12-01T10:00:00.000Z","ownerId":1,"owner":{"id":1,"name":"Ann"},"_count":{"issues":0}}"""

        fun sitesPage(ids: List<Int>, page: Int, pages: Int) =
            """{"data":[${ids.joinToString(",") { site(it) }}],"meta":{"page":$page,"limit":50,"total":${ids.size},"totalPages":$pages}}"""

        fun sitesOne(id: Int) = """{"data":${site(id)}}"""
    }
}
