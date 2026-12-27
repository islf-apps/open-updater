package com.openupdater.app.logic

import com.openupdater.app.model.AppUpdateStatus
import com.openupdater.app.model.GitHubAsset
import com.openupdater.app.model.ManagedApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoRegistryTest {

    @Test
    fun defaultOwnersAreEmpty() {
        assertTrue(RepoRegistry.DEFAULT_OWNERS.isEmpty())
    }

    @Test
    fun resolvesLearnedPackagesCaseInsensitively() {
        assertEquals(
            "com.example.newapp",
            RepoRegistry.resolvePackageName(
                "ExampleOrg/Brand-New-App",
                mapOf("exampleorg/brand-new-app" to "com.example.newapp"),
            ),
        )
        assertEquals(
            "com.example.other",
            RepoRegistry.resolvePackageName(
                "octocat/sample-app",
                mapOf("Octocat/Sample-App" to "com.example.other"),
            ),
        )
    }

    @Test
    fun detectsSelfWithoutHardcodedOwners() {
        assertEquals(
            RepoRegistry.SELF_PACKAGE_NAME,
            RepoRegistry.resolvePackageName("octocat/open-updater", emptyMap()),
        )
        assertEquals(
            RepoRegistry.SELF_PACKAGE_NAME,
            RepoRegistry.resolvePackageName("my-org/Open-Updater", emptyMap()),
        )
        assertTrue(RepoRegistry.isSelfRepo("another-user/open-updater"))
        assertFalse(RepoRegistry.isSelfRepo("octocat/sample-app"))
        assertNull(RepoRegistry.resolvePackageName("octocat/sample-app", emptyMap()))
    }

    @Test
    fun learnedMappingWinsOverSelfRepoName() {
        assertEquals(
            "com.example.custom",
            RepoRegistry.resolvePackageName(
                "octocat/open-updater",
                mapOf("octocat/open-updater" to "com.example.custom"),
            ),
        )
    }

    @Test
    fun formatsDisplayNamesCleanly() {
        assertEquals("Open Updater", RepoRegistry.formatDisplayName("open-updater"))
        assertEquals("Sample ADB", RepoRegistry.formatDisplayName("sample-adb"))
        assertEquals("Hello World App", RepoRegistry.formatDisplayName("Hello-World-App"))
    }

    @Test
    fun ordersSelfUpdateLastInBatch() {
        val dummyAsset = GitHubAsset(1L, "app.apk", "https://api.github.com/a", "https://github.com/a", 10L)
        fun fakeApp(name: String, isSelf: Boolean) = ManagedApp(
            repoFullName = "octocat/$name",
            owner = "octocat",
            repoName = name,
            displayName = name,
            description = null,
            isPrivate = false,
            packageName = if (isSelf) RepoRegistry.SELF_PACKAGE_NAME else "com.test.$name",
            installedVersionName = "1.0.0",
            installedVersionCode = 1L,
            latestTag = "v1.1.0",
            latestVersionDisplay = "1.1.0",
            releaseName = null,
            releaseNotes = null,
            publishedAt = null,
            apkAsset = dummyAsset,
            status = AppUpdateStatus.UPDATE_AVAILABLE,
            isSelf = isSelf,
        )

        val ordered = RepoRegistry.orderForBatchUpdate(
            listOf(fakeApp("open-updater", true), fakeApp("sample-notes", false), fakeApp("sample-mail", false)),
        )
        assertEquals(listOf("sample-notes", "sample-mail", "open-updater"), ordered.map { it.repoName })
    }
}
