package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.ReportResult
import kz.sitetracker.data.Severity
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.toUserMessage
import kz.sitetracker.data.user
import kz.sitetracker.ui.validateIssueDescription
import kz.sitetracker.ui.validateIssueTitle

data class IssueFormState(
    val siteName: String = "",
    val title: String = "",
    val description: String = "",
    val severity: Severity = Severity.MEDIUM,
    val showErrors: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val savedMessage: String? = null
) {
    val titleError get() = validateIssueTitle(title).takeIf { showErrors }
    val descriptionError get() = validateIssueDescription(description).takeIf { showErrors }
    val isValid get() = validateIssueTitle(title) == null && validateIssueDescription(description) == null
}

class IssueFormViewModel(
    savedStateHandle: SavedStateHandle,
    private val issues: IssueRepository,
    sites: SiteRepository,
    private val auth: AuthRepository,
    private val syncSoon: () -> Unit
) : ViewModel() {

    private val siteId: Int = checkNotNull(savedStateHandle["siteId"])

    private val _state = MutableStateFlow(IssueFormState())
    val state: StateFlow<IssueFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { sites.get(siteId)?.let { site -> _state.update { it.copy(siteName = site.name) } } }
    }

    fun onTitle(value: String) = _state.update { it.copy(title = value, error = null) }
    fun onDescription(value: String) = _state.update { it.copy(description = value, error = null) }
    fun onSeverity(value: Severity) = _state.update { it.copy(severity = value) }

    fun submit() {
        val current = _state.value
        if (current.saving) return
        if (!current.isValid) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        val user = auth.session.value.user
        if (user == null) {
            _state.update { it.copy(error = "Please sign in to report an issue.") }
            return
        }
        _state.update { it.copy(saving = true, error = null, showErrors = true) }
        viewModelScope.launch {
            try {
                val message = when (issues.report(user, siteId, current.title, current.description, current.severity)) {
                    is ReportResult.Sent -> "Issue reported"
                    is ReportResult.Queued -> {
                        // WorkManager waits for a connection and sends it by itself.
                        syncSoon()
                        "You are offline. The issue is saved and will be sent automatically."
                    }
                }
                _state.update { it.copy(saving = false, savedMessage = message) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.toUserMessage()) }
            }
        }
    }
}
