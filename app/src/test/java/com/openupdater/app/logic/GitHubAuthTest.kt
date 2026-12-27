package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAuthTest {

    @Test
    fun omitsAuthorizationWhenTokenMissing() {
        assertNull(GitHubAuth.authorizationHeader(null))
        assertNull(GitHubAuth.authorizationHeader(""))
        assertNull(GitHubAuth.authorizationHeader("   "))
        assertFalse(GitHubAuth.isAuthenticated(null))
        assertFalse(GitHubAuth.isAuthenticated(" "))
    }

    @Test
    fun buildsBearerHeaderWhenTokenPresent() {
        assertEquals("Bearer ghp_example", GitHubAuth.authorizationHeader(" ghp_example "))
        assertTrue(GitHubAuth.isAuthenticated("ghp_example"))
    }
}
