package com.openupdater.app.logic

/**
 * Builds GitHub Authorization header values.
 *
 * Unauthenticated public API requests omit the header entirely.
 */
object GitHubAuth {

    fun authorizationHeader(token: String?): String? {
        val trimmed = token?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return "Bearer $trimmed"
    }

    fun isAuthenticated(token: String?): Boolean = authorizationHeader(token) != null
}
