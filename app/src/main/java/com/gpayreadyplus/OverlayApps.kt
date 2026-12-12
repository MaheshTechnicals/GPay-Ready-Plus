package com.gpayreadyplus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

/**
 * "Display over other apps" (overlay) helper.
 *
 * Google Pay's app-access-risk check flags apps that **draw over the screen** (its `KNOWN_OVERLAYS`
 * verdict), and an active overlay also makes browsers suppress website popups (FLAG_WINDOW_IS_OBSCURED).
 *
 * An app **cannot** turn another app's overlay permission off without root / Shizuku — that needs
 * `MANAGE_APP_OPS_MODES`, which (unlike `WRITE_SECURE_SETTINGS`) is NOT adb-grantable. So this just
 * **finds** the likely culprits and gives a one-tap jump to each one's own overlay toggle.
 */
object OverlayApps {

    /** User-installed, launchable apps that declare "Display over other apps" — the likely overlay drawers. */
    fun suspects(ctx: Context): List<GpayFix.AppItem> = runCatching {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
            .mapNotNull { pkg ->
                runCatching {
                    val pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                    val ai = pi.applicationInfo ?: return@runCatching null
                    val declares = pi.requestedPermissions?.contains(Manifest.permission.SYSTEM_ALERT_WINDOW) == true
                    val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    if (declares && !system && overlayAllowed(ctx, ai.uid, pkg)) {
                        GpayFix.AppItem(pkg, pm.getApplicationLabel(ai).toString())
                    } else null
                }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    /** True if "Display over other apps" is actually switched ON for the app (not just declared).
     *  If the OS won't tell us, assume yes so nothing is hidden from the user. */
    private fun overlayAllowed(ctx: Context, uid: Int, pkg: String): Boolean = runCatching {
        val ops = ctx.getSystemService(android.app.AppOpsManager::class.java) ?: return true
        val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow("android:system_alert_window", uid, pkg)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow("android:system_alert_window", uid, pkg)
        }
        mode == android.app.AppOpsManager.MODE_ALLOWED
    }.getOrDefault(true)

    /** The "Display over other apps" toggle screen for one app (one tap to turn it off). */
    fun settingsIntent(pkg: String): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
