package dev.gpayready

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Short "it worked" confirmations shown when a selected app opens (accessibility is off) or closes
 * (accessibility is back). Shown as a brief heads-up card that dismisses itself — a custom Toast view
 * can't be shown from the background on modern Android. Falls back to a plain Toast when notifications
 * are not allowed.
 */
object Alerts {
    private const val CH = "events"
    private const val NID = 4243

    fun show(ctx: Context, title: String, text: String, good: Boolean) {
        if (!GpayFix.alertsOn(ctx)) return
        val app = ctx.applicationContext
        val nm = app.getSystemService(NotificationManager::class.java)
        val allowed = Build.VERSION.SDK_INT < 33 ||
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (nm == null || !allowed || !nm.areNotificationsEnabled()) {
            Handler(Looper.getMainLooper()).post {
                runCatching { Toast.makeText(app, "$title — $text", Toast.LENGTH_SHORT).show() }
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "Open and close alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null); enableVibration(false); setShowBadge(false)
                    description = "A brief confirmation when a selected app opens or closes."
                },
            )
        }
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
        runCatching { nm.notify(NID, n) }
    }
}
