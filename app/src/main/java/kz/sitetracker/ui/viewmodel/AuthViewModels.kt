package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.toUserMessage
import kz.sitetracker.ui.validateEmail
import kz.sitetracker.ui.validatePassword
import kz.sitetracker.ui.validatePasswordConfirmation
import kz.sitetracker.ui.validatePersonName

data class LoginState(
    val email: String = "",
    val password: String = "",
    val showErrors: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val done: Boolean = false
) {
    val emailError get() = validateEmail(email).takeIf { showErrors }
    // At login only presence matters: the server decides whether the password is right.
    val passwordError get() = if (showErrors && password.isEmpty()) "Password is required" else null
    val isValid get() = validateEmail(email) == null && password.isNotEmpty()
}

class LoginViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoginState())
    val state: StateFlow<LoginState> = _state.asStateFlow()

    fun onEmail(v: String) = _state.update { it.copy(email = v, error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        if (!s.isValid) { _state.update { it.copy(showErrors = true) }; return }
        _state.update { it.copy(busy = true, error = null, showErrors = true) }
        viewModelScope.launch {
            try {
                auth.signIn(s.email, s.password)
                _state.update { it.copy(busy = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.toUserMessage()) }
            }
        }
    }
}

data class SignupState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmation: String = "",
    val showErrors: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val done: Boolean = false
) {
    val nameError get() = validatePersonName(name).takeIf { showErrors }
    val emailError get() = validateEmail(email).takeIf { showErrors }
    val passwordError get() = validatePassword(password).takeIf { showErrors }
    val confirmationError get() = validatePasswordConfirmation(password, confirmation).takeIf { showErrors }
    val isValid get() = validatePersonName(name) == null && validateEmail(email) == null &&
        validatePassword(password) == null && validatePasswordConfirmation(password, confirmation) == null
}

class SignupViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(SignupState())
    val state: StateFlow<SignupState> = _state.asStateFlow()

    fun onName(v: String) = _state.update { it.copy(name = v, error = null) }
    fun onEmail(v: String) = _state.update { it.copy(email = v, error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }
    fun onConfirmation(v: String) = _state.update { it.copy(confirmation = v, error = null) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        if (!s.isValid) { _state.update { it.copy(showErrors = true) }; return }
        _state.update { it.copy(busy = true, error = null, showErrors = true) }
        viewModelScope.launch {
            try {
                auth.signUp(s.email, s.name, s.password)
                _state.update { it.copy(busy = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.toUserMessage()) }
            }
        }
    }
}
