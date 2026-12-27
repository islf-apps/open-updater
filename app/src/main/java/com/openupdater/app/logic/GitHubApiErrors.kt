package com.openupdater.app.logic

object GitHubApiErrors {

    const val UNAUTHENTICATED_RATE_LIMIT_MESSAGE =
        "GitHub API rate limit exceeded for unauthenticated requests. " +
            "Add a Personal Access Token for higher limits, or wait and try again."

    const val AUTHENTICATED_RATE_LIMIT_MESSAGE =
        "GitHub API rate limit exceeded. Wait and try again."

    fun isRateLimited(statusCode: Int, remainingHeader: String?, message: String): Boolean {
        if (statusCode != 403 && statusCode != 429) return false
        if (remainingHeader == "0") return true
        val lower = message.lowercase()
        return lower.contains("rate limit") || lower.contains("secondary rate")
    }

    fun rateLimitMessage(authenticated: Boolean): String {
        return if (authenticated) AUTHENTICATED_RATE_LIMIT_MESSAGE else UNAUTHENTICATED_RATE_LIMIT_MESSAGE
    }

    fun httpErrorMessage(
        statusCode: Int,
        apiMessage: String,
        remainingHeader: String?,
        authenticated: Boolean,
    ): String {
        if (isRateLimited(statusCode, remainingHeader, apiMessage)) {
            return rateLimitMessage(authenticated)
        }
        val detail = apiMessage.ifBlank { "HTTP $statusCode" }
        return "GitHub API error ($statusCode): $detail"
    }
}
