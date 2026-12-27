package com.openupdater.app.logic

import com.openupdater.app.model.GitHubAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkAssetSelectorTest {

    private fun asset(name: String) = GitHubAsset(
        id = name.hashCode().toLong(),
        name = name,
        apiUrl = "https://api.github.com/repos/test/app/releases/assets/1",
        browserDownloadUrl = "https://github.com/test/app/releases/download/v1/$name",
        sizeBytes = 1024L,
    )

    @Test
    fun returnsNullWhenNoApkPresent() {
        val result = ApkAssetSelector.selectBestApk(listOf(asset("checksums.txt"), asset("notes.md")))
        assertNull(result)
    }

    @Test
    fun prefersPhoneApkOverWearApkForPhoneRepos() {
        val assets = listOf(
            asset("SampleApp-wear-0.1.1.apk"),
            asset("SampleApp-phone-0.1.1.apk"),
        )
        val best = ApkAssetSelector.selectBestApk(assets, isWearOsRepo = false)
        assertEquals("SampleApp-phone-0.1.1.apk", best?.name)
    }

    @Test
    fun prefersWearApkWhenWearOsRepo() {
        val assets = listOf(
            asset("App-phone-1.0.apk"),
            asset("App-wear-1.0.apk"),
        )
        val best = ApkAssetSelector.selectBestApk(assets, isWearOsRepo = true)
        assertEquals("App-wear-1.0.apk", best?.name)
    }

    @Test
    fun avoidsDebugApkWhenReleaseApkExists() {
        val assets = listOf(
            asset("OpenUpdater-1.0.0-debug.apk"),
            asset("open-updater-1.0.0.apk"),
        )
        val best = ApkAssetSelector.selectBestApk(assets)
        assertEquals("open-updater-1.0.0.apk", best?.name)
    }
}
