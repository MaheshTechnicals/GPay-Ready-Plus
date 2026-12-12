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
    const val CH_ATTENTION = "attention"
    private const val NID = 4243
    private const val NID_ATTENTION = 4244

    private fun notificationsAllowed(ctx: Context, nm: NotificationManager?): Boolean =
        nm != null && nm.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun channelEnabled(nm: NotificationManager, channelId: String): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            nm.getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Pure decision helper: whether to show banner vs toast for [style] and banner availability. */
    internal fun shouldUseBanner(style: Int, bannerPossible: Boolean): Boolean =
        style != 2 && bannerPossible

    /** Pure decision helper: whether to post attention notification vs falling back to toast. */
    internal fun shouldPostAttentionNotification(
        notificationsAllowed: Boolean,
        channelEnabled: Boolean,
    ): Boolean = notificationsAllowed && channelEnabled

    private fun ensureChannel(nm: NotificationManager, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = if (channelId == CH_ATTENTION) {
                NotificationChannel(CH_ATTENTION, "Attention alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Important reminders when Auto restore stops or needs permission."
                }
            } else {
                NotificationChannel(CH, "Open and close alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null); enableVibration(false); setShowBadge(false)
                    description = "A brief confirmation when a selected app opens or closes."
                }
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun show(ctx: Context, title: String, text: String, good: Boolean) {
        if (!GpayFix.alertsOn(ctx)) return
        val app = ctx.applicationContext
        val style = GpayFix.alertStyle(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        var bannerPosted = false
        if (style != 2 && notificationsAllowed(app, nm) && nm != null) {
            ensureChannel(nm, CH)
            if (shouldUseBanner(style, channelEnabled(nm, CH))) {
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
        var posted = false
        if (notificationsAllowed(app, nm) && nm != null) {
            ensureChannel(nm, CH_ATTENTION)
            if (shouldPostAttentionNotification(true, channelEnabled(nm, CH_ATTENTION))) {
                val pi = PendingIntent.getActivity(
                    app, 1, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val n = Notification.Builder(app, CH_ATTENTION)
                    .setSmallIcon(R.drawable.ic_stat_sync)
                    .setContentTitle(title).setContentText(text)
                    .setColor(0xFFB3261E.toInt())
                    .setContentIntent(pi).setAutoCancel(true).setShowWhen(false)
                    .build()
                posted = runCatching { nm.notify(NID_ATTENTION, n) }.isSuccess
            }
        }
        if (!posted) toast(app, "$title — $text")
    }

    private fun toast(app: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(app, msg, Toast.LENGTH_SHORT).show() }
        }
    }
}
