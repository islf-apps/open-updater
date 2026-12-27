package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubApiErrorsTest {

    @Test
    fun detectsUnauthenticatedRateLimits() {
        assertTrue(GitHubApiErrors.isRateLimited(403, "0", "API rate limit exceeded"))
        assertTrue(GitHubApiErrors.isRateLimited(429, null, "You have exceeded a secondary rate limit"))
        assertFalse(GitHubApiErrors.isRateLimited(404, "0", "Not Found"))
        assertFalse(GitHubApiErrors.isRateLimited(403, "12", "Resource not accessible by integration"))
    }

    @Test
    fun usesClearUnauthenticatedRateLimitMessage() {
        assertEquals(
            GitHubApiErrors.UNAUTHENTICATED_RATE_LIMIT_MESSAGE,
            GitHubApiErrors.httpErrorMessage(
                statusCode = 403,
                apiMessage = "API rate limit exceeded for xxx.xxx.xxx.xxx.",
                remainingHeader = "0",
                authenticated = false,
            ),
        )
        assertTrue(
            GitHubApiErrors.UNAUTHENTICATED_RATE_LIMIT_MESSAGE.contains("Personal Access Token"),
        )
    }
}
