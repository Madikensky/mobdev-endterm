package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.PendingIssue
import kz.sitetracker.data.Session
import kz.sitetracker.data.toUserMessage
import kz.sitetracker.data.user
import kz.sitetracker.sync.SyncCoordinator
import kz.sitetracker.ui.validatePassword
import kz.sitetracker.ui.validatePasswordConfirmation
import kz.sitetracker.ui.validatePersonName

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    private val auth: AuthRepository,
    private val issues: IssueRepository,
    private val coordinator: SyncCoordinator,
    private val syncSoon: () -> Unit
) : ViewModel() {

    val session: StateFlow<Session?> = auth.session

    val pending: StateFlow<List<PendingIssue>> = auth.session
        .flatMapLatest { s -> s.user?.let { issues.observePending(it.id) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refreshProfile()
    }

    /** Fetches the profile from the server; offline, the saved copy stays on screen and the user is told. */
    fun refreshProfile() {
        if (auth.session.value.user == null) return
        viewModelScope.launch {
            try {
                auth.refreshProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not refresh your profile: ${e.toUserMessage()}"
            }
        }
    }

    /** [onResult] gets an error text, or null when the name was saved. */
    fun updateName(name: String, onResult: (String?) -> Unit) {
        validatePersonName(name)?.let { return onResult(it) }
        viewModelScope.launch {
            try {
                auth.updateName(name)
                _message.value = "Name updated"
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.toUserMessage())
            }
        }
    }

    fun changePassword(current: String, new: String, confirmation: String, onResult: (String?) -> Unit) {
        if (current.isEmpty()) return onResult("Enter your current password")
        (validatePassword(new) ?: validatePasswordConfirmation(new, confirmation))?.let { return onResult(it) }
        viewModelScope.launch {
            try {
                auth.changePassword(current, new)
                _message.value = "Password changed"
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.toUserMessage())
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    fun deleteAccount(onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                auth.deleteAccount()
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.toUserMessage())
            }
        }
    }

    /** Runs the same sync the background worker runs, and reports what it did. */
    fun syncNow() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            try {
                val report = coordinator.run()
                _message.value = when {
                    report == null -> "Sign in to sync."
                    report.sent > 0 -> "Synced. Sent ${report.sent} offline report(s)."
                    report.failedSends > 0 -> "Synced, but ${report.failedSends} report(s) were refused by the server."
                    else -> "Everything is up to date."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Sync failed: ${e.toUserMessage()}"
            } finally {
                _syncing.value = false
            }
        }
    }

    fun retryPending(localId: Long) {
        viewModelScope.launch {
            issues.retryPending(localId)
            syncSoon()
            _message.value = "Retrying…"
        }
    }

    fun discardPending(localId: Long) {
        viewModelScope.launch { issues.discardPending(localId) }
    }

    fun onMessageShown() = _message.update { null }
}
