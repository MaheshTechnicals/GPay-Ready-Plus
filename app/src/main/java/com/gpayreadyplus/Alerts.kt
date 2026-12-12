package com.gpayreadyplus

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Short "it worked" confirmations shown when a selected app opens (accessibility is off) or closes
 * (accessibility is back).
 *
 * Delivers at most ONE alert per event: tries the heads-up notification banner first, and falls back
 * to a plain Toast only when the banner cannot be shown (or when toast-only is configured).
 */
object Alerts {
    const val CH = "events"
    private const val NID = 4243
    private const val NID_ATTENTION = 4244

    private fun notificationsAllowed(ctx: Context, nm: NotificationManager?): Boolean =
        nm != null && nm.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun channelEnabled(nm: NotificationManager): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            nm.getNotificationChannel(CH)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Pure decision helper: whether to show banner vs toast for [style] and banner availability. */
    internal fun shouldUseBanner(style: Int, bannerPossible: Boolean): Boolean =
        style != 2 && bannerPossible

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "Open and close alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null); enableVibration(false); setShowBadge(false)
                    description = "A brief confirmation when a selected app opens or closes."
                },
            )
        }
    }

    fun show(ctx: Context, title: String, text: String, good: Boolean) {
        if (!GpayFix.alertsOn(ctx)) return
        val app = ctx.applicationContext
        val style = GpayFix.alertStyle(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        var bannerPosted = false
        if (style != 2 && notificationsAllowed(app, nm) && nm != null) {
            ensureChannel(nm)
            if (shouldUseBanner(style, channelEnabled(nm))) {
                val n = Notification.Builder(app, CH)
                    .setSmallIcon(if (good) R.drawable.ic_stat_shield else R.drawable.ic_stat_sync)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setColor(if (good) 0xFF1B6B45.toInt() else 0xFFB3261E.toInt())
                    .setCategory(Notification.CATEGORY_STATUS)
                    .setShowWhen(false)
                    .setAutoCancel(true)
                    .setTimeoutAfter(3500)
                    .build()
                bannerPosted = runCatching { nm.notify(NID, n) }.isSuccess
            }
        }
        // Only fall back to toast if the notification banner was not posted.
        if (!bannerPosted) toast(app, "$title — $text")
    }

    /** Something needs the user: stays until tapped, and tapping opens the app (which may restart the service). */
    fun attention(ctx: Context, title: String, text: String) {
        val app = ctx.applicationContext
        val nm = app.getSystemService(NotificationManager::class.java)
        if (!notificationsAllowed(app, nm) || nm == null) { toast(app, "$title — $text"); return }
        ensureChannel(nm)
        val pi = PendingIntent.getActivity(
            app, 1, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(app, CH)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle(title).setContentText(text)
            .setColor(0xFFB3261E.toInt())
            .setContentIntent(pi).setAutoCancel(true).setShowWhen(false)
            .build()
        runCatching { nm.notify(NID_ATTENTION, n) }
    }

    private fun toast(app: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(app, msg, Toast.LENGTH_SHORT).show() }
        }
    }
}
