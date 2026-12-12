package kz.sitetracker.data

import kotlinx.serialization.SerializationException
import kz.sitetracker.data.remote.ApiErrorDto
import kz.sitetracker.data.remote.ApiErrorEnvelope
import kz.sitetracker.data.remote.NetworkModule
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

fun Throwable.toUserMessage(): String = when (this) {
    is SocketTimeoutException -> "The server is taking too long to respond. Try again."
    is UnknownHostException -> "No internet connection. Check your network and try again."
    is IOException -> "Network error: ${message ?: "connection failed"}."
    is HttpException -> httpMessage()
    is SerializationException, is IllegalArgumentException -> "Received unexpected data from the server."
    is SiteNotFoundException -> message ?: "Site not found."
    is NoLocationException -> message ?: "This site has no location."
    is IllegalStateException -> message ?: "Something went wrong."
    else -> "Something went wrong: ${message ?: javaClass.simpleName}"
}

private fun HttpException.httpMessage(): String {
    // peek() leaves the body unread: the same exception may be turned into a message more than once.
    val body = runCatching { response()?.errorBody()?.source()?.peek()?.readUtf8() }.getOrNull()

    // Our own backend: { "error": { "message", "details": [{ "field", "message" }] } }
    val apiError = body?.let {
        runCatching { NetworkModule.json.decodeFromString<ApiErrorEnvelope>(it).error }.getOrNull()
    }
    if (apiError != null) {
        val details = apiError.details.joinToString("; ") { d ->
            if (d.field.isNullOrBlank()) d.message else "${d.field}: ${d.message}"
        }
        return if (details.isBlank()) apiError.message else "${apiError.message} ($details)"
    }

    // Open-Meteo: { "error": true, "reason": "..." }
    val reason = body?.let {
        runCatching { NetworkModule.json.decodeFromString<ApiErrorDto>(it).reason }.getOrNull()
    }
    return when {
        !reason.isNullOrBlank() -> "Server rejected the request (${code()}): $reason"
        code() == 429 -> "Too many requests. Please wait a minute and try again."
        code() == 401 -> "Please sign in to continue."
        code() == 403 -> "You don't have permission to do that."
        code() == 404 -> "Not found."
        code() in 500..599 -> "The server is unavailable (${code()}). Try again later."
        else -> "Request failed with HTTP ${code()}."
    }
}
