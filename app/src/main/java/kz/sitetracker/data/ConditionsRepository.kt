package kz.sitetracker.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kz.sitetracker.data.local.CacheStamp
import kz.sitetracker.data.local.SiteDao
import kz.sitetracker.data.local.WeatherDao
import kz.sitetracker.data.local.toCurrentEntity
import kz.sitetracker.data.local.toDayEntities
import kz.sitetracker.data.local.toDomain
import kz.sitetracker.data.remote.OpenMeteoApi

/** Outcome of a refresh: how many sites were downloaded, skipped (cache still fresh) or failed. */
data class RefreshResult(val refreshed: Int, val skipped: Int, val failed: Int)

/**
 * Weather for the user's sites. Room is the single source of truth: the UI observes [observeAll] / [observe],
 * and [refreshAll] / [refresh] only download data and write it into the database.
 */
class ConditionsRepository(
    private val api: OpenMeteoApi,
    private val resolver: CoordinateResolver,
    private val siteDao: SiteDao,
    private val weatherDao: WeatherDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS
) {

    fun observeAll(): Flow<List<SiteConditions>> =
        weatherDao.observeAll().map { rows ->
            rows.map { it.toDomain() }.sortedBy { it.site.name.lowercase() }
        }

    fun observe(siteId: Int): Flow<SiteConditions?> =
        weatherDao.observe(siteId).map { it?.toDomain() }

    /**
     * Downloads weather for every site whose cache is missing, expired or recorded for other coordinates
     * (or for all sites when [force] is set). Sites with neither coordinates nor a city have nothing to look up
     * and are ignored. Throws only if every attempted download failed, so a partial failure still keeps the
     * successfully refreshed data.
     */
    suspend fun refreshAll(force: Boolean = false): RefreshResult = withContext(ioDispatcher) {
        val sites = siteDao.getAll().map { it.toDomain() }.filter { it.hasLocation }
        val stamps = weatherDao.stamps().associateBy { it.siteId }
        val due = sites.filter { force || isStale(it, stamps[it.id]) }

        val failures = coroutineScope {
            due.map { site -> async { runCatching { download(site) } } }.awaitAll()
        }.mapNotNull { it.exceptionOrNull() }

        failures.firstOrNull { it is CancellationException }?.let { throw it }
        if (due.isNotEmpty() && failures.size == due.size) throw failures.first()
        RefreshResult(refreshed = due.size - failures.size, skipped = sites.size - due.size, failed = failures.size)
    }

    /** Refreshes a single site; throws [SiteNotFoundException] if it no longer exists. */
    suspend fun refresh(siteId: Int, force: Boolean = false): RefreshResult = withContext(ioDispatcher) {
        val site = siteDao.getById(siteId)?.toDomain() ?: throw SiteNotFoundException(siteId)
        if (!site.hasLocation) throw NoLocationException(site.name)
        val stamp = weatherDao.stamps().firstOrNull { it.siteId == siteId }
        if (!force && !isStale(site, stamp)) return@withContext RefreshResult(0, 1, 0)
        download(site)
        RefreshResult(1, 0, 0)
    }

    /** Stored coordinates changing means the site moved; looked-up ones are only re-checked when the TTL expires. */
    private fun isStale(site: Site, stamp: CacheStamp?): Boolean =
        stamp == null ||
            now() - stamp.fetchedAt >= ttlMillis ||
            (site.hasCoordinates && (stamp.latitude != site.latitude || stamp.longitude != site.longitude))

    private suspend fun download(site: Site) {
        val where = coordinatesOf(site)
        val response = api.getForecast(latitude = where.latitude, longitude = where.longitude)
        weatherDao.replace(
            current = response.toCurrentEntity(site.id, where.latitude, where.longitude, fetchedAt = now()),
            days = response.toDayEntities(site.id)
        )
    }

    private suspend fun coordinatesOf(site: Site): Coordinates {
        if (site.latitude != null && site.longitude != null) return Coordinates(site.latitude, site.longitude)
        return resolver.resolve(site.city.orEmpty()) ?: throw NoLocationException(site.name)
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 30 * 60 * 1000L
    }
}

class SiteNotFoundException(id: Int) : Exception("Site #$id was not found")

class NoLocationException(siteName: String) : Exception("Could not find a location for \"$siteName\". Add a city or coordinates.")
