package com.openupdater.app.logic

object OwnerSelection {

    fun mergeDetected(
        currentOwners: List<String>,
        detectedLogin: String?,
        detectedOrgs: List<String>,
        trackedReposEmpty: Boolean,
    ): List<String> {
        val cleaned = currentOwners.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        if (cleaned.isNotEmpty() || !trackedReposEmpty) {
            return cleaned
        }
        val login = detectedLogin?.trim().orEmpty()
        return if (login.isNotEmpty()) listOf(login) else cleaned
    }

    fun toggleOwner(currentOwners: List<String>, owner: String): List<String> {
        val trimmed = owner.trim()
        if (trimmed.isEmpty()) return currentOwners
        val exists = currentOwners.any { it.equals(trimmed, ignoreCase = true) }
        return if (exists) {
            currentOwners.filterNot { it.equals(trimmed, ignoreCase = true) }
        } else {
            currentOwners + trimmed
        }
    }

    fun detectedChoices(login: String?, orgs: List<String>): List<String> {
        val result = mutableListOf<String>()
        val trimmedLogin = login?.trim().orEmpty()
        if (trimmedLogin.isNotEmpty()) {
            result.add(trimmedLogin)
        }
        for (org in orgs) {
            val trimmed = org.trim()
            if (trimmed.isNotEmpty() && result.none { it.equals(trimmed, ignoreCase = true) }) {
                result.add(trimmed)
            }
        }
        return result
    }
}
