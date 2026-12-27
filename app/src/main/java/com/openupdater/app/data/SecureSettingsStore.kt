package com.openupdater.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.openupdater.app.logic.GitHubRepoParser
import com.openupdater.app.logic.HiddenRepos
import org.json.JSONArray
import org.json.JSONObject

class SecureSettingsStore(context: Context) {

    private val securePrefs: SharedPreferences = createEncryptedPrefs(context)
    private val appPrefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getToken(): String? {
        return securePrefs.getString(KEY_GITHUB_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun saveToken(token: String) {
        securePrefs.edit().putString(KEY_GITHUB_TOKEN, token.trim()).apply()
    }

    fun clearToken() {
        securePrefs.edit().remove(KEY_GITHUB_TOKEN).apply()
    }

    fun getOwners(): List<String> {
        val raw = appPrefs.getString(KEY_OWNERS, null) ?: return emptyList()
        return raw.split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    fun saveOwners(owners: List<String>) {
        val cleaned = owners.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        appPrefs.edit().putString(KEY_OWNERS, cleaned.joinToString(",")).apply()
    }

    fun getTrackedRepos(): List<String> {
        val raw = appPrefs.getString(KEY_TRACKED_REPOS, null) ?: return emptyList()
        return raw.split(',', '\n')
            .mapNotNull { GitHubRepoParser.parseRepo(it)?.fullName }
            .distinctBy { it.lowercase() }
    }

    fun saveTrackedRepos(repos: List<String>) {
        val cleaned = repos.mapNotNull { GitHubRepoParser.parseRepo(it)?.fullName }
            .distinctBy { it.lowercase() }
        appPrefs.edit().putString(KEY_TRACKED_REPOS, cleaned.joinToString(",")).apply()
    }

    fun isSetupComplete(): Boolean = getOwners().isNotEmpty() || getTrackedRepos().isNotEmpty()

    fun getIncludePrereleases(): Boolean = appPrefs.getBoolean(KEY_INCLUDE_PRERELEASES, false)

    fun setIncludePrereleases(include: Boolean) {
        appPrefs.edit().putBoolean(KEY_INCLUDE_PRERELEASES, include).apply()
    }

    fun getHiddenRepos(): Set<String> {
        val raw = appPrefs.getString(KEY_HIDDEN_REPOS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val value = HiddenRepos.normalize(arr.optString(i))
                if (value.isNotEmpty()) set.add(value)
            }
            set
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun hideRepo(repoFullName: String) {
        saveHiddenRepos(HiddenRepos.hide(getHiddenRepos(), repoFullName))
    }

    fun unhideRepo(repoFullName: String) {
        saveHiddenRepos(HiddenRepos.unhide(getHiddenRepos(), repoFullName))
    }

    fun saveHiddenRepos(hidden: Set<String>) {
        val arr = JSONArray()
        for (name in hidden.map { HiddenRepos.normalize(it) }.filter { it.isNotEmpty() }.sorted()) {
            arr.put(name)
        }
        appPrefs.edit().putString(KEY_HIDDEN_REPOS, arr.toString()).apply()
    }

    fun getLearnedPackageMap(): Map<String, String> {
        val raw = appPrefs.getString(KEY_LEARNED_PACKAGES, null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = json.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) {
                    map[k.lowercase()] = v
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveLearnedPackage(repoFullName: String, packageName: String) {
        if (repoFullName.isBlank() || packageName.isBlank()) return
        val current = getLearnedPackageMap().toMutableMap()
        current[repoFullName.trim().lowercase()] = packageName.trim()
        val json = JSONObject()
        for ((k, v) in current) {
            json.put(k, v)
        }
        appPrefs.edit().putString(KEY_LEARNED_PACKAGES, json.toString()).apply()
    }

    companion object {
        private const val SECURE_PREFS_NAME = "open_updater_secure_prefs"
        private const val PREFS_NAME = "open_updater_prefs"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_OWNERS = "repo_owners"
        private const val KEY_TRACKED_REPOS = "tracked_repos"
        private const val KEY_HIDDEN_REPOS = "hidden_repos_json"
        private const val KEY_INCLUDE_PRERELEASES = "include_prereleases"
        private const val KEY_LEARNED_PACKAGES = "learned_packages_json"

        private fun createEncryptedPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
