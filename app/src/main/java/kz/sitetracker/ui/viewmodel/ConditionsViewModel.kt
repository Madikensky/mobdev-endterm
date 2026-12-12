package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.ConditionsRepository
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.WorkSafety
import kz.sitetracker.data.toUserMessage
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class ConditionsOverview(
    val sites: List<SiteConditions>,
    /** Oldest download time among the shown sites, i.e. how fresh the whole list really is. */
    val updatedAt: LocalDateTime?,
    /** Set when the last refresh failed and the list is served from the Room cache. */
    val offlineReason: String? = null,
    val totalSites: Int = sites.size,
    /** Sites that have neither coordinates nor a city, so no weather can be looked up for them. */
    val withoutLocation: Int = 0
) {
    fun count(safety: WorkSafety) = sites.count { it.current.safety == safety }
}

class ConditionsViewModel(
    private val repository: ConditionsRepository,
    siteRepository: SiteRepository
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val refreshedOnce = MutableStateFlow(false)

    private val _safetyFilter = MutableStateFlow<WorkSafety?>(null)
    val safetyFilter: StateFlow<WorkSafety?> = _safetyFilter.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var refreshJob: Job? = null

    /** Built from the Room cache, so it updates by itself whenever the database changes. */
    val uiState: StateFlow<UiState<ConditionsOverview>> = combine(
        repository.observeAll(),
        siteRepository.observeAll(),
        refreshing,
        refreshError,
        refreshedOnce
    ) { cached, sites, isRefreshing, error, once ->
        val noLocation = sites.count { !it.hasLocation }
        when {
            cached.isNotEmpty() -> UiState.Success(
                ConditionsOverview(
                    sites = cached,
                    updatedAt = cached.minOf { it.fetchedAt }.toLocalDateTime(),
                    offlineReason = error,
                    totalSites = sites.size,
                    withoutLocation = noLocation
                ),
                isRefreshing = isRefreshing
            )
            error != null -> UiState.Error(error)
            // Nothing to show and nothing to wait for: no sites yet, or none of them has a place on the map.
            sites.isEmpty() || sites.all { !it.hasLocation } ->
                UiState.Success(ConditionsOverview(emptyList(), null, totalSites = sites.size, withoutLocation = noLocation))
            once && !isRefreshing -> UiState.Success(ConditionsOverview(emptyList(), null, totalSites = sites.size, withoutLocation = noLocation))
            else -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    init {
        refresh(force = false)
    }

    /** Called whenever the screen becomes visible; the repository skips sites whose cache is still fresh. */
    fun refreshIfStale() = refresh(force = false)

    /** Manual refresh (button / pull-to-refresh / retry) always hits the network. */
    fun refreshNow() = refresh(force = true)

    private fun refresh(force: Boolean) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshing.value = true
            try {
                val result = repository.refreshAll(force)
                refreshError.value = null
                if (result.failed > 0) {
                    _message.value = "Updated ${result.refreshed} of ${result.refreshed + result.failed} sites"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refreshError.value = e.toUserMessage()
                _message.value = e.toUserMessage()
            } finally {
                refreshing.value = false
                refreshedOnce.value = true
            }
        }
    }

    fun onSafetyFilterChange(safety: WorkSafety?) = _safetyFilter.update { safety }

    fun onMessageShown() = _message.update { null }

    private fun Instant.toLocalDateTime(): LocalDateTime = LocalDateTime.ofInstant(this, ZoneId.systemDefault())
}
