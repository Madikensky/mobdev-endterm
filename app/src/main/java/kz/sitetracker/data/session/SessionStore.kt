package kz.sitetracker.data.session

import android.content.Context

/** Where the login token lives between app launches. */
interface SessionStore {
    fun token(): String?
    fun saveToken(token: String)
    fun clear()

    /** When the last successful background sync finished (epoch millis), 0 if never. */
    fun lastSyncAt(): Long
    fun saveLastSyncAt(millis: Long)

    /** Whether we already asked the user to allow notifications (we ask once, then leave it to the profile screen). */
    fun notificationPromptShown(): Boolean
    fun saveNotificationPromptShown()
}

/**
 * App-private storage. Android backup is switched off in the manifest, so the token is not copied to the cloud.
 * (The token is a bearer credential: anyone who can read it can act as the user until it expires after 7 days.)
 */
class PrefsSessionStore(context: Context) : SessionStore {
    private val prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)

    override fun token(): String? = prefs.getString(KEY_TOKEN, null)
    override fun saveToken(token: String) = prefs.edit().putString(KEY_TOKEN, token).apply()
    override fun clear() = prefs.edit().remove(KEY_TOKEN).remove(KEY_LAST_SYNC).apply()

    override fun lastSyncAt(): Long = prefs.getLong(KEY_LAST_SYNC, 0L)
    override fun saveLastSyncAt(millis: Long) = prefs.edit().putLong(KEY_LAST_SYNC, millis).apply()

    override fun notificationPromptShown(): Boolean = prefs.getBoolean(KEY_PROMPTED, false)
    override fun saveNotificationPromptShown() = prefs.edit().putBoolean(KEY_PROMPTED, true).apply()

    private companion object {
        const val KEY_PROMPTED = "notification_prompt_shown"
        const val KEY_TOKEN = "token"
        const val KEY_LAST_SYNC = "last_sync_at"
    }
}
