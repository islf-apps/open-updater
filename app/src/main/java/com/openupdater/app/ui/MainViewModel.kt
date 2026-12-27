package com.openupdater.app.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.openupdater.app.data.GitHubClient
import com.openupdater.app.data.SecureSettingsStore
import com.openupdater.app.installer.ApkInstaller
import com.openupdater.app.installer.InstallCallbackEvent
import com.openupdater.app.installer.InstallEventBus
import com.openupdater.app.logic.ApkAssetSelector
import com.openupdater.app.logic.GitHubRepoParser
import com.openupdater.app.logic.HiddenRepos
import com.openupdater.app.logic.OwnerSelection
import com.openupdater.app.logic.RepoRegistry
import com.openupdater.app.logic.VersionComparator
import com.openupdater.app.model.AppUpdateStatus
import com.openupdater.app.model.BatchUpdateState
import com.openupdater.app.model.ConnectionTestResult
import com.openupdater.app.model.InstallState
import com.openupdater.app.model.InstalledAppOption
import com.openupdater.app.model.ManagedApp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

data class UiState(
    val tokenSaved: Boolean = false,
    val owners: List<String> = RepoRegistry.DEFAULT_OWNERS,
    val trackedRepos: List<String> = emptyList(),
    val hiddenRepos: Set<String> = emptySet(),
    val includePrereleases: Boolean = false,
    val canInstallPackages: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastCheckedAtMillis: Long? = null,
    val allApps: List<ManagedApp> = emptyList(),
    val installStates: Map<String, InstallState> = emptyMap(),
    val batchState: BatchUpdateState? = null,
    val pendingConfirmIntent: Intent? = null,
    val isTestingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestResult? = null,
    val connectionTestError: String? = null,
    val installedApps: List<InstalledAppOption> = emptyList(),
    val linkingRepoFullName: String? = null,
) {
    val setupComplete: Boolean
        get() = owners.isNotEmpty() || trackedRepos.isNotEmpty()

    val visibleApps: List<ManagedApp>
        get() = allApps.filterNot { HiddenRepos.isHidden(hiddenRepos, it.repoFullName) }

    val hiddenAppNames: List<String>
        get() = hiddenRepos.sorted()

    val updatesAvailable: List<ManagedApp>
        get() = visibleApps.filter { it.status == AppUpdateStatus.UPDATE_AVAILABLE }

    val upToDate: List<ManagedApp>
        get() = visibleApps.filter { it.status == AppUpdateStatus.UP_TO_DATE }

    val notInstalled: List<ManagedApp>
        get() = visibleApps.filter { it.status == AppUpdateStatus.NOT_INSTALLED }

    val isBatchRunning: Boolean
        get() = batchState != null
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SecureSettingsStore(application)
    private val github = GitHubClient()
    private val installer = ApkInstaller(application)

    private val _uiState = MutableStateFlow(
        UiState(
            tokenSaved = settings.getToken() != null,
            owners = settings.getOwners(),
            trackedRepos = settings.getTrackedRepos(),
            hiddenRepos = settings.getHiddenRepos(),
            includePrereleases = settings.getIncludePrereleases(),
            canInstallPackages = checkCanInstallPackages(),
        ),
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        if (settings.isSetupComplete()) {
            refreshApps()
        } else if (settings.getToken() != null) {
            detectIdentityAndDefaultOwner()
        }
    }

    fun refreshInstallPermission() {
        _uiState.update { it.copy(canInstallPackages = checkCanInstallPackages()) }
    }

    fun consumePendingConfirmIntent() {
        _uiState.update { it.copy(pendingConfirmIntent = null) }
    }

    fun testConnection(tokenInput: String) {
        val token = tokenInput.trim().ifEmpty { settings.getToken().orEmpty() }
        if (token.isBlank()) {
            _uiState.update {
                it.copy(
                    connectionTestResult = null,
                    connectionTestError = "Paste a GitHub Personal Access Token first.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    connectionTestResult = null,
                    connectionTestError = null,
                )
            }
            try {
                val result = github.testConnection(token)
                val defaultedOwners = OwnerSelection.mergeDetected(
                    currentOwners = settings.getOwners().ifEmpty { _uiState.value.owners },
                    detectedLogin = result.login,
                    detectedOrgs = result.orgs,
                    trackedReposEmpty = settings.getTrackedRepos().isEmpty() && _uiState.value.trackedRepos.isEmpty(),
                )
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestResult = result,
                        connectionTestError = null,
                        owners = if (it.owners.isEmpty() && it.trackedRepos.isEmpty()) defaultedOwners else it.owners,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestResult = null,
                        connectionTestError = e.message ?: "Connection test failed",
                    )
                }
            }
        }
    }

    fun saveSettings(
        tokenInput: String?,
        ownersInput: String,
        reposInput: String,
        includePrereleases: Boolean,
    ) {
        viewModelScope.launch {
            if (!tokenInput.isNullOrBlank()) {
                settings.saveToken(tokenInput)
            }

            val mixedOwners = GitHubRepoParser.parseMixedSources(ownersInput)
            val parsedRepos = (
                mixedOwners.second + GitHubRepoParser.parseRepos(reposInput)
                ).distinctBy { it.fullName.lowercase() }
            var parsedOwners = mixedOwners.first

            val token = settings.getToken()
            if (parsedOwners.isEmpty() && parsedRepos.isEmpty() && !token.isNullOrBlank()) {
                try {
                    val identity = github.fetchIdentity(token)
                    parsedOwners = OwnerSelection.mergeDetected(
                        currentOwners = emptyList(),
                        detectedLogin = identity.login,
                        detectedOrgs = identity.orgs,
                        trackedReposEmpty = true,
                    )
                    _uiState.update {
                        it.copy(
                            connectionTestResult = identity.copy(repoCount = it.connectionTestResult?.repoCount ?: 0),
                        )
                    }
                } catch (_: Exception) {
                    // Keep empty owners; the user can add them manually.
                }
            }

            settings.saveOwners(parsedOwners)
            settings.saveTrackedRepos(parsedRepos.map { it.fullName })
            settings.setIncludePrereleases(includePrereleases)

            _uiState.update {
                it.copy(
                    tokenSaved = settings.getToken() != null,
                    owners = settings.getOwners(),
                    trackedRepos = settings.getTrackedRepos(),
                    includePrereleases = includePrereleases,
                    connectionTestError = null,
                )
            }

            if (settings.isSetupComplete()) {
                refreshApps()
            }
        }
    }

    fun clearToken() {
        settings.clearToken()
        _uiState.update {
            it.copy(
                tokenSaved = false,
                connectionTestResult = null,
                connectionTestError = null,
            )
        }
        if (settings.isSetupComplete()) {
            refreshApps()
        } else {
            _uiState.update {
                it.copy(
                    allApps = emptyList(),
                    installStates = emptyMap(),
                    errorMessage = null,
                )
            }
        }
    }

    fun hideRepo(repoFullName: String) {
        settings.hideRepo(repoFullName)
        _uiState.update { it.copy(hiddenRepos = settings.getHiddenRepos()) }
    }

    fun unhideRepo(repoFullName: String) {
        settings.unhideRepo(repoFullName)
        _uiState.update { it.copy(hiddenRepos = settings.getHiddenRepos()) }
    }

    fun startLinkToInstalledApp(repoFullName: String) {
        _uiState.update {
            it.copy(
                linkingRepoFullName = repoFullName,
                installedApps = loadInstalledAppOptions(),
            )
        }
    }

    fun dismissLinkToInstalledApp() {
        _uiState.update { it.copy(linkingRepoFullName = null) }
    }

    fun linkRepoToInstalledApp(repoFullName: String, packageName: String) {
        settings.saveLearnedPackage(repoFullName, packageName)
        _uiState.update { it.copy(linkingRepoFullName = null) }
        reconcileInstalledVersions()
    }

    fun refreshApps() {
        if (!settings.isSetupComplete()) return
        val token = settings.getToken()
        val owners = settings.getOwners()
        val trackedRepos = settings.getTrackedRepos()
        val includePrereleases = settings.getIncludePrereleases()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    errorMessage = null,
                    canInstallPackages = checkCanInstallPackages(),
                    hiddenRepos = settings.getHiddenRepos(),
                )
            }
            try {
                val repos = github.listTrackedRepos(token, owners, trackedRepos)
                val learnedMap = settings.getLearnedPackageMap()
                val installedMap = loadInstalledPackages()
                val semaphore = Semaphore(6)

                val managed = coroutineScope {
                    repos.map { repo ->
                        async {
                            semaphore.withPermit {
                                val release = github.getLatestApkRelease(
                                    token = token,
                                    owner = repo.owner,
                                    repo = repo.name,
                                    includePrereleases = includePrereleases,
                                ) ?: return@withPermit null

                                val apk = ApkAssetSelector.selectBestApk(
                                    assets = release.assets,
                                ) ?: return@withPermit null

                                val pkg = RepoRegistry.resolvePackageName(repo.fullName, learnedMap)
                                val installed = pkg?.let { installedMap[it] }
                                val latestDisplay = VersionComparator.normalizeDisplay(release.tagName)
                                val installedVersion = installed?.versionName

                                val status = when {
                                    installed == null -> AppUpdateStatus.NOT_INSTALLED
                                    installedVersion.isNullOrBlank() -> AppUpdateStatus.UPDATE_AVAILABLE
                                    VersionComparator.isNewer(latestDisplay, installedVersion) -> AppUpdateStatus.UPDATE_AVAILABLE
                                    else -> AppUpdateStatus.UP_TO_DATE
                                }

                                ManagedApp(
                                    repoFullName = repo.fullName,
                                    owner = repo.owner,
                                    repoName = repo.name,
                                    displayName = RepoRegistry.formatDisplayName(repo.name),
                                    description = repo.description,
                                    isPrivate = repo.isPrivate,
                                    packageName = pkg,
                                    installedVersionName = installedVersion,
                                    installedVersionCode = installed?.let { getVersionCode(it) },
                                    latestTag = release.tagName,
                                    latestVersionDisplay = latestDisplay,
                                    releaseName = release.name,
                                    releaseNotes = release.body,
                                    publishedAt = release.publishedAt,
                                    apkAsset = apk,
                                    status = status,
                                    isSelf = RepoRegistry.isSelfPackage(pkg) || RepoRegistry.isSelfRepo(repo.fullName),
                                )
                            }
                        }
                    }.awaitAll().filterNotNull()
                }.sortedBy { it.displayName.lowercase() }

                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        allApps = managed,
                        lastCheckedAtMillis = System.currentTimeMillis(),
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        errorMessage = e.message ?: "Failed to scan GitHub repositories",
                    )
                }
            }
        }
    }

    fun installOrUpdateSingle(app: ManagedApp) {
        if (_uiState.value.isBatchRunning) return
        viewModelScope.launch {
            performDownloadAndInstall(app)
            reconcileInstalledVersions()
        }
    }

    fun updateAll() {
        if (_uiState.value.isBatchRunning) return
        val queue = RepoRegistry.orderForBatchUpdate(_uiState.value.updatesAvailable)
        if (queue.isEmpty()) return

        viewModelScope.launch {
            var succeeded = 0
            val failed = mutableListOf<String>()

            for ((index, app) in queue.withIndex()) {
                _uiState.update {
                    it.copy(
                        batchState = BatchUpdateState(
                            currentIndex = index + 1,
                            total = queue.size,
                            currentAppName = app.displayName,
                            succeededCount = succeeded,
                            failedApps = failed.toList(),
                        ),
                    )
                }

                val ok = performDownloadAndInstall(app)
                if (ok) {
                    succeeded++
                } else {
                    failed.add(app.displayName)
                }
                reconcileInstalledVersions()
            }

            _uiState.update { it.copy(batchState = null) }
            reconcileInstalledVersions()
        }
    }

    private fun detectIdentityAndDefaultOwner() {
        val token = settings.getToken() ?: return
        viewModelScope.launch {
            try {
                val identity = github.fetchIdentity(token)
                val owners = OwnerSelection.mergeDetected(
                    currentOwners = settings.getOwners(),
                    detectedLogin = identity.login,
                    detectedOrgs = identity.orgs,
                    trackedReposEmpty = settings.getTrackedRepos().isEmpty(),
                )
                if (owners.isNotEmpty()) {
                    settings.saveOwners(owners)
                    _uiState.update {
                        it.copy(
                            owners = settings.getOwners(),
                            connectionTestResult = identity,
                        )
                    }
                    refreshApps()
                }
            } catch (_: Exception) {
                // Leave setup incomplete so the user can add owners or repos.
            }
        }
    }

    private suspend fun performDownloadAndInstall(app: ManagedApp): Boolean {
        if (!checkCanInstallPackages()) {
            _uiState.update { it.copy(canInstallPackages = false) }
            setInstallState(app.repoFullName, InstallState.Failed("Allow 'Install unknown apps' first"))
            return false
        }

        val apkCacheDir = File(getApplication<Application>().cacheDir, "apks")
        val safeName = app.apkAsset.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(apkCacheDir, app.repoName + "_" + safeName)

        return try {
            setInstallState(app.repoFullName, InstallState.Downloading(0f))
            github.downloadApkAsset(
                token = settings.getToken(),
                assetApiUrl = app.apkAsset.apiUrl,
                destFile = destFile,
                onProgress = { progress ->
                    setInstallState(app.repoFullName, InstallState.Downloading(progress))
                },
                browserDownloadUrl = app.apkAsset.browserDownloadUrl,
            )

            setInstallState(app.repoFullName, InstallState.Installing)
            val started = installer.startInstallSession(
                apkFile = destFile,
                knownPackageName = app.packageName,
            )

            if (!started.archivePackageName.isNullOrBlank()) {
                settings.saveLearnedPackage(app.repoFullName, started.archivePackageName)
            }

            awaitSessionResult(app.repoFullName, started.sessionId)
        } catch (e: Exception) {
            setInstallState(app.repoFullName, InstallState.Failed(e.message ?: "Install error"))
            false
        } finally {
            destFile.delete()
        }
    }

    private suspend fun awaitSessionResult(repoFullName: String, sessionId: Int): Boolean {
        val finalResult = withTimeoutOrNull(180_000L) {
            var completed: Boolean? = null
            while (completed == null) {
                val event = InstallEventBus.events.first { it.sessionId == sessionId }
                when (event) {
                    is InstallCallbackEvent.PendingUserAction -> {
                        setInstallState(repoFullName, InstallState.WaitingForUser)
                        _uiState.update { it.copy(pendingConfirmIntent = event.confirmIntent) }
                    }

                    is InstallCallbackEvent.Success -> {
                        setInstallState(repoFullName, InstallState.Succeeded)
                        completed = true
                    }

                    is InstallCallbackEvent.Failure -> {
                        setInstallState(repoFullName, InstallState.Failed(event.message))
                        completed = false
                    }
                }
            }
            completed
        }

        if (finalResult == null) {
            setInstallState(repoFullName, InstallState.Failed("Timed out waiting for Android installer"))
            return false
        }
        return finalResult
    }

    private fun setInstallState(repoFullName: String, state: InstallState) {
        _uiState.update {
            it.copy(installStates = it.installStates + (repoFullName to state))
        }
    }

    private fun reconcileInstalledVersions() {
        val installedMap = loadInstalledPackages()
        val learnedMap = settings.getLearnedPackageMap()
        _uiState.update { state ->
            val updated = state.allApps.map { app ->
                val pkg = RepoRegistry.resolvePackageName(app.repoFullName, learnedMap) ?: app.packageName
                val installed = pkg?.let { installedMap[it] }
                val installedVersion = installed?.versionName
                val newStatus = when {
                    installed == null -> AppUpdateStatus.NOT_INSTALLED
                    installedVersion.isNullOrBlank() -> AppUpdateStatus.UPDATE_AVAILABLE
                    VersionComparator.isNewer(app.latestVersionDisplay, installedVersion) -> AppUpdateStatus.UPDATE_AVAILABLE
                    else -> AppUpdateStatus.UP_TO_DATE
                }
                app.copy(
                    packageName = pkg,
                    installedVersionName = installedVersion,
                    installedVersionCode = installed?.let { getVersionCode(it) },
                    status = newStatus,
                    isSelf = RepoRegistry.isSelfPackage(pkg) || RepoRegistry.isSelfRepo(app.repoFullName),
                )
            }
            state.copy(allApps = updated, canInstallPackages = checkCanInstallPackages())
        }
    }

    private fun checkCanInstallPackages(): Boolean {
        return getApplication<Application>().packageManager.canRequestPackageInstalls()
    }

    private fun loadInstalledPackages(): Map<String, PackageInfo> {
        val pm = getApplication<Application>().packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }
        return packages.associateBy { it.packageName }
    }

    private fun loadInstalledAppOptions(): List<InstalledAppOption> {
        val pm = getApplication<Application>().packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }
        val installedMap = loadInstalledPackages()
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.ifBlank { pkg } ?: pkg
                InstalledAppOption(
                    packageName = pkg,
                    label = label,
                    versionName = installedMap[pkg]?.versionName,
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun getVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }
}
