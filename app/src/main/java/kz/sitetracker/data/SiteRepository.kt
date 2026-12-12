package kz.sitetracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kz.sitetracker.data.local.SiteDao
import kz.sitetracker.data.local.toDomain
import kz.sitetracker.data.local.toEntity
import kz.sitetracker.data.remote.SiteDto
import kz.sitetracker.data.remote.SiteRequest
import kz.sitetracker.data.remote.SiteTrackerApi
import retrofit2.HttpException

/** What the user types in the site form. */
data class SiteDraft(
    val name: String,
    val address: String,
    val city: String,
    val status: SiteStatus
)

/**
 * Sites. Room is the single source of truth: screens observe [observeAll] and [observe]; [refresh] downloads the
 * server's list into Room. Create, edit and delete go to the server first and only then update Room, so the cache
 * never shows something the server refused.
 */
class SiteRepository(
    private val api: SiteTrackerApi,
    private val dao: SiteDao,
    private val resolver: CoordinateResolver
) {
    fun observeAll(): Flow<List<Site>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    fun observe(id: Int): Flow<Site?> = dao.observeById(id).map { it?.toDomain() }

    suspend fun get(id: Int): Site? = dao.getById(id)?.toDomain()

    /** Downloads every page of the public list and makes the cache match it. Nothing changes if a page fails. */
    suspend fun refresh() {
        val all = mutableListOf<SiteDto>()
        var page = 1
        while (true) {
            val response = api.sites(page = page, limit = PAGE_SIZE)
            all += response.data
            val pages = response.meta?.totalPages ?: 1
            if (page >= pages || page >= MAX_PAGES) break
            page++
        }
        dao.replaceAll(all.map { it.toEntity() })
    }

    /** Re-reads one site; if the server says it no longer exists, it is removed from the cache too. */
    suspend fun refreshOne(id: Int) {
        try {
            dao.upsert(api.site(id).data.toEntity())
        } catch (e: HttpException) {
            if (e.code() == 404) dao.deleteById(id)
            throw e
        }
    }

    suspend fun create(draft: SiteDraft): Site {
        val city = draft.city.trim()
        val coordinates = locate(city)
        val created = api.createSite(
            SiteRequest(
                name = draft.name.trim(),
                address = draft.address.trim().ifEmpty { null },
                city = city.ifEmpty { null },
                status = draft.status.name,
                latitude = coordinates?.latitude,
                longitude = coordinates?.longitude
            )
        ).data.toEntity()
        dao.upsert(created)
        return created.toDomain()
    }

    suspend fun update(id: Int, draft: SiteDraft): Site {
        val previous = dao.getById(id)
        val city = draft.city.trim()
        // New coordinates only when the city changed (or never had any); otherwise keep what the server has.
        val needsCoordinates = city.isNotEmpty() &&
            (previous == null || !previous.city.equals(city, ignoreCase = true) || previous.latitude == null)
        val coordinates = if (needsCoordinates) locate(city) else null
        val updated = api.updateSite(
            id,
            SiteRequest(
                name = draft.name.trim(),
                // Empty string, not null: null fields are omitted from the request and so could not clear a value.
                address = draft.address.trim(),
                city = city,
                status = draft.status.name,
                latitude = coordinates?.latitude,
                longitude = coordinates?.longitude
            )
        ).data.toEntity()
        dao.upsert(updated)
        return updated.toDomain()
    }

    suspend fun delete(id: Int) {
        api.deleteSite(id)
        dao.deleteById(id)
    }

    /** Looking the city up is a convenience: if it fails the site is still saved, just without a weather location. */
    private suspend fun locate(city: String): Coordinates? =
        if (city.isEmpty()) null else runCatching { resolver.resolve(city) }.getOrNull()

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGES = 40
    }
}
