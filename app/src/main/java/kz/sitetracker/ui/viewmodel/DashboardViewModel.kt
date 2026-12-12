package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.DashboardStats
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.PendingIssue
import kz.sitetracker.data.Session
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.User
import kz.sitetracker.data.computeStats
import kz.sitetracker.data.toUserMessage

data class DashboardContent(
    val user: User,
    val stats: DashboardStats,
    val mySites: List<Site>,
    val reportedByMe: List<Issue>,
    val pending: List<PendingIssue>,
    val offlineReason: String?
)

/** What the dashboard tab shows: nothing for guests (the screen asks them to sign in), the numbers for users. */
sealed interface DashboardState {
    data object Restoring : DashboardState
    data object Guest : DashboardState
    data class Ready(val content: DashboardContent, val refreshing: Boolean) : DashboardState
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    auth: AuthRepository,
    private val sites: SiteRepository,
    private val issues: IssueRepository
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)

    private val pending = auth.session.flatMapLatest { s ->
        (s as? Session.Authenticated)?.let { issues.observePending(it.user.id) } ?: flowOf(emptyList())
    }

    val state: StateFlow<DashboardState> = combine(
        auth.session, sites.observeAll(), issues.observeAll(), pending, combine(refreshing, refreshError) { r, e -> r to e }
    ) { session, allSites, allIssues, queued, (isRefreshing, error) ->
        when (session) {
            null -> DashboardState.Restoring
            Session.Guest -> DashboardState.Guest
            is Session.Authenticated -> {
                val user = session.user
                DashboardState.Ready(
                    DashboardContent(
                        user = user,
                        stats = computeStats(user, allSites, allIssues),
                        mySites = allSites.filter { it.ownerId == user.id },
                        reportedByMe = allIssues.filter { it.authorId == user.id },
                        pending = queued,
                        offlineReason = error
                    ),
                    refreshing = isRefreshing
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState.Restoring)

    init {
        refresh()
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                sites.refresh()
                issues.refreshMine()
                refreshError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refreshError.value = e.toUserMessage()
            } finally {
                refreshing.value = false
            }
        }
    }
}
