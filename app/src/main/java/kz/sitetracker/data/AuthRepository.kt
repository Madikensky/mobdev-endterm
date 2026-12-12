package kz.sitetracker.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kz.sitetracker.data.local.PendingIssueDao
import kz.sitetracker.data.local.ProfileDao
import kz.sitetracker.data.local.toDomain
import kz.sitetracker.data.local.toEntity
import kz.sitetracker.data.remote.LoginRequest
import kz.sitetracker.data.remote.SignupRequest
import kz.sitetracker.data.remote.SiteTrackerApi
import kz.sitetracker.data.remote.UpdateProfileRequest
import kz.sitetracker.data.session.SessionStore

/** Why the app went back to guest mode without the user asking for it. */
enum class SessionEvent { EXPIRED }

/**
 * Sign-up, sign-in, sign-out and the profile. The session survives restarts: the token is in [SessionStore]
 * and the user's profile is cached in Room, so the app starts signed-in even without a connection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepository(
    private val api: SiteTrackerApi,
    private val profileDao: ProfileDao,
    private val pendingDao: PendingIssueDao,
    private val store: SessionStore,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val token = MutableStateFlow(store.token())

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SessionEvent> = _events

    /** `null` only while the saved session is being read from disk at startup. */
    val session: StateFlow<Session?> = combine(token, profileDao.observe()) { token, profile ->
        if (token != null && profile != null) Session.Authenticated(profile.toDomain()) else Session.Guest
    }.stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun signUp(email: String, name: String, password: String): User {
        val response = api.signup(SignupRequest(email.trim(), name.trim(), password))
        return startSession(response.data, response.token)
    }

    suspend fun signIn(email: String, password: String): User {
        val response = api.login(LoginRequest(email.trim(), password))
        return startSession(response.data, response.token)
    }

    private suspend fun startSession(user: kz.sitetracker.data.remote.UserDto, newToken: String?): User {
        check(!newToken.isNullOrBlank()) { "The server did not return a login token." }
        store.saveToken(newToken)
        profileDao.upsert(user.toEntity(now()))
        token.value = newToken
        return user.toEntity(now()).toDomain()
    }

    /** Signs out even when the server cannot be reached; the token simply stops being used on this device. */
    suspend fun signOut() {
        runCatching { api.logout() }
        endSession()
    }

    /** Re-reads the profile from the server (pull-to-refresh on the profile screen, app start). */
    suspend fun refreshProfile(): User {
        val dto = api.me().data
        profileDao.upsert(dto.toEntity(now()))
        return dto.toEntity(now()).toDomain()
    }

    suspend fun updateName(name: String): User {
        val dto = api.updateProfile(UpdateProfileRequest(name = name.trim())).data
        profileDao.upsert(dto.toEntity(now()))
        return dto.toEntity(now()).toDomain()
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        api.updateProfile(UpdateProfileRequest(currentPassword = currentPassword, newPassword = newPassword))
    }

    suspend fun deleteAccount() {
        val user = session.value.user
        api.deleteAccount()
        if (user != null) pendingDao.deleteForAuthor(user.id)
        endSession()
    }

    /** Called when the server rejects the saved token (expired or revoked). Safe to call from any thread. */
    fun onTokenRejected() {
        if (token.value == null) return
        store.clear()
        token.value = null
        _events.tryEmit(SessionEvent.EXPIRED)
        scope.launch { profileDao.clear() }
    }

    private suspend fun endSession() {
        store.clear()
        token.value = null
        profileDao.clear()
    }
}
