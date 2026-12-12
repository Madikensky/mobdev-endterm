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
import kz.sitetracker.data.SiteDraft
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.data.toUserMessage
import kz.sitetracker.ui.validateAddress
import kz.sitetracker.ui.validateCity
import kz.sitetracker.ui.validateSiteName

data class SiteFormState(
    val name: String = "",
    val address: String = "",
    val city: String = "",
    val status: SiteStatus = SiteStatus.ACTIVE,
    val showErrors: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false,
    /** Server or network problem from the last save attempt. */
    val error: String? = null,
    /** Set when the form is closed after a successful save; carries the text for the snackbar. */
    val savedMessage: String? = null
) {
    val nameError get() = validateSiteName(name).takeIf { showErrors }
    val addressError get() = validateAddress(address).takeIf { showErrors }
    val cityError get() = validateCity(city).takeIf { showErrors }
    val isValid get() = validateSiteName(name) == null && validateAddress(address) == null && validateCity(city) == null
}

class SiteFormViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: SiteRepository
) : ViewModel() {

    /** -1 means "add a new site". */
    private val siteId: Int = savedStateHandle["siteId"] ?: -1
    val isEdit: Boolean = siteId != -1

    private val _state = MutableStateFlow(SiteFormState(loading = isEdit))
    val state: StateFlow<SiteFormState> = _state.asStateFlow()

    init {
        if (isEdit) viewModelScope.launch {
            val site = repository.get(siteId)
            _state.update {
                if (site == null) it.copy(loading = false, error = "This site no longer exists.")
                else it.copy(
                    name = site.name,
                    address = site.address.orEmpty(),
                    city = site.city.orEmpty(),
                    status = site.status,
                    loading = false
                )
            }
        }
    }

    fun onName(value: String) = _state.update { it.copy(name = value, error = null) }
    fun onAddress(value: String) = _state.update { it.copy(address = value, error = null) }
    fun onCity(value: String) = _state.update { it.copy(city = value, error = null) }
    fun onStatus(value: SiteStatus) = _state.update { it.copy(status = value) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        if (!current.isValid) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        _state.update { it.copy(saving = true, error = null, showErrors = true) }
        viewModelScope.launch {
            val draft = SiteDraft(current.name, current.address, current.city, current.status)
            try {
                if (isEdit) repository.update(siteId, draft) else repository.create(draft)
                _state.update { it.copy(saving = false, savedMessage = if (isEdit) "Site updated" else "Site created") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.toUserMessage()) }
            }
        }
    }
}
