package kz.sitetracker.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kz.sitetracker.data.remote.NetworkModule
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class ConditionsRepositoryTest {

    private val server = MockWebServer()
    private val siteDao = FakeSiteDao(testSites())
    private val weatherDao = FakeWeatherDao(siteDao)
    private var clock = 1_000_000L

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    /** City name -> coordinates the fake geocoder knows; anything else is "not found". */
    private val geocoder = mutableMapOf("Shymkent" to Coordinates(42.3417, 69.5901))

    private fun createRepository(dao: FakeSiteDao = siteDao, weather: FakeWeatherDao = weatherDao) = ConditionsRepository(
        api = NetworkModule.createOpenMeteoApi(server.url("/").toString()),
        resolver = CoordinateResolver { city -> geocoder[city] },
        siteDao = dao,
        weatherDao = weather,
        ioDispatcher = kotlinx.coroutines.Dispatchers.IO,
        now = { clock },
        ttlMillis = 60_000
    )

    private fun respondOk() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody(SAMPLE_JSON)
        }
    }

    @Test
    fun refreshWritesToRoomAndFlowEmitsDomainModel() = runTest {
        respondOk()
        val repository = createRepository()

        val result = repository.refreshAll()

        assertEquals(RefreshResult(refreshed = 2, skipped = 0, failed = 0), result)
        val beta = repository.observe(2).first()!!
        assertEquals("Beta", beta.site.name)
        assertEquals(-10.5, beta.current.temperature, 0.001)
        assertEquals(WeatherKind.PARTLY_CLOUDY, beta.current.kind)
        assertEquals(WorkSafety.SAFE, beta.current.safety)
        assertEquals(2, beta.forecast.size)
        assertEquals(LocalDate.of(2026, 11, 30), beta.forecast[0].date)
        assertEquals(WeatherKind.SNOW, beta.forecast[0].kind)
        assertEquals(WorkSafety.CAUTION, beta.forecast[1].safety)
        assertEquals(clock, beta.fetchedAt.toEpochMilli())
        assertEquals("Astana", beta.site.city)
        assertEquals(listOf("Alpha", "Beta"), repository.observeAll().first().map { it.site.name })
    }

    @Test
    fun requestUsesTheCityCoordinates() = runTest {
        respondOk()
        createRepository().refresh(siteId = 2)
        val request = server.takeRequest()
        assertTrue(request.path!!.startsWith("/v1/forecast?latitude=51.1694&longitude=71.4491"))
    }

    @Test
    fun freshCacheIsNotDownloadedAgain() = runTest {
        respondOk()
        val repository = createRepository()
        repository.refreshAll()
        assertEquals(2, server.requestCount)

        clock += 30_000 // still inside the 60 s TTL
        val result = repository.refreshAll()

        assertEquals(RefreshResult(refreshed = 0, skipped = 2, failed = 0), result)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun expiredCacheIsRefreshed() = runTest {
        respondOk()
        val repository = createRepository()
        repository.refreshAll()

        clock += 61_000
        val result = repository.refreshAll()

        assertEquals(2, result.refreshed)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun forceBypassesTheTtl() = runTest {
        respondOk()
        val repository = createRepository()
        repository.refreshAll()
        repository.refreshAll(force = true)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun movingASiteInvalidatesTheCache() = runTest {
        respondOk()
        val repository = createRepository()
        repository.refreshAll()

        siteDao.upsert(siteDao.getById(1)!!.copy(latitude = 42.3417, longitude = 69.5901))
        val result = repository.refreshAll()

        assertEquals(RefreshResult(refreshed = 1, skipped = 1, failed = 0), result)
    }

    @Test
    fun failedRefreshKeepsPreviouslyCachedData() = runTest {
        respondOk()
        val repository = createRepository()
        repository.refreshAll()

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(503)
        }
        clock += 120_000
        try {
            repository.refreshAll()
            fail("Expected the refresh to fail")
        } catch (e: Exception) {
            assertEquals("The server is unavailable (503). Try again later.", e.toUserMessage())
        }

        val cached = repository.observeAll().first()
        assertEquals(2, cached.size)
        assertEquals(-10.5, cached[0].current.temperature, 0.001)
    }

    @Test
    fun partialFailureStillSavesTheSitesThatSucceeded() = runTest {
        var calls = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                if (synchronized(this) { calls++ } == 0) MockResponse().setBody(SAMPLE_JSON)
                else MockResponse().setResponseCode(500)
        }
        val repository = createRepository()

        val result = repository.refreshAll()

        assertEquals(1, result.refreshed)
        assertEquals(1, result.failed)
        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun httpErrorReasonIsShownToUser() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400)
                .setBody("""{"error":true,"reason":"Latitude must be in range of -90 to 90°."}""")
        )
        try {
            createRepository().refresh(1)
            fail("Expected an exception")
        } catch (e: Exception) {
            assertEquals(
                "Server rejected the request (400): Latitude must be in range of -90 to 90°.",
                e.toUserMessage()
            )
        }
    }

    @Test
    fun unknownSiteFails() = runTest {
        try {
            createRepository().refresh(999)
            fail("Expected an exception")
        } catch (e: SiteNotFoundException) {
            assertEquals("Site #999 was not found", e.toUserMessage())
        }
    }

    @Test
    fun noSitesMeansNoRequests() = runTest {
        val empty = FakeSiteDao()
        val repository = createRepository(empty, FakeWeatherDao(empty))
        assertEquals(RefreshResult(0, 0, 0), repository.refreshAll())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun siteWithoutCoordinatesIsLookedUpByItsCity() = runTest {
        respondOk()
        val dao = FakeSiteDao(listOf(testSite(5, "Steppe", "Shymkent", null, null)))
        val repository = createRepository(dao, FakeWeatherDao(dao))

        val result = repository.refreshAll()

        assertEquals(1, result.refreshed)
        val path = server.takeRequest().path!!
        assertTrue(path, path.startsWith("/v1/forecast?latitude=42.3417&longitude=69.5901"))
    }

    @Test
    fun siteWithNeitherCityNorCoordinatesIsSkippedNotFailed() = runTest {
        respondOk()
        val dao = FakeSiteDao(listOf(testSite(6, "Nowhere", null, null, null), testSite(7, "Blank", "  ", null, null)))
        val repository = createRepository(dao, FakeWeatherDao(dao))

        assertEquals(RefreshResult(0, 0, 0), repository.refreshAll())
        assertEquals(0, server.requestCount)
        try {
            repository.refresh(6)
            fail("expected NoLocationException")
        } catch (e: NoLocationException) {
            assertTrue(e.toUserMessage(), "Nowhere" in e.toUserMessage())
        }
    }

    @Test
    fun unknownCityGivesAHelpfulMessageAndTheOtherSitesStillLoad() = runTest {
        respondOk()
        val dao = FakeSiteDao(listOf(testSite(1, "Alpha", "Almaty", 43.2, 76.8), testSite(8, "Lost", "Atlantis", null, null)))
        val weather = FakeWeatherDao(dao)
        val repository = createRepository(dao, weather)

        val result = repository.refreshAll()

        assertEquals(RefreshResult(refreshed = 1, skipped = 0, failed = 1), result)
        assertEquals(listOf("Alpha"), repository.observeAll().first().map { it.site.name })
    }

    private companion object {
        val SAMPLE_JSON = """
            {"latitude":51.14,"longitude":71.41,"timezone":"Asia/Almaty","elevation":356.0,
             "current_units":{"temperature_2m":"°C","wind_speed_10m":"m/s"},
             "current":{"time":"2026-11-30T19:00","interval":900,"temperature_2m":-10.5,
               "apparent_temperature":-15.9,"relative_humidity_2m":80,"precipitation":0.0,
               "weather_code":1,"wind_speed_10m":3.65,"wind_gusts_10m":6.9},
             "daily":{"time":["2026-11-30","2026-12-01"],"weather_code":[71,3],
               "temperature_2m_max":[-7.5,-8.8],"temperature_2m_min":[-11.1,-12.6],
               "precipitation_sum":[1.2,0.0],"wind_gusts_10m_max":[9.9,12.0]}}
        """.trimIndent()
    }
}
