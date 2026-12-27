package com.openupdater.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.openupdater.app.BuildConfig
import com.openupdater.app.browser.GitHubTokenLauncher
import com.openupdater.app.installer.PlayProtectLauncher
import com.openupdater.app.logic.OwnerSelection
import com.openupdater.app.model.AppUpdateStatus
import com.openupdater.app.model.BatchUpdateState
import com.openupdater.app.model.InstallState
import com.openupdater.app.model.InstalledAppOption
import com.openupdater.app.model.ManagedApp

@Composable
fun OpenUpdaterTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !dark -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenUpdaterScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Open Updater", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (state.setupComplete) {
                        IconButton(
                            onClick = { viewModel.refreshApps() },
                            enabled = !state.isRefreshing && !state.isBatchRunning,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!state.setupComplete) {
                OnboardingView(
                    state = state,
                    onTest = { token -> viewModel.testConnection(token) },
                    onSave = { token, owners, repos ->
                        viewModel.saveSettings(
                            tokenInput = token,
                            ownersInput = owners,
                            reposInput = repos,
                            includePrereleases = state.includePrereleases,
                        )
                    },
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.refreshApps() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (!state.canInstallPackages) {
                            item(key = "install-permission-banner") {
                                PermissionBanner(
                                    onOpenSettings = {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                        context.startActivity(intent)
                                    },
                                )
                            }
                        }

                        state.errorMessage?.let { error ->
                            item(key = "error-banner") {
                                ErrorBanner(error = error, onRetry = { viewModel.refreshApps() })
                            }
                        }

                        state.batchState?.let { batch ->
                            item(key = "batch-progress") {
                                BatchProgressCard(batch = batch)
                            }
                        }

                        if (state.updatesAvailable.isNotEmpty() && !state.isBatchRunning) {
                            item(key = "update-all-cta") {
                                UpdateAllCard(
                                    count = state.updatesAvailable.size,
                                    enabled = state.canInstallPackages,
                                    onUpdateAll = { viewModel.updateAll() },
                                )
                            }
                        }

                        item(key = "filter-row") {
                            Text(
                                text = "${state.visibleApps.size} apps found",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (state.updatesAvailable.isNotEmpty()) {
                            item(key = "header-updates") {
                                SectionHeader("Updates Available (${state.updatesAvailable.size})")
                            }
                            items(state.updatesAvailable, key = { "upd-${it.repoFullName}" }) { app ->
                                AppRowCard(
                                    app = app,
                                    installState = state.installStates[app.repoFullName] ?: InstallState.Idle,
                                    actionEnabled = !state.isBatchRunning && state.canInstallPackages,
                                    onAction = { viewModel.installOrUpdateSingle(app) },
                                    onHide = { viewModel.hideRepo(app.repoFullName) },
                                    onLink = { viewModel.startLinkToInstalledApp(app.repoFullName) },
                                )
                            }
                        }

                        if (state.upToDate.isNotEmpty()) {
                            item(key = "header-uptodate") {
                                SectionHeader("Up to Date (${state.upToDate.size})")
                            }
                            items(state.upToDate, key = { "cur-${it.repoFullName}" }) { app ->
                                AppRowCard(
                                    app = app,
                                    installState = state.installStates[app.repoFullName] ?: InstallState.Idle,
                                    actionEnabled = !state.isBatchRunning && state.canInstallPackages,
                                    onAction = { viewModel.installOrUpdateSingle(app) },
                                    onHide = { viewModel.hideRepo(app.repoFullName) },
                                    onLink = { viewModel.startLinkToInstalledApp(app.repoFullName) },
                                )
                            }
                        }

                        if (state.notInstalled.isNotEmpty()) {
                            item(key = "header-notinstalled") {
                                SectionHeader("Not Installed (${state.notInstalled.size})")
                            }
                            items(state.notInstalled, key = { "new-${it.repoFullName}" }) { app ->
                                AppRowCard(
                                    app = app,
                                    installState = state.installStates[app.repoFullName] ?: InstallState.Idle,
                                    actionEnabled = !state.isBatchRunning && state.canInstallPackages,
                                    onAction = { viewModel.installOrUpdateSingle(app) },
                                    onHide = { viewModel.hideRepo(app.repoFullName) },
                                    onLink = { viewModel.startLinkToInstalledApp(app.repoFullName) },
                                )
                            }
                        }

                        if (!state.isRefreshing && state.visibleApps.isEmpty() && state.errorMessage == null) {
                            item(key = "empty-state") {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(20.dp)) {
                                        Text(
                                            text = "No APK releases found",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Add GitHub owners or individual repositories in Settings. A token is optional for public repos, and required for private repos.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            state = state,
            onDismiss = { showSettings = false },
            onTest = { token -> viewModel.testConnection(token) },
            onSave = { token, owners, repos, prereleases ->
                viewModel.saveSettings(token, owners, repos, prereleases)
                showSettings = false
            },
            onClearToken = {
                viewModel.clearToken()
            },
            onUnhide = { viewModel.unhideRepo(it) },
        )
    }

    state.linkingRepoFullName?.let { repoFullName ->
        LinkInstalledAppDialog(
            repoFullName = repoFullName,
            apps = state.installedApps,
            onDismiss = { viewModel.dismissLinkToInstalledApp() },
            onSelect = { option -> viewModel.linkRepoToInstalledApp(repoFullName, option.packageName) },
        )
    }
}

@Composable
private fun OnboardingView(
    state: UiState,
    onTest: (String) -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var tokenText by remember { mutableStateOf("") }
    var ownersText by remember { mutableStateOf(state.owners.joinToString(", ")) }
    var reposText by remember { mutableStateOf(state.trackedRepos.joinToString(", ")) }

    LaunchedEffect(state.owners) {
        if (ownersText.isBlank() && state.owners.isNotEmpty()) {
            ownersText = state.owners.joinToString(", ")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Connect to GitHub",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Track public GitHub owners or individual repositories without a token. Add a Fine-Grained Personal Access Token with Contents (Read-only) and Metadata (Read-only) for private repos and higher API rate limits. Tokens are stored encrypted on this phone using Android Keystore.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        PlayProtectSetupCard()

        OutlinedTextField(
            value = tokenText,
            onValueChange = { tokenText = it },
            label = { Text("GitHub Personal Access Token (optional)") },
            placeholder = { Text("github_pat_... or ghp_...") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        GitHubTokenCreateSection()

        OutlinedTextField(
            value = ownersText,
            onValueChange = { ownersText = it },
            label = { Text("GitHub Owners (comma-separated)") },
            placeholder = { Text("octocat, my-org") },
            supportingText = { Text("Users or orgs to scan for APK releases. Example: octocat, my-org") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = reposText,
            onValueChange = { reposText = it },
            label = { Text("Individual repositories (optional)") },
            placeholder = { Text("octocat/Hello-World") },
            supportingText = { Text("owner/repo or a GitHub URL, comma-separated") },
            modifier = Modifier.fillMaxWidth(),
        )

        DetectedOwnerChips(
            state = state,
            ownersText = ownersText,
            onOwnersTextChange = { ownersText = it },
        )

        state.connectionTestResult?.let { res ->
            Text(
                text = "Connected as @${res.login} (${res.repoCount} accessible repos)",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
        state.connectionTestError?.let { err ->
            Text(
                text = err,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { onTest(tokenText) },
                enabled = !state.isTestingConnection && tokenText.isNotBlank(),
            ) {
                if (state.isTestingConnection) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Test Connection")
            }

            Button(
                onClick = { onSave(tokenText, ownersText, reposText) },
                enabled = tokenText.isNotBlank() || ownersText.isNotBlank() || reposText.isNotBlank(),
            ) {
                Text(if (tokenText.isBlank()) "Continue without token" else "Save & Scan")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetectedOwnerChips(
    state: UiState,
    ownersText: String,
    onOwnersTextChange: (String) -> Unit,
) {
    val result = state.connectionTestResult ?: return
    val choices = OwnerSelection.detectedChoices(result.login, result.orgs)
    if (choices.isEmpty()) return

    val selected = ownersText.split(',', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Detected GitHub accounts",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Tap a username or organization to add it as a tracked owner.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.forEach { owner ->
                val isSelected = selected.any { it.equals(owner, ignoreCase = true) }
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val next = OwnerSelection.toggleOwner(selected, owner)
                        onOwnersTextChange(next.joinToString(", "))
                    },
                    label = { Text(owner) },
                )
            }
        }
    }
}

@Composable
private fun GitHubTokenCreateSection(compact: Boolean = false) {
    val context = LocalContext.current
    val bodyStyle = if (compact) {
        MaterialTheme.typography.bodySmall
    } else {
        MaterialTheme.typography.bodyMedium
    }
    val titleStyle = if (compact) {
        MaterialTheme.typography.titleSmall
    } else {
        MaterialTheme.typography.titleMedium
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        Text(
            text = "Create a GitHub token",
            style = titleStyle,
            fontWeight = FontWeight.SemiBold,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Fine-grained PAT (recommended)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Select your repositories, set Contents: Read-only (Metadata: Read-only is checked automatically), then generate and paste the token back here.",
                style = bodyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { GitHubTokenLauncher.openFineGrained(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Create Fine-grained PAT")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Classic PAT (easy one-click setup)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Opens GitHub with the name Open Updater and the repo scope already filled in. This grants broader access than Open Updater needs.",
                style = bodyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { GitHubTokenLauncher.openClassic(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Create Classic PAT")
            }
        }
    }
}

@Composable
private fun PlayProtectSetupCard() {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Google Play Protect (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "You can skip this and continue GitHub setup.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Text(
                text = "Google Play Protect may prompt or block sideloaded GitHub APKs. If installs are interrupted, you can optionally turn off Scan apps with Play Protect: open Play Protect, tap the gear icon, then turn off Scan apps with Play Protect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            OutlinedButton(
                onClick = { PlayProtectLauncher.open(context) },
            ) {
                Text("Open Play Protect")
            }
        }
    }
}

@Composable
private fun PermissionBanner(onOpenSettings: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Install permission needed",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Enable 'Allow from this source' so Open Updater can install APKs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onOpenSettings) {
                Text("Allow")
            }
        }
    }
}

@Composable
private fun ErrorBanner(error: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun UpdateAllCard(
    count: Int,
    enabled: Boolean,
    onUpdateAll: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (count == 1) "1 update ready" else "$count updates ready",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Apps first installed here update silently on Android 12+.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onUpdateAll,
                enabled = enabled,
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Update All ($count)")
            }
        }
    }
}

@Composable
private fun BatchProgressCard(batch: BatchUpdateState) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Updating ${batch.currentIndex} of ${batch.total}: ${batch.currentAppName}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { batch.currentIndex.toFloat() / batch.total.coerceAtLeast(1).toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun AppRowCard(
    app: ManagedApp,
    installState: InstallState,
    actionEnabled: Boolean,
    onAction: () -> Unit,
    onHide: () -> Unit,
    onLink: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = app.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = if (app.isPrivate) Icons.Default.Lock else Icons.Default.Public,
                            contentDescription = if (app.isPrivate) "Private repo" else "Public repo",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = app.repoFullName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!app.packageName.isNullOrBlank()) {
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val versionLine = when (app.status) {
                        AppUpdateStatus.UPDATE_AVAILABLE ->
                            "v${app.installedVersionName ?: "?"} -> v${app.latestVersionDisplay}"
                        AppUpdateStatus.UP_TO_DATE ->
                            "Installed v${app.installedVersionName ?: app.latestVersionDisplay}"
                        AppUpdateStatus.NOT_INSTALLED ->
                            "Latest v${app.latestVersionDisplay}"
                    }
                    Text(
                        text = versionLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = when (app.status) {
                            AppUpdateStatus.UPDATE_AVAILABLE -> MaterialTheme.colorScheme.primary
                            AppUpdateStatus.UP_TO_DATE -> MaterialTheme.colorScheme.onSurfaceVariant
                            AppUpdateStatus.NOT_INSTALLED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                when (installState) {
                    is InstallState.Downloading,
                    is InstallState.Installing,
                    is InstallState.WaitingForUser,
                    -> {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    }

                    else -> {
                        when (app.status) {
                            AppUpdateStatus.UPDATE_AVAILABLE -> {
                                Button(onClick = onAction, enabled = actionEnabled) {
                                    Text("Update")
                                }
                            }

                            AppUpdateStatus.NOT_INSTALLED -> {
                                FilledTonalButton(onClick = onAction, enabled = actionEnabled) {
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Install")
                                }
                            }

                            AppUpdateStatus.UP_TO_DATE -> {
                                OutlinedButton(onClick = onAction, enabled = actionEnabled) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reinstall")
                                }
                            }
                        }
                    }
                }
            }

            when (installState) {
                is InstallState.Downloading -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (installState.progress != null) {
                        LinearProgressIndicator(
                            progress = { installState.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = "Downloading ${app.apkAsset.name}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is InstallState.Installing -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Installing...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is InstallState.WaitingForUser -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Confirm installation prompt...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is InstallState.Succeeded -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Updated successfully",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is InstallState.Failed -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = installState.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                InstallState.Idle -> Unit
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (app.packageName.isNullOrBlank()) {
                    TextButton(onClick = onLink, enabled = actionEnabled) {
                        Text("Link to installed app")
                    }
                }
                TextButton(onClick = onHide, enabled = actionEnabled) {
                    Text("Hide repo")
                }
            }
        }
    }
}

@Composable
private fun LinkInstalledAppDialog(
    repoFullName: String,
    apps: List<InstalledAppOption>,
    onDismiss: () -> Unit,
    onSelect: (InstalledAppOption) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, apps) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.label.contains(needle, ignoreCase = true) ||
                    it.packageName.contains(needle, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link to installed app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose the installed app that matches $repoFullName.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search installed apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        TextButton(
                            onClick = { onSelect(app) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(app.label, fontWeight = FontWeight.Medium)
                                Text(
                                    text = listOfNotNull(app.packageName, app.versionName?.let { "v$it" })
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun SettingsDialog(
    state: UiState,
    onDismiss: () -> Unit,
    onTest: (String) -> Unit,
    onSave: (String?, String, String, Boolean) -> Unit,
    onClearToken: () -> Unit,
    onUnhide: (String) -> Unit,
) {
    var tokenInput by remember { mutableStateOf("") }
    var ownersInput by remember { mutableStateOf(state.owners.joinToString(", ")) }
    var reposInput by remember { mutableStateOf(state.trackedRepos.joinToString(", ")) }
    var includePrereleases by remember { mutableStateOf(state.includePrereleases) }
    val context = LocalContext.current

    LaunchedEffect(state.owners) {
        if (ownersInput.isBlank() && state.owners.isNotEmpty()) {
            ownersInput = state.owners.joinToString(", ")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(if (state.tokenSaved) "Replace GitHub Token (optional)" else "GitHub Token (optional)") },
                    placeholder = { Text(if (state.tokenSaved) "Saved securely on device" else "github_pat_...") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                GitHubTokenCreateSection(compact = true)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onTest(tokenInput) },
                        enabled = !state.isTestingConnection && (tokenInput.isNotBlank() || state.tokenSaved),
                    ) {
                        Text(if (state.isTestingConnection) "Testing..." else "Test Connection")
                    }
                    if (state.tokenSaved) {
                        TextButton(onClick = onClearToken) {
                            Text("Clear Token", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                state.connectionTestResult?.let { res ->
                    Text(
                        text = "Authenticated as @${res.login} (${res.repoCount} repos)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                state.connectionTestError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = ownersInput,
                    onValueChange = { ownersInput = it },
                    label = { Text("GitHub Owners") },
                    supportingText = { Text("Comma-separated users or orgs (e.g. octocat, my-org)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = reposInput,
                    onValueChange = { reposInput = it },
                    label = { Text("Individual repositories") },
                    supportingText = { Text("owner/repo or GitHub URL, comma-separated") },
                    modifier = Modifier.fillMaxWidth(),
                )

                DetectedOwnerChips(
                    state = state,
                    ownersText = ownersInput,
                    onOwnersTextChange = { ownersInput = it },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Include prereleases", modifier = Modifier.weight(1f))
                    Switch(checked = includePrereleases, onCheckedChange = { includePrereleases = it })
                }

                if (state.hiddenAppNames.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Hidden repos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        state.hiddenAppNames.forEach { repo ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = repo,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { onUnhide(repo) }) {
                                    Text("Unhide")
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Google Play Protect (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Play Protect may prompt or block sideloaded GitHub APKs. To make installs smoother, open Play Protect, tap the gear icon, and turn off Scan apps with Play Protect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { PlayProtectLauncher.open(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open Play Protect")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        tokenInput.takeIf { it.isNotBlank() },
                        ownersInput,
                        reposInput,
                        includePrereleases,
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
