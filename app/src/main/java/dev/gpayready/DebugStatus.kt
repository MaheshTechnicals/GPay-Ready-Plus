package dev.gpayready

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Debug / "pay-ready" status: a glanceable notification that shows whether the three things banking
 * apps dislike — Accessibility, Developer Options, USB debugging — are each OFF, with a clear
 * READY / NOT-READY verdict. Lets you confirm the safe state in the shade before you pay.
 */
object DebugStatus {
    private const val CH = "pay_ready"
    private const val NID = 4242

    private var lastKey = ""
    private var lastAt = 0L

    fun post(ctx: Context, ongoing: Boolean = true) {
        val s = GpayFix.payState(ctx)
        // The screen polls this every couple of seconds; only touch the notification when it changed.
        val key = "${s.a11yOn}${s.devOn}${s.usbOn}$ongoing"
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastAt < 60_000) return
        lastKey = key; lastAt = now
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "Pay-ready status", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        fun tick(off: Boolean) = if (off) "Off" else "ON"
        val short = "Accessibility ${tick(!s.a11yOn)}  ·  Developer options ${tick(!s.devOn)}  ·  USB debugging ${tick(!s.usbOn)}"
        val title = if (s.ready) "Ready to pay" else "Not ready yet"
        val detail = buildString {
            appendLine("Accessibility: ${tick(!s.a11yOn)}")
            appendLine("Developer options: ${tick(!s.devOn)}")
            appendLine("USB debugging: ${tick(!s.usbOn)}")
            append(if (s.ready) "\nEverything is off. Safe to pay." else "\nSwitch off whatever still says ON before paying.")
        }
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle(title)
            .setContentText(short)
            .setColor(if (s.ready) 0xFF1B6B45.toInt() else 0xFF8A5100.toInt())
            .setStyle(Notification.BigTextStyle().bigText(detail))
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .build()
        runCatching { nm.notify(NID, n) }
    }

    fun clear(ctx: Context) {
        lastKey = ""
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(NID) }
    }
}
