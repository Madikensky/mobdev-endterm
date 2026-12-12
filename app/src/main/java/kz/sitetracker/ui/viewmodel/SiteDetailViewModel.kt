package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.ConditionsRepository
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueItem
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.IssueStatus
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.User
import kz.sitetracker.data.toUserMessage
import kz.sitetracker.data.user

data class SiteDetailContent(
    val site: Site,
    val user: User?,
    val issues: List<IssueItem>,
    val weather: SiteConditions?,
    val offlineReason: String?
)

@OptIn(ExperimentalCoroutinesApi::class)
class SiteDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val sites: SiteRepository,
    private val issues: IssueRepository,
    private val conditions: ConditionsRepository,
    auth: AuthRepository,
    private val syncSoon: () -> Unit
) : ViewModel() {

    private val siteId: Int = checkNotNull(savedStateHandle["siteId"])

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val loadedOnce = MutableStateFlow(false)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _deleted = MutableStateFlow(false)
    /** True once the site was deleted from this screen, so the UI can leave it. */
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private val issueItems = auth.session.flatMapLatest { issues.observeForSite(siteId, it.user?.id) }

    val uiState: StateFlow<UiState<SiteDetailContent>> = combine(
        sites.observe(siteId),
        auth.session,
        issueItems,
        conditions.observe(siteId),
        combine(refreshing, refreshError, loadedOnce) { r, e, l -> Triple(r, e, l) }
    ) { site, session, items, weather, (isRefreshing, error, loaded) ->
        when {
            site != null -> UiState.Success(
                SiteDetailContent(site, session.user, items, weather, error),
                isRefreshing = isRefreshing
            )
            loaded && error == null -> UiState.Error("This site no longer exists.")
            error != null -> UiState.Error(error)
            else -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    init {
        refresh()
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                sites.refreshOne(siteId)
                issues.refreshSite(siteId)
                refreshError.value = null
                // Weather is a bonus here: its failure must not mark the whole screen as failed.
                try {
                    conditions.refresh(siteId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refreshError.value = e.toUserMessage()
            } finally {
                refreshing.value = false
                loadedOnce.value = true
            }
        }
    }

    fun deleteSite() = act("Site deleted") {
        sites.delete(siteId)
        _deleted.value = true
    }

    fun setIssueStatus(issue: Issue, status: IssueStatus) = act("Status changed to ${status.title}") {
        issues.update(issue, status = status)
    }

    fun deleteIssue(issue: Issue) = act("Issue deleted") { issues.delete(issue) }

    fun discardPending(localId: Long) = act(null) { issues.discardPending(localId) }

    fun retryPending(localId: Long) = act("Retrying…") {
        issues.retryPending(localId)
        syncSoon()
    }

    fun onMessageShown() = _message.update { null }

    private fun act(success: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) _message.value = success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.toUserMessage()
            }
        }
    }
}
