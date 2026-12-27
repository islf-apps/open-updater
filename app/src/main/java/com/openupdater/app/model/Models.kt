package com.openupdater.app.model

data class GitHubRepo(
    val owner: String,
    val name: String,
    val fullName: String,
    val description: String?,
    val isPrivate: Boolean,
    val htmlUrl: String,
)

data class GitHubAsset(
    val id: Long,
    val name: String,
    val apiUrl: String,
    val browserDownloadUrl: String,
    val sizeBytes: Long,
)

data class GitHubRelease(
    val tagName: String,
    val name: String?,
    val body: String?,
    val publishedAt: String?,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val assets: List<GitHubAsset>,
)

enum class AppUpdateStatus {
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    NOT_INSTALLED,
}

data class ManagedApp(
    val repoFullName: String,
    val owner: String,
    val repoName: String,
    val displayName: String,
    val description: String?,
    val isPrivate: Boolean,
    val packageName: String?,
    val installedVersionName: String?,
    val installedVersionCode: Long?,
    val latestTag: String,
    val latestVersionDisplay: String,
    val releaseName: String?,
    val releaseNotes: String?,
    val publishedAt: String?,
    val apkAsset: GitHubAsset,
    val status: AppUpdateStatus,
    val isSelf: Boolean,
)

sealed interface InstallState {
    data object Idle : InstallState
    data class Downloading(val progress: Float?) : InstallState
    data object Installing : InstallState
    data object WaitingForUser : InstallState
    data object Succeeded : InstallState
    data class Failed(val message: String) : InstallState
}

data class BatchUpdateState(
    val currentIndex: Int,
    val total: Int,
    val currentAppName: String,
    val succeededCount: Int,
    val failedApps: List<String>,
)

data class ConnectionTestResult(
    val login: String,
    val repoCount: Int,
    val orgs: List<String> = emptyList(),
)

data class InstalledAppOption(
    val packageName: String,
    val label: String,
    val versionName: String?,
)
