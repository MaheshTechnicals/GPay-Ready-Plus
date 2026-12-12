package com.gpayreadyplus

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
    const val NID = 4242

    private var lastKey = ""
    private var lastAt = 0L

    /** Forget what was last shown, so the next [post] always draws (the service may have replaced it). */
    fun invalidate() { lastKey = "" }

    internal fun formatCheckedAt(
        timeMs: Long,
        tz: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): String {
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply { timeZone = tz }
        return "Checked at ${fmt.format(java.util.Date(timeMs))}"
    }

    fun post(ctx: Context, ongoing: Boolean = GpayWatchService.running) {
        val s = GpayFix.payState(ctx)
        // The screen and watcher poll every couple of seconds; only touch the notification when it
        // changed or once a minute (so "Checked at HH:mm" stays fresh when non-ongoing).
        val key = "${s.a11yOn}${s.devOn}${s.usbOn}${s.wirelessOn}$ongoing"
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastAt < 60_000) return
        lastKey = key; lastAt = now
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NID, build(ctx, ongoing)) }
    }

    /** The status card. Also used as the watcher's foreground notification when running; when the
     *  watcher is off, posted non-ongoing with a "Checked at HH:mm" timestamp so it never goes stale
     *  pinned in the shade. */
    fun build(ctx: Context, ongoing: Boolean = GpayWatchService.running): Notification {
        val s = GpayFix.payState(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm?.createNotificationChannel(
                NotificationChannel(CH, "Pay-ready status", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        val items = buildList {
            add("Accessibility" to s.a11yOn)
            add("Developer options" to s.devOn)
            add("USB debugging" to s.usbOn)
            if (s.wirelessOn) add("Wireless debugging" to true)
        }
        val stillOn = items.filter { it.second }.map { it.first }
        val title = if (s.ready) "Ready to pay" else "Not ready to pay yet"
        val short = if (s.ready) "Accessibility, developer options and debugging are off"
        else "Still on: " + stillOn.joinToString(", ")
        val checkedLabel = if (!ongoing) formatCheckedAt(System.currentTimeMillis()) else null
        val inbox = Notification.InboxStyle().setBigContentTitle(title).also { st ->
            items.forEach { (name, on) -> st.addLine(if (on) "\u25CF  $name is ON" else "\u2713  $name is off") }
            if (checkedLabel != null) st.setSummaryText(checkedLabel)
        }
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(title)
            .setContentText(short)
            .apply { if (checkedLabel != null) setSubText(checkedLabel) }
            .setColor(if (s.ready) 0xFF1B6B45.toInt() else 0xFF8A5100.toInt())
            .setStyle(inbox)
            .setCategory(Notification.CATEGORY_STATUS)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .build()
    }

    /** Turn the status card off. While the watcher is running its foreground notification can't be
     *  removed, so it is swapped for the minimal one instead — never two notifications. */
    fun clear(ctx: Context) {
        lastKey = ""
        if (GpayWatchService.running) { runCatching { GpayWatchService.start(ctx) }; return }
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(NID) }
    }
}
