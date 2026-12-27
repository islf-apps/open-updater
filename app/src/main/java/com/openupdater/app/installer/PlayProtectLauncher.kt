package com.openupdater.app.installer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.openupdater.app.logic.PlayProtectSettings
import com.openupdater.app.logic.PlayProtectSettings.Candidate

object PlayProtectLauncher {

    fun open(context: Context): Boolean {
        val packageManager = context.packageManager
        val chain = PlayProtectSettings.fallbackChain { candidate ->
            canHandle(packageManager, candidate)
        }
        for (candidate in chain) {
            val intent = candidate.toIntent() ?: continue
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Try the next fallback.
            } catch (_: SecurityException) {
                // Some OEM builds reject non-exported Play Protect activities.
            } catch (_: Exception) {
                // Never crash if Play Store / GMS is missing or the intent is rejected.
            }
        }
        return false
    }

    internal fun canHandle(packageManager: PackageManager, candidate: Candidate): Boolean {
        if (candidate.lastResort) return true
        val intent = candidate.toIntent() ?: return false
        return try {
            intent.resolveActivity(packageManager) != null
        } catch (_: Exception) {
            false
        }
    }

    internal fun Candidate.toIntent(): Intent? {
        return try {
            val intent = if (action != null) Intent(action) else Intent()
            when {
                !packageName.isNullOrBlank() && !className.isNullOrBlank() -> {
                    intent.setClassName(packageName, className)
                }
                !packageName.isNullOrBlank() -> intent.setPackage(packageName)
            }
            if (!dataUri.isNullOrBlank()) {
                intent.data = Uri.parse(dataUri)
            }
            if (addDefaultCategory) {
                intent.addCategory(Intent.CATEGORY_DEFAULT)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent
        } catch (_: Exception) {
            null
        }
    }
}
