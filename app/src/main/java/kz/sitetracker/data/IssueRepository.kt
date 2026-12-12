package kz.sitetracker.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kz.sitetracker.data.local.IssueDao
import kz.sitetracker.data.local.PendingIssueDao
import kz.sitetracker.data.local.PendingIssueEntity
import kz.sitetracker.data.local.SiteDao
import kz.sitetracker.data.local.toDomain
import kz.sitetracker.data.local.toEntity
import kz.sitetracker.data.remote.IssueDto
import kz.sitetracker.data.remote.IssueRequest
import kz.sitetracker.data.remote.SiteTrackerApi
import retrofit2.HttpException
import java.io.IOException

sealed interface ReportResult {
    data class Sent(val issue: Issue) : ReportResult

    /** No connection (or the server is down): saved on the device and sent automatically later. */
    data class Queued(val localId: Long) : ReportResult
}

/** Result of sending the outbox. */
data class SendSummary(val sent: Int, val failed: Int, val remaining: Int)

/** True for problems that may go away by themselves, so the request is worth keeping and retrying. */
fun Throwable.isTransient(): Boolean = when (this) {
    is IOException -> true
    is HttpException -> code() == 408 || code() == 429 || code() in 500..599
    else -> false
}

class IssueRepository(
    private val api: SiteTrackerApi,
    private val issueDao: IssueDao,
    private val pendingDao: PendingIssueDao,
    private val siteDao: SiteDao,
    private val now: () -> Long = System::currentTimeMillis
) {
    fun observeAll(): Flow<List<Issue>> = issueDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    /** The issues of one site, with the signed-in user's not-yet-sent ones on top. */
    fun observeForSite(siteId: Int, userId: Int?): Flow<List<IssueItem>> {
        val pending = if (userId == null) flowOf(emptyList()) else pendingDao.observeForSite(userId, siteId)
        return combine(issueDao.observeForSite(siteId), pending) { synced, queued ->
            queued.map { IssueItem.Queued(it.toDomain()) } + synced.map { IssueItem.Synced(it.toDomain()) }
        }
    }

    fun observePending(userId: Int): Flow<List<PendingIssue>> =
        pendingDao.observe(userId).map { rows -> rows.map { it.toDomain() } }

    /** Ids of the issues already known on the sites this user owns; the sync compares against it to spot new ones. */
    suspend fun knownIdsOnSitesOwnedBy(userId: Int): Set<Int> = issueDao.idsOnSitesOwnedBy(userId).toSet()

    suspend fun refreshSite(siteId: Int) {
        val issues = fetchAll { page -> api.siteIssues(siteId, page = page, limit = PAGE_SIZE) }
        issueDao.replaceForSite(siteId, issues.map { it.toEntity() })
    }

    /** Issues I wrote plus issues on my sites. Returns the latter so the sync can tell what is new. */
    suspend fun refreshMine(): List<Issue> {
        val reported = fetchAll { page -> api.myIssues(scope = "reported", page = page, limit = PAGE_SIZE) }
        val onMySites = fetchAll { page -> api.myIssues(scope = "mysites", page = page, limit = PAGE_SIZE) }
        storeKnownSites(reported + onMySites)
        return onMySites.map { it.toEntity().toDomain() }
    }

    suspend fun report(user: User, siteId: Int, title: String, description: String, severity: Severity): ReportResult =
        try {
            ReportResult.Sent(send(siteId, title, description.ifBlank { null }, severity))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isTransient()) throw e
            ReportResult.Queued(
                pendingDao.insert(
                    PendingIssueEntity(
                        authorId = user.id,
                        siteId = siteId,
                        title = title.trim(),
                        description = description.trim().ifEmpty { null },
                        severity = severity.name,
                        createdAt = now(),
                        error = null
                    )
                )
            )
        }

    /**
     * Sends the user's queued issues in the order they were written. Stops at the first network problem (the rest
     * would fail too); a server refusal marks only that issue as failed so the others still go out.
     */
    suspend fun sendPending(user: User): SendSummary {
        var sent = 0
        var failed = 0
        val queue = pendingDao.sendable(user.id)
        for ((index, item) in queue.withIndex()) {
            try {
                send(item.siteId, item.title, item.description, Severity.parse(item.severity))
                pendingDao.delete(item.localId)
                sent++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isTransient() || (e as? HttpException)?.code() == 401) {
                    return SendSummary(sent, failed, remaining = queue.size - index)
                }
                pendingDao.setError(item.localId, e.toUserMessage())
                failed++
            }
        }
        return SendSummary(sent, failed, remaining = 0)
    }

    /** Lets the user try a refused issue again. */
    suspend fun retryPending(localId: Long) = pendingDao.setError(localId, null)

    suspend fun discardPending(localId: Long) = pendingDao.delete(localId)

    suspend fun update(
        issue: Issue,
        title: String = issue.title,
        description: String? = issue.description,
        severity: Severity = issue.severity,
        status: IssueStatus = issue.status
    ): Issue {
        val dto = api.updateIssue(
            issue.id,
            IssueRequest(title = title.trim(), description = description?.trim().orEmpty(), severity = severity.name, status = status.name)
        ).data
        return store(dto)
    }

    suspend fun delete(issue: Issue) {
        api.deleteIssue(issue.id)
        issueDao.deleteById(issue.id)
    }

    private suspend fun send(siteId: Int, title: String, description: String?, severity: Severity): Issue =
        store(api.createIssue(siteId, IssueRequest(title = title.trim(), description = description?.trim(), severity = severity.name)).data)

    private suspend fun store(dto: IssueDto): Issue {
        val entity = dto.toEntity()
        if (siteDao.getById(entity.siteId) != null) issueDao.upsert(entity)
        return entity.toDomain()
    }

    /** Foreign keys require the site row, so issues of sites we do not have cached are skipped. */
    private suspend fun storeKnownSites(dtos: List<IssueDto>) {
        val known = siteDao.ids().toSet()
        issueDao.upsertAll(dtos.filter { it.siteId in known }.map { it.toEntity() })
    }

    private suspend fun fetchAll(page: suspend (Int) -> kz.sitetracker.data.remote.Envelope<List<IssueDto>>): List<IssueDto> {
        val all = mutableListOf<IssueDto>()
        var number = 1
        while (true) {
            val response = page(number)
            all += response.data
            val pages = response.meta?.totalPages ?: 1
            if (number >= pages || number >= MAX_PAGES) break
            number++
        }
        return all
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGES = 40
    }
}
