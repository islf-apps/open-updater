package com.openupdater.app.logic

import com.openupdater.app.model.GitHubAsset

object ApkAssetSelector {

    fun selectBestApk(assets: List<GitHubAsset>, isWearOsRepo: Boolean = false): GitHubAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        if (apks.size == 1) return apks.first()

        return apks.maxByOrNull { scoreAsset(it.name, isWearOsRepo) }
    }

    private fun scoreAsset(name: String, isWearOsRepo: Boolean): Int {
        val lower = name.lowercase()
        var score = 0

        if (!isWearOsRepo) {
            val mentionsWear = lower.contains("wear") || lower.contains("watch")
            val mentionsPhone = lower.contains("phone") || lower.contains("mobile")
            if (mentionsPhone) score += 50
            if (mentionsWear && !mentionsPhone) score -= 100
        } else {
            if (lower.contains("wear") || lower.contains("watch")) score += 30
        }

        if (lower.contains("universal") || lower.contains("arm64")) score += 10
        if (lower.contains("release")) score += 5
        if (lower.contains("debug")) score -= 40
        if (lower.contains("unsigned")) score -= 40

        return score
    }
}
