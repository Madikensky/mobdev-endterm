package kz.sitetracker.ui

const val MAX_SITE_NAME = 100
const val MAX_ADDRESS = 200
const val MAX_CITY = 100
const val MAX_ISSUE_TITLE = 120
const val MAX_ISSUE_DESCRIPTION = 1000
const val MAX_PERSON_NAME = 100
const val MIN_PASSWORD = 8
const val MAX_PASSWORD = 128

// All validators return an error message, or null when the value is fine. The server validates again;
// these exist so the user gets feedback before sending anything.

private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

fun validateEmail(text: String): String? {
    val value = text.trim()
    return when {
        value.isEmpty() -> "Email is required"
        value.length > 255 || !EMAIL.matches(value) -> "Enter a valid email address"
        else -> null
    }
}

fun validatePersonName(text: String): String? {
    val value = text.trim()
    return when {
        value.isEmpty() -> "Name is required"
        value.length > MAX_PERSON_NAME -> "At most $MAX_PERSON_NAME characters"
        else -> null
    }
}

fun validatePassword(text: String): String? = when {
    text.isEmpty() -> "Password is required"
    text.length < MIN_PASSWORD -> "At least $MIN_PASSWORD characters"
    text.length > MAX_PASSWORD -> "At most $MAX_PASSWORD characters"
    else -> null
}

fun validatePasswordConfirmation(password: String, confirmation: String): String? = when {
    confirmation.isEmpty() -> "Repeat the password"
    password != confirmation -> "Passwords do not match"
    else -> null
}

fun validateSiteName(text: String): String? {
    val value = text.trim()
    return when {
        value.isEmpty() -> "Name is required"
        value.length < 3 -> "At least 3 characters"
        value.length > MAX_SITE_NAME -> "At most $MAX_SITE_NAME characters"
        else -> null
    }
}

fun validateAddress(text: String): String? =
    if (text.trim().length > MAX_ADDRESS) "At most $MAX_ADDRESS characters" else null

fun validateCity(text: String): String? =
    if (text.trim().length > MAX_CITY) "At most $MAX_CITY characters" else null

fun validateIssueTitle(text: String): String? {
    val value = text.trim()
    return when {
        value.isEmpty() -> "Title is required"
        value.length < 3 -> "At least 3 characters"
        value.length > MAX_ISSUE_TITLE -> "At most $MAX_ISSUE_TITLE characters"
        else -> null
    }
}

fun validateIssueDescription(text: String): String? =
    if (text.trim().length > MAX_ISSUE_DESCRIPTION) "At most $MAX_ISSUE_DESCRIPTION characters" else null
