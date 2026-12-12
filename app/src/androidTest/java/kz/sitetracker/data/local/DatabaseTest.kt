package kz.sitetracker.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun closeDb() = db.close()

    // ---------- migrations (run on a real SQLite) ----------

    @Test
    fun migration1To2KeepsUserDataAndCreatesWeatherTables() {
        migrationHelper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO sites (id, name, address, city, status) VALUES (7, 'Mast', 'x', 'ALMATY', 'ACTIVE')")
            execSQL("INSERT INTO inspections (siteId, inspector, epochDay, result, notes) VALUES (7, 'Ann', 20000, 'PASSED', '')")
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)

        migrated.query("SELECT name FROM sites WHERE id = 7").use { it.moveToFirst(); assertEquals("Mast", it.getString(0)) }
        migrated.query("SELECT COUNT(*) FROM inspections").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM weather_current").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun migration2To3MatchesTheVersion3SchemaAndWorksWithWeatherData() {
        migrationHelper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO sites (id, name, address, city, status) VALUES (1, 'Old', '', 'ALMATY', 'ACTIVE')")
            execSQL(
                "INSERT INTO weather_current VALUES (1, 100, 43.0, 76.0, '2026-12-01T10:00', 1.0, 1.0, 50, 0.0, 1.0, 2.0, 1, NULL)"
            )
            execSQL("INSERT INTO forecast_days VALUES (1, 20000, 1, 2.0, -1.0, 0.0, 3.0)")
            close()
        }

        // runMigrationsAndValidate fails if the migrated schema differs from schemas/3.json in any way.
        val migrated = migrationHelper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)

        migrated.query("SELECT COUNT(*) FROM sites").use { it.moveToFirst(); assertEquals("local test data is dropped", 0, it.getInt(0)) }
        migrated.execSQL("INSERT INTO sites VALUES (5, 'New', NULL, 'Almaty', NULL, NULL, 'ACTIVE', 1, 'Ann', 0, 1, 1)")
        migrated.execSQL("INSERT INTO weather_current VALUES (5, 1, 1.0, 1.0, 't', 1.0, 1.0, 1, 0.0, 1.0, 1.0, 1, NULL)")
        migrated.query("SELECT COUNT(*) FROM weather_current").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test
    fun allMigrationsInSequenceFromVersion1() {
        migrationHelper.createDatabase(TEST_DB, 1).close()
        migrationHelper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()
    }

    // ---------- DAOs ----------

    @Test
    fun replaceAllKeepsWeatherAndIssuesOfSitesThatStayAndRemovesTheRest() = runBlocking {
        db.siteDao().replaceAll(listOf(site(1, "Alpha"), site(2, "Beta")))
        db.weatherDao().replace(current(1), listOf(day(1, 1)))
        db.weatherDao().replace(current(2), listOf(day(2, 1)))
        db.issueDao().upsert(issue(10, siteId = 1))
        db.issueDao().upsert(issue(11, siteId = 2))

        // The server now lists only site 1 (renamed): site 2 was deleted there.
        db.siteDao().replaceAll(listOf(site(1, "Alpha renamed")))

        assertEquals(listOf("Alpha renamed"), db.siteDao().observeAll().first().map { it.name })
        assertEquals("weather of the kept site survives", 1, db.weatherDao().stamps().single().siteId)
        assertEquals("issues of the kept site survive", listOf(10), db.issueDao().observeAll().first().map { it.id })
    }

    @Test
    fun replaceAllWithAnEmptyListClearsTheCache() = runBlocking {
        db.siteDao().replaceAll(listOf(site(1, "Alpha")))
        db.siteDao().replaceAll(emptyList())
        assertEquals(0, db.siteDao().getAll().size)
    }

    @Test
    fun weatherReplaceStoresForecastAndFlowEmitsRelation() = runBlocking {
        db.siteDao().upsert(site(1, "Alpha"))

        db.weatherDao().replace(current(1, fetchedAt = 100, temp = 1.0), listOf(day(1, 1), day(1, 2)))
        db.weatherDao().replace(current(1, fetchedAt = 200, temp = 5.0), listOf(day(1, 3)))

        val cached = db.weatherDao().observe(1).first()!!
        assertEquals(5.0, cached.current.temperature, 0.0)
        assertEquals(listOf(3L), cached.days.map { it.epochDay })
        assertEquals("Alpha", cached.site.name)
        assertEquals(200L, db.weatherDao().stamps().single().fetchedAt)
    }

    @Test
    fun deletingASiteCascadesToItsWeatherAndIssues() = runBlocking {
        db.siteDao().upsert(site(1, "Beta"))
        db.weatherDao().replace(current(1), listOf(day(1, 1)))
        db.issueDao().upsert(issue(10, siteId = 1))

        db.siteDao().deleteById(1)

        assertNull(db.weatherDao().observe(1).first())
        assertEquals(0, db.issueDao().observeAll().first().size)
        assertEquals(0, db.weatherDao().stamps().size)
    }

    @Test
    fun replaceForSiteDropsIssuesDeletedOnTheServer() = runBlocking {
        db.siteDao().upsert(site(1, "Alpha"))
        db.issueDao().upsertAll(listOf(issue(1, 1), issue(2, 1), issue(3, 1)))

        db.issueDao().replaceForSite(1, listOf(issue(2, 1, title = "edited")))

        val left = db.issueDao().observeForSite(1).first()
        assertEquals(listOf(2), left.map { it.id })
        assertEquals("edited", left.single().title)
    }

    @Test
    fun outboxIsPerUserAndOnlySendableItemsAreListed() = runBlocking {
        val a = db.pendingIssueDao().insert(pending(authorId = 1, title = "a1"))
        db.pendingIssueDao().insert(pending(authorId = 1, title = "a2"))
        db.pendingIssueDao().insert(pending(authorId = 2, title = "b1"))

        assertEquals(listOf("a1", "a2"), db.pendingIssueDao().sendable(1).map { it.title })
        db.pendingIssueDao().setError(a, "Site not found")
        assertEquals("refused items are not retried automatically", listOf("a2"), db.pendingIssueDao().sendable(1).map { it.title })
        assertEquals(2, db.pendingIssueDao().observe(1).first().size)
        assertEquals("Site not found", db.pendingIssueDao().observe(1).first().first().error)

        db.pendingIssueDao().deleteForAuthor(1)
        assertEquals(0, db.pendingIssueDao().observe(1).first().size)
        assertEquals(1, db.pendingIssueDao().observe(2).first().size)
    }

    @Test
    fun profileIsASingleRowThatCanBeCleared() = runBlocking {
        db.profileDao().upsert(UserEntity(1, "a@b.dev", "Ann", "USER", 0, 0))
        db.profileDao().upsert(UserEntity(1, "a@b.dev", "Ann Renamed", "USER", 0, 1))
        assertEquals("Ann Renamed", db.profileDao().observe().first()?.name)
        db.profileDao().clear()
        assertNull(db.profileDao().get())
    }

    private fun site(id: Int, name: String) = SiteEntity(id, name, null, "Almaty", 43.0, 76.0, "ACTIVE", 1, "Owner", 0, 0, 0)

    private fun issue(id: Int, siteId: Int, title: String = "Issue $id") =
        IssueEntity(id, siteId, "Site", 1, title, null, "LOW", "OPEN", 1, "Author", 0, 0)

    private fun pending(authorId: Int, title: String) = PendingIssueEntity(
        authorId = authorId, siteId = 1, title = title, description = null, severity = "LOW", createdAt = 0, error = null
    )

    private fun current(siteId: Int, fetchedAt: Long = 1, temp: Double = 0.0) = CurrentWeatherEntity(
        siteId, fetchedAt, 43.0, 76.0, "2026-12-01T10:00", temp, temp, 50, 0.0, 1.0, 2.0, 1, null
    )

    private fun day(siteId: Int, epochDay: Long) = ForecastDayEntity(siteId, epochDay, 1, 2.0, -1.0, 0.0, 3.0)

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
