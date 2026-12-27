package com.openupdater.app.logic

object HiddenRepos {

    fun normalize(repoFullName: String): String = repoFullName.trim().lowercase()

    fun hide(current: Set<String>, repoFullName: String): Set<String> {
        val key = normalize(repoFullName)
        if (key.isEmpty()) return current
        return current + key
    }

    fun unhide(current: Set<String>, repoFullName: String): Set<String> {
        val key = normalize(repoFullName)
        if (key.isEmpty()) return current
        return current - key
    }

    fun isHidden(current: Set<String>, repoFullName: String): Boolean {
        return normalize(repoFullName) in current.map { normalize(it) }.toSet()
    }
}
