package com.openupdater.app.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    InstallEventBus.emit(
                        InstallCallbackEvent.PendingUserAction(
                            sessionId = sessionId,
                            confirmIntent = confirmIntent,
                        ),
                    )
                } else {
                    InstallEventBus.emit(
                        InstallCallbackEvent.Failure(
                            sessionId = sessionId,
                            status = status,
                            message = "Missing confirmation intent from Android installer",
                        ),
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                InstallEventBus.emit(InstallCallbackEvent.Success(sessionId = sessionId))
            }

            else -> {
                val readable = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation cancelled"
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Package conflict (signature mismatch — uninstall existing build first)"
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK is incompatible with this device"
                    PackageInstaller.STATUS_FAILURE_INVALID -> "Invalid APK file"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space"
                    else -> message.ifBlank { "Install failed (status $status)" }
                }
                InstallEventBus.emit(
                    InstallCallbackEvent.Failure(
                        sessionId = sessionId,
                        status = status,
                        message = readable,
                    ),
                )
            }
        }
    }
}
