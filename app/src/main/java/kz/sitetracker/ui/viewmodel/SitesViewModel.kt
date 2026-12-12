package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.data.toUserMessage

data class SitesContent(
    val sites: List<Site>,
    val totalSites: Int,
    val query: String,
    val statusFilter: SiteStatus?,
    /** Set when the last refresh failed; the list then comes from the Room cache. */
    val offlineReason: String?
)

class SitesViewModel(
    private val repository: SiteRepository,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val statusFilter = MutableStateFlow<SiteStatus?>(null)
    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val loadedOnce = MutableStateFlow(false)

    private var refreshJob: Job? = null
    private var lastRefreshAt = 0L

    val uiState: StateFlow<UiState<SitesContent>> = combine(
        repository.observeAll(), query, statusFilter, refreshing, refreshError, loadedOnce
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val all = values[0] as List<Site>
        val q = (values[1] as String).trim()
        val filter = values[2] as SiteStatus?
        val isRefreshing = values[3] as Boolean
        val error = values[4] as String?
        val loaded = values[5] as Boolean
        when {
            all.isEmpty() && error != null -> UiState.Error(error)
            all.isEmpty() && !loaded -> UiState.Loading
            else -> UiState.Success(
                SitesContent(
                    sites = all.filter { site ->
                        (filter == null || site.status == filter) && (q.isEmpty() || site.matches(q))
                    },
                    totalSites = all.size,
                    query = query.value,
                    statusFilter = filter,
                    offlineReason = error
                ),
                isRefreshing = isRefreshing
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    init {
        refresh(force = true)
    }

    /** Called whenever the tab becomes visible: re-downloads only if the data is older than a minute. */
    fun refreshIfStale() = refresh(force = false)

    fun refreshNow() = refresh(force = true)

    private fun refresh(force: Boolean) {
        if (refreshJob?.isActive == true) return
        if (!force && now() - lastRefreshAt < STALE_AFTER_MS) return
        refreshJob = viewModelScope.launch {
            refreshing.value = true
            try {
                repository.refresh()
                lastRefreshAt = now()
                refreshError.value = null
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

    fun onQueryChange(value: String) = query.update { value }

    fun onStatusFilterChange(status: SiteStatus?) = statusFilter.update { status }

    private fun Site.matches(q: String): Boolean =
        name.contains(q, ignoreCase = true) ||
            (address?.contains(q, ignoreCase = true) == true) ||
            (city?.contains(q, ignoreCase = true) == true)

    private companion object {
        const val STALE_AFTER_MS = 60_000L
    }
}
