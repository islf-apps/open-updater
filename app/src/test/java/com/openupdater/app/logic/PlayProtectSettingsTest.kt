package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayProtectSettingsTest {

    @Test
    fun candidateOrderPrefersGmsThenPlayStoreThenSystemSettings() {
        val ids = PlayProtectSettings.candidates.map { it.id }
        assertEquals(
            listOf(
                "gms-verify-apps-activity",
                "gms-verify-apps-action",
                "play-store-protect-deep-link-activity",
                "play-store-play-protect-action",
                "play-store-verify-apps-action",
                "play-store-protect-home-uri",
                "play-store-details-uri",
                "security-settings",
                "system-settings",
            ),
            ids,
        )
        assertEquals(
            PlayProtectSettings.VERIFY_APPS_SETTINGS_ACTIVITY,
            PlayProtectSettings.candidates.first().className,
        )
        assertEquals(
            PlayProtectSettings.ACTION_SECURITY_SETTINGS,
            PlayProtectSettings.candidates.first { it.id == "security-settings" }.action,
        )
        assertTrue(PlayProtectSettings.candidates.last().lastResort)
        assertEquals(PlayProtectSettings.ACTION_SETTINGS, PlayProtectSettings.candidates.last().action)
    }

    @Test
    fun resolveUsesGmsActivityWhenAvailable() {
        val resolved = PlayProtectSettings.resolve { true }
        assertEquals("gms-verify-apps-activity", resolved.id)
    }

    @Test
    fun resolveFallsBackToGmsActionWhenActivityMissing() {
        val resolved = PlayProtectSettings.resolve { candidate ->
            candidate.id != "gms-verify-apps-activity"
        }
        assertEquals("gms-verify-apps-action", resolved.id)
    }

    @Test
    fun resolveFallsBackToPlayStoreWhenGmsMissing() {
        val resolved = PlayProtectSettings.resolve { candidate ->
            candidate.packageName == PlayProtectSettings.PLAY_STORE_PACKAGE ||
                candidate.id == "security-settings" ||
                candidate.lastResort
        }
        assertEquals("play-store-protect-deep-link-activity", resolved.id)
    }

    @Test
    fun resolveFallsBackToSecuritySettingsWhenPlayServicesMissing() {
        val resolved = PlayProtectSettings.resolve { candidate ->
            candidate.id == "security-settings" || candidate.lastResort
        }
        assertEquals("security-settings", resolved.id)
    }

    @Test
    fun resolveFallsBackToSystemSettingsAsLastResort() {
        val resolved = PlayProtectSettings.resolve { false }
        assertEquals("system-settings", resolved.id)
        assertEquals(PlayProtectSettings.ACTION_SETTINGS, resolved.action)
    }

    @Test
    fun fallbackChainStartsAtResolvedCandidateAndKeepsLaterFallbacks() {
        val chain = PlayProtectSettings.fallbackChain { candidate ->
            candidate.id == "security-settings" || candidate.lastResort
        }
        assertEquals(listOf("security-settings", "system-settings"), chain.map { it.id })
    }

    @Test
    fun playStoreCandidatesIncludeDetailsDeepLinkAndVerifyAppsAction() {
        val playStore = PlayProtectSettings.candidates.filter {
            it.packageName == PlayProtectSettings.PLAY_STORE_PACKAGE
        }
        assertTrue(playStore.any { it.dataUri == PlayProtectSettings.PLAY_STORE_PROTECT_DETAILS_URI })
        assertTrue(playStore.any { it.action == PlayProtectSettings.PLAY_STORE_VERIFY_APPS_ACTION })
        assertTrue(playStore.any { it.className == PlayProtectSettings.PLAY_STORE_PROTECT_DEEP_LINK_ACTIVITY })
    }
}
