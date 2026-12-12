package com.gpayreadyplus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restart the Usage-Access watcher after a reboot or app update if automation is enabled. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (!shouldHandleAction(action)) return
        if (shouldForgetPendingFix(action)) GpayFix.forgetPendingFix(context)
        if (shouldNotifyOwedAtBoot(action, GpayFix.isAnythingOwed(context))) {
            Alerts.attention(
                context,
                "Services are still off",
                "Tap to restore when you are ready.",
            )
        }
        if (shouldStartWatcher(action, GpayFix.autoEnabled(context))) {
            try { GpayWatchService.start(context) } catch (_: Throwable) {}
        }
    }

    companion object {
        internal fun shouldHandleAction(action: String?): Boolean =
            action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED

        internal fun shouldForgetPendingFix(action: String?): Boolean =
            action == Intent.ACTION_BOOT_COMPLETED

        internal fun shouldNotifyOwedAtBoot(action: String?, anythingOwed: Boolean): Boolean =
            action == Intent.ACTION_BOOT_COMPLETED && anythingOwed

        internal fun shouldStartWatcher(action: String?, autoEnabled: Boolean): Boolean =
            autoEnabled && shouldHandleAction(action)
    }
}
