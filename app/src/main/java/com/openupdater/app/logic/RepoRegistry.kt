package com.openupdater.app.logic

import com.openupdater.app.model.ManagedApp

object RepoRegistry {

    const val SELF_PACKAGE_NAME = "com.openupdater.app"
    const val SELF_REPO_NAME = "open-updater"

    val DEFAULT_OWNERS: List<String> = emptyList()

    private val acronyms = setOf("adb", "ai", "ui", "api", "vpn", "sms", "gps")

    fun resolvePackageName(
        repoFullName: String,
        learnedMap: Map<String, String>,
    ): String? {
        val key = repoFullName.trim().lowercase()
        learnedMap.entries.firstOrNull { it.key.lowercase() == key }?.value?.let { return it }
        if (isSelfRepo(repoFullName)) {
            return SELF_PACKAGE_NAME
        }
        return null
    }

    fun isSelfRepo(repoFullName: String): Boolean {
        val repoName = repoFullName.trim().substringAfterLast('/').lowercase()
        return repoName == SELF_REPO_NAME
    }

    fun isSelfPackage(packageName: String?): Boolean {
        return packageName == SELF_PACKAGE_NAME
    }

    fun formatDisplayName(repoName: String): String {
        return repoName
            .split('-', '_')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                val lower = word.lowercase()
                if (lower in acronyms) {
                    lower.uppercase()
                } else {
                    lower.replaceFirstChar { it.uppercase() }
                }
            }
    }

    fun orderForBatchUpdate(apps: List<ManagedApp>): List<ManagedApp> {
        val (selfApps, otherApps) = apps.partition { it.isSelf }
        return otherApps + selfApps
    }
}
