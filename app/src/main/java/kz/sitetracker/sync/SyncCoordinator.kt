package kz.sitetracker.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.ConditionsRepository
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.WorkSafety
import kz.sitetracker.data.session.SessionStore
import kz.sitetracker.data.user

/** What a sync run found, so the caller (background worker or "Sync now") can tell the user about it. */
data class SyncReport(
    val sent: Int,
    val failedSends: Int,
    val newIssues: List<Issue>,
    val newlyUnsafe: List<SiteConditions>
) {
    val hasNews: Boolean get() = sent > 0 || failedSends > 0 || newIssues.isNotEmpty() || newlyUnsafe.isNotEmpty()
}

/**
 * One full synchronisation for the signed-in user: send the offline outbox, download fresh sites and issues,
 * refresh the weather, and work out what changed since last time. Used by the periodic [SyncWorker] and by the
 * manual "Sync now" button, so both behave identically.
 */
class SyncCoordinator(
    private val auth: AuthRepository,
    private val sites: SiteRepository,
    private val issues: IssueRepository,
    private val conditions: ConditionsRepository,
    private val store: SessionStore,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** Returns null when nobody is signed in. Network and server errors propagate so the worker can retry. */
    suspend fun run(): SyncReport? {
        val user = auth.session.value.user ?: return null
        // The very first sync only learns the current state; announcing every existing issue would be noise.
        val firstSync = store.lastSyncAt() == 0L

        val outbox = issues.sendPending(user)

        sites.refresh()
        val knownIssues = issues.knownIdsOnSitesOwnedBy(user.id)
        val onMySites = issues.refreshMine()
        val newIssues = if (firstSync) emptyList() else onMySites.filter { it.id !in knownIssues && it.authorId != user.id }

        val safetyBefore = mySites(user.id).associate { it.site.id to it.current.safety }
        // The weather service is optional for the sync: its outage must not fail sending issues or refreshing sites.
        try {
            conditions.refreshAll()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        val newlyUnsafe = if (firstSync) emptyList() else mySites(user.id).filter {
            it.current.safety == WorkSafety.UNSAFE && safetyBefore[it.site.id] != WorkSafety.UNSAFE
        }

        store.saveLastSyncAt(now())
        return SyncReport(outbox.sent, outbox.failed, newIssues, newlyUnsafe)
    }

    private suspend fun mySites(userId: Int) = conditions.observeAll().first().filter { it.site.ownerId == userId }
}
