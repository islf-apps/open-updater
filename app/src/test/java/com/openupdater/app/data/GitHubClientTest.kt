package com.openupdater.app.data

import com.openupdater.app.logic.GitHubApiErrors
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

class GitHubClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: GitHubClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GitHubClient(apiBase = server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun unauthenticatedRequestsOmitAuthorizationHeader() {
        val request = client.buildApiRequest(server.url("/repos/octocat/Hello-World").toString(), token = null)
        assertNull(request.header("Authorization"))
        assertEquals("application/vnd.github+json", request.header("Accept"))
    }

    @Test
    fun authenticatedRequestsIncludeBearerToken() {
        val request = client.buildApiRequest(server.url("/user").toString(), token = "ghp_example")
        assertEquals("Bearer ghp_example", request.header("Authorization"))
    }

    @Test
    fun listsPublicOwnerReposWithoutToken() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {
                    "name": "Hello-World",
                    "full_name": "octocat/Hello-World",
                    "private": false,
                    "html_url": "https://github.com/octocat/Hello-World",
                    "description": "Sample",
                    "owner": { "login": "octocat" }
                  }
                ]
                """.trimIndent(),
            ),
        )

        val repos = client.listTrackedRepos(
            token = null,
            owners = listOf("octocat"),
            trackedRepos = emptyList(),
        )

        assertEquals(1, repos.size)
        assertEquals("octocat/Hello-World", repos.first().fullName)

        val orgRequest = server.takeRequest()
        val userRequest = server.takeRequest()
        assertNull(orgRequest.getHeader("Authorization"))
        assertNull(userRequest.getHeader("Authorization"))
        assertTrue(orgRequest.path!!.contains("/orgs/octocat/repos"))
        assertTrue(userRequest.path!!.contains("/users/octocat/repos"))
    }

    @Test
    fun fetchesIndividualReposAndDeduplicatesWithOwners() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {
                    "name": "Hello-World",
                    "full_name": "octocat/Hello-World",
                    "private": false,
                    "html_url": "https://github.com/octocat/Hello-World",
                    "owner": { "login": "octocat" }
                  }
                ]
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "name": "Spoon-Knife",
                  "full_name": "octocat/Spoon-Knife",
                  "private": false,
                  "html_url": "https://github.com/octocat/Spoon-Knife",
                  "owner": { "login": "octocat" }
                }
                """.trimIndent(),
            ),
        )

        val repos = client.listTrackedRepos(
            token = null,
            owners = listOf("octocat"),
            trackedRepos = listOf(
                "https://github.com/octocat/Hello-World",
                "octocat/Spoon-Knife",
            ),
        )

        assertEquals(
            listOf("octocat/Hello-World", "octocat/Spoon-Knife"),
            repos.map { it.fullName },
        )
        assertEquals(3, server.requestCount)
    }

    @Test
    fun reportsUnauthenticatedRateLimitClearly() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setHeader("X-RateLimit-Remaining", "0")
                .setBody("""{"message":"API rate limit exceeded for 127.0.0.1."}"""),
        )

        try {
            client.listTrackedRepos(token = null, owners = listOf("octocat"), trackedRepos = emptyList())
            fail("Expected rate-limit error")
        } catch (e: IOException) {
            assertEquals(GitHubApiErrors.UNAUTHENTICATED_RATE_LIMIT_MESSAGE, e.message)
        }
    }

    @Test
    fun fetchIdentityReadsUsernameAndOrgs() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"login":"octocat"}"""))
        server.enqueue(MockResponse().setBody("""[{"login":"my-org"}]"""))

        val identity = client.fetchIdentity("ghp_example")
        assertEquals("octocat", identity.login)
        assertEquals(listOf("my-org"), identity.orgs)

        val userRequest = server.takeRequest()
        val orgsRequest = server.takeRequest()
        assertEquals("Bearer ghp_example", userRequest.getHeader("Authorization"))
        assertEquals("/user", userRequest.path)
        assertTrue(orgsRequest.path!!.startsWith("/user/orgs"))
    }
}
