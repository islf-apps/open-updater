package com.openupdater.app.logic

/**
 * Ordered Play Protect / settings launch candidates.
 *
 * Kept free of Android framework types so fallback order can be unit-tested on the JVM.
 */
object PlayProtectSettings {

    const val GMS_PACKAGE = "com.google.android.gms"
    const val PLAY_STORE_PACKAGE = "com.android.vending"

    const val VERIFY_APPS_SETTINGS_ACTIVITY =
        "com.google.android.gms.security.settings.VerifyAppsSettingsActivity"
    const val VERIFY_APPS_SETTINGS_ACTION = "com.google.android.gms.settings.VERIFY_APPS_SETTINGS"

    const val PLAY_STORE_PROTECT_DEEP_LINK_ACTIVITY =
        "com.google.android.finsky.protect.impl.PlayProtectHomeDeepLinkActivity"
    const val PLAY_STORE_PLAY_PROTECT_ACTION = "com.google.android.finsky.PLAY_PROTECT"
    const val PLAY_STORE_VERIFY_APPS_ACTION = "com.android.vending.VERIFY_APPS"

    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_SECURITY_SETTINGS = "android.settings.SECURITY_SETTINGS"
    const val ACTION_SETTINGS = "android.settings.SETTINGS"

    const val PLAY_STORE_PROTECT_DETAILS_URI = "https://play.google.com/store/apps/details?id=com.android.vending"
    const val PLAY_STORE_PROTECT_HOME_URI = "https://play.google.com/store/apps/protect"

    data class Candidate(
        val id: String,
        val action: String? = null,
        val packageName: String? = null,
        val className: String? = null,
        val dataUri: String? = null,
        val addDefaultCategory: Boolean = false,
        val lastResort: Boolean = false,
    )

    val candidates: List<Candidate> = listOf(
        Candidate(
            id = "gms-verify-apps-activity",
            packageName = GMS_PACKAGE,
            className = VERIFY_APPS_SETTINGS_ACTIVITY,
        ),
        Candidate(
            id = "gms-verify-apps-action",
            action = VERIFY_APPS_SETTINGS_ACTION,
            packageName = GMS_PACKAGE,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "play-store-protect-deep-link-activity",
            packageName = PLAY_STORE_PACKAGE,
            className = PLAY_STORE_PROTECT_DEEP_LINK_ACTIVITY,
        ),
        Candidate(
            id = "play-store-play-protect-action",
            action = PLAY_STORE_PLAY_PROTECT_ACTION,
            packageName = PLAY_STORE_PACKAGE,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "play-store-verify-apps-action",
            action = PLAY_STORE_VERIFY_APPS_ACTION,
            packageName = PLAY_STORE_PACKAGE,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "play-store-protect-home-uri",
            action = ACTION_VIEW,
            packageName = PLAY_STORE_PACKAGE,
            dataUri = PLAY_STORE_PROTECT_HOME_URI,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "play-store-details-uri",
            action = ACTION_VIEW,
            packageName = PLAY_STORE_PACKAGE,
            dataUri = PLAY_STORE_PROTECT_DETAILS_URI,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "security-settings",
            action = ACTION_SECURITY_SETTINGS,
            addDefaultCategory = true,
        ),
        Candidate(
            id = "system-settings",
            action = ACTION_SETTINGS,
            addDefaultCategory = true,
            lastResort = true,
        ),
    )

    fun resolve(isAvailable: (Candidate) -> Boolean): Candidate {
        return candidates.firstOrNull { candidate ->
            candidate.lastResort || isAvailable(candidate)
        } ?: candidates.last()
    }

    fun fallbackChain(isAvailable: (Candidate) -> Boolean): List<Candidate> {
        val resolved = resolve(isAvailable)
        val startIndex = candidates.indexOfFirst { it.id == resolved.id }.coerceAtLeast(0)
        return candidates.drop(startIndex)
    }
}
