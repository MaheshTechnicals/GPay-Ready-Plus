package com.gpayreadyplus

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Invisible trampoline that runs the fix and opens the target app. Target of the Quick Settings
 * tiles, the MacroDroid / launcher "shortcut", and direct launch. Because it's an Activity, its
 * launch of the target app is allowed (not a background-activity-launch).
 *
 * A per-app tile / home icon passes [EXTRA_PKG] so the fix targets (and opens) that one app;
 * without it, the fix runs for the primary selected app.
 */
class DispatchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!GpayFix.isDispatchAuthorized(this, intent?.getStringExtra(EXTRA_TOKEN))) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(MainActivity.EXTRA_EXTERNAL_BLOCKED, true),
            )
            finish()
            return
        }
        if (!GpayFix.isWriteGranted(this)) {
            Alerts.attention(this, "Finish one-time setup first", "Grant WRITE_SECURE_SETTINGS over adb before opening payment apps.")
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        val pkg = intent?.getStringExtra(EXTRA_PKG)
        val _ = when {
            pkg.isNullOrBlank() -> GpayFix.runFix(this)
            GpayFix.isTarget(this, pkg) -> GpayFix.runFixFor(this, pkg)
            else -> { Alerts.show(this, "App not in list", "${GpayFix.labelFor(this, pkg)} is not a selected target", false); false }
        }
        finish()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_TOKEN = "token"
    }
}
