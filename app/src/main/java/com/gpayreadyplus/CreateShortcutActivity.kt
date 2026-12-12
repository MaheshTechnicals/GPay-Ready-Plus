package com.gpayreadyplus

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup

/**
 * Answers the legacy CREATE_SHORTCUT picker — the hook MacroDroid ("Launch Shortcut"), Tasker and
 * classic launchers use. Returns a shortcut that launches [DispatchActivity], so any of those apps
 * can trigger "GPay Ready Plus" as an action.
 *
 * Because the returned shortcut carries the per-install dispatch token, any external caller when
 * "Allow external automation" is OFF requires explicit user confirmation (protected against
 * overlay taps via [View.setFilterTouchesWhenObscured]).
 */
class CreateShortcutActivity : Activity() {
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        window?.decorView?.filterTouchesWhenObscured = true

        val caller = callingPackage
        when (decideShortcutCreation(caller, packageName, GpayFix.externalAutomation(this))) {
            ShortcutDecision.DENY -> finish()
            ShortcutDecision.ALLOW_IMMEDIATE -> {
                returnShortcut()
                finish()
            }
            ShortcutDecision.CONFIRM -> showConfirmDialog(caller!!)
        }
    }

    private fun showConfirmDialog(caller: String) {
        val appName = GpayFix.labelFor(this, caller)
        val callerDisplay = if (appName != caller) "$appName ($caller)" else caller
        val d = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Allow shortcut access?")
            .setMessage(
                "$callerDisplay wants to create a shortcut that can switch off accessibility, Developer options and USB debugging.",
            )
            .setPositiveButton("Allow") { _, _ ->
                returnShortcut()
                finish()
            }
            .setNegativeButton("Cancel") { _, _ ->
                setResult(RESULT_CANCELED)
                finish()
            }
            .setOnCancelListener {
                setResult(RESULT_CANCELED)
                finish()
            }
            .create()
        dialog = d
        d.show()
        d.window?.decorView?.let { enableOverlayTouchFilter(it) }
        d.getButton(AlertDialog.BUTTON_POSITIVE)?.filterTouchesWhenObscured = true
        d.getButton(AlertDialog.BUTTON_NEGATIVE)?.filterTouchesWhenObscured = true
    }

    private fun enableOverlayTouchFilter(view: View) {
        view.filterTouchesWhenObscured = true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) enableOverlayTouchFilter(view.getChildAt(i))
        }
    }

    private fun returnShortcut() {
        val target = Intent(this, DispatchActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(DispatchActivity.EXTRA_TOKEN, GpayFix.dispatchToken(this))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        @Suppress("DEPRECATION")
        val result = Intent().apply {
            putExtra(Intent.EXTRA_SHORTCUT_INTENT, target)
            putExtra(Intent.EXTRA_SHORTCUT_NAME, "GPay Ready Plus")
            putExtra(
                Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                Intent.ShortcutIconResource.fromContext(this@CreateShortcutActivity, R.mipmap.ic_launcher),
            )
        }
        setResult(RESULT_OK, result)
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }

    internal enum class ShortcutDecision { ALLOW_IMMEDIATE, CONFIRM, DENY }

    companion object {
        internal fun decideShortcutCreation(
            callingPackage: String?,
            ownPackage: String,
            externalAllowed: Boolean,
        ): ShortcutDecision {
            if (callingPackage.isNullOrBlank()) return ShortcutDecision.DENY
            if (externalAllowed || callingPackage == ownPackage) return ShortcutDecision.ALLOW_IMMEDIATE
            return ShortcutDecision.CONFIRM
        }
    }
}
