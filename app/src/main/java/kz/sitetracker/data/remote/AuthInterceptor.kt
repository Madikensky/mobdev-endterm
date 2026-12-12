package kz.sitetracker.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Marks every request as coming from the mobile client (so signup/login return the token in the body),
 * attaches the saved token, and reports a rejected token so the session can be ended.
 */
class AuthInterceptor(
    private val token: () -> String?,
    private val onSessionRejected: () -> Unit
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val saved = token()
        val request = chain.request().newBuilder()
            .header("X-Client", "mobile")
            .apply { if (saved != null) header("Authorization", "Bearer $saved") }
            .build()
        val response = chain.proceed(request)
        // 401 on a request that carried a token = expired or revoked session. Bad credentials at login
        // come back as 401 too, but without a token attached, so they never reach this branch.
        if (response.code == 401 && saved != null) onSessionRejected()
        return response
    }
}
