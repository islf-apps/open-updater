package com.openupdater.app.data

import com.openupdater.app.logic.GitHubApiErrors
import com.openupdater.app.logic.GitHubAuth
import com.openupdater.app.logic.GitHubRepoParser
import com.openupdater.app.model.ConnectionTestResult
import com.openupdater.app.model.GitHubAsset
import com.openupdater.app.model.GitHubRelease
import com.openupdater.app.model.GitHubRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class GitHubClient(
    private val apiBase: String = DEFAULT_API_BASE,
) {

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Used for GitHub API asset endpoint so we never forward Authorization header to S3/Azure redirect hosts
    private val noRedirectClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(token: String): ConnectionTestResult = withContext(Dispatchers.IO) {
        val identity = fetchIdentity(token)
        val repos = fetchAuthenticatedUserRepos(token)
        ConnectionTestResult(login = identity.login, repoCount = repos.size, orgs = identity.orgs)
    }

    suspend fun fetchIdentity(token: String): ConnectionTestResult = withContext(Dispatchers.IO) {
        val userJson = JSONObject(apiGet("$apiBase/user", token))
        val login = userJson.optString("login").ifBlank {
            throw IOException("GitHub returned an empty username")
        }
        val orgs = fetchUserOrgs(token)
        ConnectionTestResult(login = login, repoCount = 0, orgs = orgs)
    }

    suspend fun listTrackedRepos(
        token: String?,
        owners: List<String>,
        trackedRepos: List<String>,
    ): List<GitHubRepo> = withContext(Dispatchers.IO) {
        val ownerSet = owners.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val byFullName = LinkedHashMap<String, GitHubRepo>()

        if (GitHubAuth.isAuthenticated(token) && ownerSet.isNotEmpty()) {
            // Authenticated user repos include private repos owned by or shared with the token user
            for (repo in fetchAuthenticatedUserRepos(token!!)) {
                if (repo.owner.lowercase() in ownerSet) {
                    byFullName[repo.fullName.lowercase()] = repo
                }
            }
        }

        for (owner in owners) {
            val trimmed = owner.trim()
            if (trimmed.isEmpty()) continue
            val extra = fetchOwnerRepos(token, trimmed)
            for (repo in extra) {
                byFullName.putIfAbsent(repo.fullName.lowercase(), repo)
            }
        }

        for (raw in trackedRepos) {
            val parsed = GitHubRepoParser.parseRepo(raw) ?: continue
            val key = parsed.fullName.lowercase()
            if (key in byFullName) continue
            val repo = fetchRepo(token, parsed.owner, parsed.name) ?: continue
            byFullName[repo.fullName.lowercase()] = repo
        }

        byFullName.values.toList()
    }

    suspend fun getLatestApkRelease(
        token: String?,
        owner: String,
        repo: String,
        includePrereleases: Boolean,
    ): GitHubRelease? = withContext(Dispatchers.IO) {
        if (!includePrereleases) {
            val latest = tryApiGet("$apiBase/repos/$owner/$repo/releases/latest", token)
            if (latest != null) {
                val parsed = parseRelease(JSONObject(latest))
                if (!parsed.isDraft && parsed.assets.any { it.name.endsWith(".apk", ignoreCase = true) }) {
                    return@withContext parsed
                }
            }
        }

        val listRaw = tryApiGet("$apiBase/repos/$owner/$repo/releases?per_page=10", token)
            ?: return@withContext null
        val arr = JSONArray(listRaw)
        for (i in 0 until arr.length()) {
            val release = parseRelease(arr.getJSONObject(i))
            if (release.isDraft) continue
            if (!includePrereleases && release.isPrerelease) continue
            if (release.assets.any { it.name.endsWith(".apk", ignoreCase = true) }) {
                return@withContext release
            }
        }
        null
    }

    suspend fun downloadApkAsset(
        token: String?,
        assetApiUrl: String,
        destFile: File,
        onProgress: (Float?) -> Unit,
        browserDownloadUrl: String? = null,
    ) = withContext(Dispatchers.IO) {
        try {
            downloadFromApiAsset(token, assetApiUrl, destFile, onProgress)
        } catch (e: IOException) {
            val fallback = browserDownloadUrl?.takeIf { it.isNotBlank() }
            if (fallback == null || GitHubAuth.isAuthenticated(token)) {
                throw e
            }
            downloadDirect(fallback, destFile, onProgress)
        }
    }

    internal fun buildApiRequest(url: String, token: String?, accept: String = "application/vnd.github+json"): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("X-GitHub-Api-Version", API_VERSION)
            .header("User-Agent", USER_AGENT)
        GitHubAuth.authorizationHeader(token)?.let { builder.header("Authorization", it) }
        return builder.build()
    }

    private fun downloadFromApiAsset(
        token: String?,
        assetApiUrl: String,
        destFile: File,
        onProgress: (Float?) -> Unit,
    ) {
        val initialRequest = buildApiRequest(
            url = assetApiUrl,
            token = token,
            accept = "application/octet-stream",
        )

        noRedirectClient.newCall(initialRequest).execute().use { response ->
            if (response.code in listOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location")
                    ?: throw IOException("Redirect missing Location header")
                // Follow redirect WITHOUT Authorization header so token is never sent to S3/Azure
                downloadDirect(location, destFile, onProgress)
            } else if (response.isSuccessful) {
                streamResponseBody(response, destFile, onProgress)
            } else {
                val body = response.body?.string().orEmpty()
                throw IOException(
                    GitHubApiErrors.httpErrorMessage(
                        statusCode = response.code,
                        apiMessage = parseApiMessage(body, response.code),
                        remainingHeader = response.header("X-RateLimit-Remaining"),
                        authenticated = GitHubAuth.isAuthenticated(token),
                    ),
                )
            }
        }
    }

    private fun downloadDirect(
        url: String,
        destFile: File,
        onProgress: (Float?) -> Unit,
    ) {
        val redirectRequest = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        downloadClient.newCall(redirectRequest).execute().use { dlResp ->
            if (!dlResp.isSuccessful) {
                throw IOException("Download failed (HTTP ${dlResp.code})")
            }
            streamResponseBody(dlResp, destFile, onProgress)
        }
    }

    private fun streamResponseBody(
        response: okhttp3.Response,
        destFile: File,
        onProgress: (Float?) -> Unit,
    ) {
        val body = response.body ?: throw IOException("Empty APK response body")
        val contentLength = body.contentLength()
        destFile.parentFile?.mkdirs()

        body.byteStream().use { input ->
            destFile.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                var totalRead = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    totalRead += read
                    if (contentLength > 0) {
                        onProgress((totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f))
                    } else {
                        onProgress(null)
                    }
                }
                output.flush()
            }
        }
    }

    private fun fetchAuthenticatedUserRepos(token: String): List<GitHubRepo> {
        val result = mutableListOf<GitHubRepo>()
        for (page in 1..5) {
            val url =
                "$apiBase/user/repos?per_page=100&page=$page&affiliation=owner,collaborator,organization_member&sort=updated"
            val raw = apiGet(url, token)
            val arr = JSONArray(raw)
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                result.add(parseRepo(arr.getJSONObject(i)))
            }
            if (arr.length() < 100) break
        }
        return result
    }

    private fun fetchUserOrgs(token: String): List<String> {
        val raw = try {
            apiGet("$apiBase/user/orgs?per_page=100", token)
        } catch (_: IOException) {
            return emptyList()
        }
        val arr = JSONArray(raw)
        val orgs = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val login = arr.getJSONObject(i).optString("login").trim()
            if (login.isNotEmpty()) {
                orgs.add(login)
            }
        }
        return orgs.distinctBy { it.lowercase() }
    }

    private fun fetchOwnerRepos(token: String?, owner: String): List<GitHubRepo> {
        val orgRepos = fetchPagedRepos("$apiBase/orgs/$owner/repos?per_page=100&sort=updated", token)
        if (orgRepos != null) return orgRepos
        return fetchPagedRepos("$apiBase/users/$owner/repos?per_page=100&sort=updated", token).orEmpty()
    }

    private fun fetchPagedRepos(baseUrl: String, token: String?): List<GitHubRepo>? {
        val first = tryApiGet("$baseUrl&page=1", token) ?: return null
        val result = mutableListOf<GitHubRepo>()
        var raw: String? = first
        var page = 1
        while (raw != null && page <= 5) {
            val arr = JSONArray(raw)
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                result.add(parseRepo(arr.getJSONObject(i)))
            }
            if (arr.length() < 100) break
            page++
            raw = tryApiGet("$baseUrl&page=$page", token)
        }
        return result
    }

    private fun fetchRepo(token: String?, owner: String, repo: String): GitHubRepo? {
        val raw = tryApiGet("$apiBase/repos/$owner/$repo", token) ?: return null
        return parseRepo(JSONObject(raw))
    }

    private fun apiGet(url: String, token: String?): String {
        val request = buildApiRequest(url, token)
        apiClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(
                    GitHubApiErrors.httpErrorMessage(
                        statusCode = response.code,
                        apiMessage = parseApiMessage(body, response.code),
                        remainingHeader = response.header("X-RateLimit-Remaining"),
                        authenticated = GitHubAuth.isAuthenticated(token),
                    ),
                )
            }
            return body
        }
    }

    private fun tryApiGet(url: String, token: String?): String? {
        val request = buildApiRequest(url, token)
        apiClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 404) return null
            if (!response.isSuccessful) {
                if (GitHubApiErrors.isRateLimited(
                        statusCode = response.code,
                        remainingHeader = response.header("X-RateLimit-Remaining"),
                        message = parseApiMessage(body, response.code),
                    )
                ) {
                    throw IOException(
                        GitHubApiErrors.rateLimitMessage(GitHubAuth.isAuthenticated(token)),
                    )
                }
                return null
            }
            return body
        }
    }

    private fun parseApiMessage(body: String, statusCode: Int): String {
        return try {
            JSONObject(body).optString("message").ifBlank { "HTTP $statusCode" }
        } catch (_: Exception) {
            "HTTP $statusCode"
        }
    }

    private fun parseRepo(obj: JSONObject): GitHubRepo {
        val ownerObj = obj.getJSONObject("owner")
        return GitHubRepo(
            owner = ownerObj.getString("login"),
            name = obj.getString("name"),
            fullName = obj.getString("full_name"),
            description = obj.optString("description").takeIf { it.isNotBlank() && it != "null" },
            isPrivate = obj.optBoolean("private", false),
            htmlUrl = obj.optString("html_url"),
        )
    }

    private fun parseRelease(obj: JSONObject): GitHubRelease {
        val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
        val assets = mutableListOf<GitHubAsset>()
        for (i in 0 until assetsArr.length()) {
            val a = assetsArr.getJSONObject(i)
            assets.add(
                GitHubAsset(
                    id = a.optLong("id"),
                    name = a.optString("name"),
                    apiUrl = a.optString("url"),
                    browserDownloadUrl = a.optString("browser_download_url"),
                    sizeBytes = a.optLong("size", 0L),
                ),
            )
        }
        return GitHubRelease(
            tagName = obj.optString("tag_name"),
            name = obj.optString("name").takeIf { it.isNotBlank() && it != "null" },
            body = obj.optString("body").takeIf { it.isNotBlank() && it != "null" },
            publishedAt = obj.optString("published_at").takeIf { it.isNotBlank() && it != "null" },
            isDraft = obj.optBoolean("draft", false),
            isPrerelease = obj.optBoolean("prerelease", false),
            assets = assets,
        )
    }

    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "OpenUpdater-Android/1.3.0"
    }
}
