package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubTokenUrlsTest {

    @Test
    fun fineGrainedUrlOpensGitHubFineGrainedTokenCreation() {
        assertEquals(
            "https://github.com/settings/personal-access-tokens/new",
            GitHubTokenUrls.FINE_GRAINED,
        )
    }

    @Test
    fun classicUrlPrefillsRepoScopeAndOpenUpdaterDescription() {
        assertEquals(
            "https://github.com/settings/tokens/new?scopes=repo&description=Open+Updater",
            GitHubTokenUrls.CLASSIC,
        )
        assertTrue(GitHubTokenUrls.CLASSIC.contains("scopes=repo"))
        assertTrue(GitHubTokenUrls.CLASSIC.contains("description=Open+Updater"))
    }
}
