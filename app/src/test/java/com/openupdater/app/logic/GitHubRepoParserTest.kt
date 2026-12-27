package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubRepoParserTest {

    @Test
    fun parsesOwnerRepoSlug() {
        val parsed = GitHubRepoParser.parseRepo("octocat/Hello-World")
        assertEquals("octocat", parsed?.owner)
        assertEquals("Hello-World", parsed?.name)
        assertEquals("octocat/Hello-World", parsed?.fullName)
    }

    @Test
    fun parsesGitHubUrls() {
        assertEquals(
            "octocat/Hello-World",
            GitHubRepoParser.parseRepo("https://github.com/octocat/Hello-World")?.fullName,
        )
        assertEquals(
            "octocat/Hello-World",
            GitHubRepoParser.parseRepo("https://github.com/octocat/Hello-World.git")?.fullName,
        )
        assertEquals(
            "my-org/sample-app",
            GitHubRepoParser.parseRepo("http://www.github.com/my-org/sample-app/releases")?.fullName,
        )
        assertEquals(
            "octocat/Hello-World",
            GitHubRepoParser.parseRepo("github.com/octocat/Hello-World/")?.fullName,
        )
    }

    @Test
    fun rejectsInvalidRepoReferences() {
        assertNull(GitHubRepoParser.parseRepo("octocat"))
        assertNull(GitHubRepoParser.parseRepo("https://github.com/octocat"))
        assertNull(GitHubRepoParser.parseRepo(""))
        assertNull(GitHubRepoParser.parseOwner("octocat/Hello-World"))
        assertEquals("octocat", GitHubRepoParser.parseOwner("octocat"))
        assertEquals("my-org", GitHubRepoParser.parseOwner("my-org"))
    }

    @Test
    fun parsesCommaSeparatedOwnersAndRepos() {
        assertEquals(
            listOf("octocat", "my-org"),
            GitHubRepoParser.parseOwners("octocat, my-org, octocat"),
        )
        assertEquals(
            listOf("octocat/Hello-World", "my-org/sample-app"),
            GitHubRepoParser.parseRepos(
                "octocat/Hello-World, https://github.com/my-org/sample-app",
            ).map { it.fullName },
        )
    }

    @Test
    fun splitsMixedOwnerAndRepoInput() {
        val (owners, repos) = GitHubRepoParser.parseMixedSources(
            "octocat, my-org/sample-app, https://github.com/octocat/Hello-World",
        )
        assertEquals(listOf("octocat"), owners)
        assertEquals(listOf("my-org/sample-app", "octocat/Hello-World"), repos.map { it.fullName })
        assertTrue(GitHubRepoParser.looksLikeRepoReference("octocat/Hello-World"))
    }
}
