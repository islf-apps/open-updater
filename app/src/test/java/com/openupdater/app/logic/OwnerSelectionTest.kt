package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerSelectionTest {

    @Test
    fun defaultsToDetectedUsernameWhenNothingConfigured() {
        assertEquals(
            listOf("octocat"),
            OwnerSelection.mergeDetected(
                currentOwners = emptyList(),
                detectedLogin = "octocat",
                detectedOrgs = listOf("my-org"),
                trackedReposEmpty = true,
            ),
        )
    }

    @Test
    fun keepsExistingOwnersAndRepos() {
        assertEquals(
            listOf("my-org"),
            OwnerSelection.mergeDetected(
                currentOwners = listOf("my-org"),
                detectedLogin = "octocat",
                detectedOrgs = listOf("other-org"),
                trackedReposEmpty = true,
            ),
        )
        assertEquals(
            emptyList<String>(),
            OwnerSelection.mergeDetected(
                currentOwners = emptyList(),
                detectedLogin = "octocat",
                detectedOrgs = emptyList(),
                trackedReposEmpty = false,
            ),
        )
    }

    @Test
    fun togglesDetectedOwnersAndDeduplicatesChoices() {
        assertEquals(
            listOf("octocat", "my-org"),
            OwnerSelection.detectedChoices("octocat", listOf("my-org", "Octocat")),
        )
        assertEquals(
            listOf("octocat", "my-org"),
            OwnerSelection.toggleOwner(listOf("octocat"), "my-org"),
        )
        assertEquals(
            listOf("octocat"),
            OwnerSelection.toggleOwner(listOf("octocat", "my-org"), "MY-ORG"),
        )
    }
}
