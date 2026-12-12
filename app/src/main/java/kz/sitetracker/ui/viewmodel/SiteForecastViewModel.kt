package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.sitetracker.data.ConditionsRepository
import kz.sitetracker.data.SiteConditions
import kz.sitetracker.data.toUserMessage

/** [offlineReason] is non-null when the shown forecast comes from the cache because the last refresh failed. */
data class ForecastContent(val conditions: SiteConditions, val offlineReason: String?)

class SiteForecastViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: ConditionsRepository
) : ViewModel() {

    private val siteId: Int = checkNotNull(savedStateHandle["siteId"])

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    val uiState: StateFlow<UiState<ForecastContent>> = combine(
        repository.observe(siteId),
        refreshing,
        refreshError
    ) { cached, isRefreshing, error ->
        when {
            cached != null -> UiState.Success(ForecastContent(cached, error), isRefreshing)
            error != null -> UiState.Error(error)
            else -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    init {
        refresh(force = false)
    }

    fun refreshIfStale() = refresh(force = false)

    fun refreshNow() = refresh(force = true)

    private fun refresh(force: Boolean) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshing.value = true
            try {
                repository.refresh(siteId, force)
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
