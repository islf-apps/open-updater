package com.openupdater.app.logic

/**
 * GitHub Personal Access Token creation URLs.
 *
 * Kept free of Android framework types so the exact URLs can be unit-tested on the JVM.
 */
object GitHubTokenUrls {
    const val FINE_GRAINED =
        "https://github.com/settings/personal-access-tokens/new"

    const val CLASSIC =
        "https://github.com/settings/tokens/new?scopes=repo&description=Open+Updater"
}
