package com.gpayreadyplus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Exported receiver so Tasker / `am broadcast` can trigger the fix:
 *   adb shell am broadcast -n com.gpayreadyplus/.RunReceiver -a com.gpayreadyplus.RUN
 * The headless parts (accessibility off + kills) always run; opening Google Pay from a background
 * broadcast may be limited by the OS, so the MacroDroid "Launch Shortcut" path is preferred for the
 * full open-and-pay flow.
 */
class RunReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (GpayFix.decideRunBroadcast(GpayFix.externalAutomation(context), intent?.action)) {
            GpayFix.RunBroadcastAction.RUN -> { val _ = GpayFix.runFix(context) }
            GpayFix.RunBroadcastAction.RESTORE -> { val _ = GpayFix.restoreAll(context) }
            GpayFix.RunBroadcastAction.IGNORE -> Unit
        }
    }

    companion object {
        const val ACTION_RUN = "com.gpayreadyplus.RUN"
        const val ACTION_RESTORE = "com.gpayreadyplus.RESTORE"
    }
}
