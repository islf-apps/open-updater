package com.openupdater.app.browser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.openupdater.app.logic.GitHubTokenUrls

object GitHubTokenLauncher {

    fun openFineGrained(context: Context): Boolean = open(context, GitHubTokenUrls.FINE_GRAINED)

    fun openClassic(context: Context): Boolean = open(context, GitHubTokenUrls.CLASSIC)

    fun open(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            // Never crash if no browser is available or the intent is rejected.
            false
        }
    }
}
