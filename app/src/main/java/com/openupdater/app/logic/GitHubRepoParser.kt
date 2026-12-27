package com.openupdater.app.logic

data class ParsedGitHubRepo(
    val owner: String,
    val name: String,
) {
    val fullName: String get() = "$owner/$name"
}

/**
 * Parses GitHub owner names, owner/repo slugs, and repository URLs.
 *
 * Kept free of Android framework types so parsing can be unit-tested on the JVM.
 */
object GitHubRepoParser {

    private val ownerPattern = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$")
    private val repoNamePattern = Regex("^[A-Za-z0-9._-]+$")

    fun parseOwner(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        if (looksLikeRepoReference(trimmed)) return null
        return trimmed.takeIf { ownerPattern.matches(it) }
    }

    fun parseRepo(raw: String): ParsedGitHubRepo? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val withoutQuery = trimmed.substringBefore('#').substringBefore('?').trim().trimEnd('/')
        val path = stripGitHubHost(withoutQuery) ?: withoutQuery
        val parts = path.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null

        val owner = parts[0]
        val name = parts[1].removeSuffix(".git")
        if (!ownerPattern.matches(owner) || !repoNamePattern.matches(name)) return null
        if (name == "." || name == "..") return null
        return ParsedGitHubRepo(owner = owner, name = name)
    }

    fun parseOwners(raw: String): List<String> {
        return splitTokens(raw)
            .mapNotNull { parseOwner(it) }
            .distinctBy { it.lowercase() }
    }

    fun parseRepos(raw: String): List<ParsedGitHubRepo> {
        return splitTokens(raw)
            .mapNotNull { parseRepo(it) }
            .distinctBy { it.fullName.lowercase() }
    }

    fun parseMixedSources(raw: String): Pair<List<String>, List<ParsedGitHubRepo>> {
        val owners = mutableListOf<String>()
        val repos = mutableListOf<ParsedGitHubRepo>()
        for (token in splitTokens(raw)) {
            val repo = parseRepo(token)
            if (repo != null) {
                repos.add(repo)
                continue
            }
            parseOwner(token)?.let { owners.add(it) }
        }
        return owners.distinctBy { it.lowercase() } to repos.distinctBy { it.fullName.lowercase() }
    }

    fun looksLikeRepoReference(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.contains("github.com", ignoreCase = true)) return true
        val path = stripGitHubHost(trimmed) ?: trimmed
        return path.split('/').filter { it.isNotBlank() }.size >= 2
    }

    private fun splitTokens(raw: String): List<String> {
        return raw.split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    private fun stripGitHubHost(raw: String): String? {
        val lower = raw.lowercase()
        val prefixes = listOf(
            "https://github.com/",
            "http://github.com/",
            "https://www.github.com/",
            "http://www.github.com/",
            "github.com/",
            "www.github.com/",
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                return raw.substring(prefix.length)
            }
        }
        return null
    }
}
