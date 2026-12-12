package kz.sitetracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kz.sitetracker.data.local.CacheStamp
import kz.sitetracker.data.local.CachedConditions
import kz.sitetracker.data.local.CurrentWeatherEntity
import kz.sitetracker.data.local.ForecastDayEntity
import kz.sitetracker.data.local.SiteDao
import kz.sitetracker.data.local.SiteEntity
import kz.sitetracker.data.local.WeatherDao

/** In-memory SiteDao for JVM unit tests. */
class FakeSiteDao(initial: List<SiteEntity> = emptyList()) : SiteDao() {
    private val rows = MutableStateFlow(initial)

    override fun observeAll(): Flow<List<SiteEntity>> = rows
    override fun observeById(id: Int): Flow<SiteEntity?> = rows.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getAll(): List<SiteEntity> = rows.value
    override suspend fun getById(id: Int): SiteEntity? = rows.value.firstOrNull { it.id == id }
    override suspend fun ids(): List<Int> = rows.value.map { it.id }
    override suspend fun upsert(site: SiteEntity) {
        rows.value = rows.value.filterNot { it.id == site.id } + site
    }
    override suspend fun upsertAll(sites: List<SiteEntity>) = sites.forEach { upsert(it) }
    override suspend fun deleteNotIn(keep: List<Int>) {
        rows.value = rows.value.filter { it.id in keep }
    }
    override suspend fun deleteAll() {
        rows.value = emptyList()
    }
    override suspend fun deleteById(id: Int) {
        rows.value = rows.value.filterNot { it.id == id }
    }
}

fun testSite(id: Int, name: String, city: String?, lat: Double?, lon: Double?, ownerId: Int = 1) =
    SiteEntity(id, name, "$id Test St", city, lat, lon, "ACTIVE", ownerId, "Owner", 0, 0L, 0L)

fun testSites() = listOf(
    testSite(1, "Alpha", "Almaty", 43.2389, 76.8897),
    testSite(2, "Beta", "Astana", 51.1694, 71.4491)
)

/** In-memory WeatherDao that behaves like Room's: observers are re-emitted after every write. */
class FakeWeatherDao(private val siteDao: FakeSiteDao) : WeatherDao() {
    private val current = MutableStateFlow<Map<Int, CurrentWeatherEntity>>(emptyMap())
    private val days = MutableStateFlow<List<ForecastDayEntity>>(emptyList())

    private fun joined() = combine(current, days, siteDao.observeAll()) { c, d, sites ->
        c.values.mapNotNull { cur ->
            sites.firstOrNull { it.id == cur.siteId }?.let { site ->
                CachedConditions(cur, d.filter { it.siteId == cur.siteId }, site)
            }
        }
    }

    override fun observeAll() = joined()
    override fun observe(siteId: Int) = joined().map { list -> list.firstOrNull { it.current.siteId == siteId } }
    override suspend fun stamps() = current.value.values.map { CacheStamp(it.siteId, it.fetchedAt, it.latitude, it.longitude) }
    override suspend fun upsertCurrent(current: CurrentWeatherEntity) {
        this.current.value = this.current.value + (current.siteId to current)
    }
    override suspend fun insertDays(days: List<ForecastDayEntity>) {
        this.days.value = this.days.value + days
    }
    override suspend fun deleteDays(siteId: Int) {
        days.value = days.value.filterNot { it.siteId == siteId }
    }
}
