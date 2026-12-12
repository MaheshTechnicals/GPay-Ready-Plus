package com.gpayreadyplus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder

/**
 * The automation (Usage Access, NOT accessibility): a lightweight foreground service that watches the
 * foreground app via [UsageStatsManager] and, when Google Pay comes to the front, turns accessibility
 * OFF — then turns it back ON when you leave Google Pay. So your accessibility apps (MacroDroid,
 * launchers) are only off while you're actually in Google Pay, and restored the moment you close it.
 *
 * Uses Usage Access, which does NOT need accessibility, ADB or root — just the one-time Usage Access
 * grant in Settings. Polls ~every 1.5 s; self-stops if the automation is turned off.
 */
class GpayWatchService : Service() {

    private var thread: HandlerThread? = null
    private lateinit var handler: Handler
    private var lastQuery = 0L
    /** The last-known foreground package — STICKY: it is only updated when a new foreground event
     *  arrives, so "no new event this tick" (sitting in an app, or idle on home) doesn't look like
     *  "left the app". null = we haven't observed any foreground yet (no Usage Access signal). */
    private var currentFg: String? = null
    private var lastTargetAt = 0L
    /** Only restore after we've actually SEEN a target app in the foreground and then left it. Without
     *  this latch, tapping the manual fix from a non-target screen (the app, a tile) would be undone
     *  instantly — the watcher would see "accessibility off, not in a target" and restore right away. */
    private var armed = false
    /** The target app we were most recently inside — decides whether leaving restores (some apps,
     *  e.g. food-delivery / shopping apps that deep-link into Google Pay to pay, are set NOT to
     *  restore on close, so leaving them keeps accessibility off on the way to Google Pay). */
    private var lastTarget: String? = null
    /** Set when we left an app that is set NOT to restore on close (it hands off to Google Pay). While
     *  held, the "fix was left pending" fallback below must not undo that on purpose. */
    private var held = false
    private var retries = 0
    private var gaveUp = false
    /** Already told the user about this visit to a target app (one alert per open, not per tick). */
    private var announced = false
    /** The first pass only learns what is in front now; it must not replay old visits as new ones. */
    private var seeded = false
    private var pendingRestorePkg: String? = null
    private var pendingRestoreGen: Long = 0L
    private var restoreQueued = false
    private var lastEventTimeMs = 0L
    private var lastEventPkg: String? = null
    private var usageWarned = false
    private var screenOn = true
    @Volatile private var destroyed = false
    private val wakeLockGuard = Any()
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    private fun inTargetApp(): Boolean {
        val fg = currentFg ?: return false
        return GpayFix.isTarget(this, fg)
    }

    private fun syncWakeLock() {
        val want = shouldHoldWakeLock(
            screenOn = screenOn,
            armed = armed,
            restoreQueued = restoreQueued,
            inTargetApp = inTargetApp(),
        )
        if (want) acquireWakeLock(wakeLockTimeoutMs(GpayFix.restoreDelaySec(this)))
        else releaseWakeLock()
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        synchronized(wakeLockGuard) {
            if (destroyed) return
            val wl = wakeLock ?: getSystemService(android.os.PowerManager::class.java)
                ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG)
                ?.apply { setReferenceCounted(false) }
                ?.also { wakeLock = it }
                ?: return
            if (!wl.isHeld) runCatching { wl.acquire(timeoutMs) }
        }
    }

    private fun releaseWakeLock() {
        synchronized(wakeLockGuard) {
            runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        }
    }

    private fun cancelQueuedRestore() {
        if (::handler.isInitialized) handler.removeCallbacks(restoreTask)
        restoreQueued = false
    }

    private val restoreTask = Runnable {
        restoreQueued = false
        try {
            val app = applicationContext
            val currentGen = GpayFix.fixGeneration(app)
            if (GpayFix.shouldAbortQueuedRestore(pendingRestoreGen, currentGen, GpayFix.autoEnabled(app), GpayFix.isTarget(app, currentFg))) {
                return@Runnable
            }
            val leaving = pendingRestorePkg
            val name = leaving?.let { GpayFix.labelFor(app, it) } ?: "App"
            val res = GpayFix.restoreAllForGeneration(app, pendingRestoreGen) ?: return@Runnable
            when (res) {
                is GpayFix.RestoreResult.Restored -> {
                    retries = 0
                    gaveUp = false
                    held = false
                    if (res.count > 0) Alerts.show(app, "$name closed", "Accessibility is back on", true)
                    else Alerts.show(app, "$name closed", "Everything is back to normal", true)
                }
                GpayFix.RestoreResult.Nothing -> {
                    retries = 0
                    gaveUp = false
                    held = false
                }
                GpayFix.RestoreResult.Failed -> {
                    val decision = decideOnRestoreFailure(retries, System.currentTimeMillis())
                    retries = decision.nextRetries
                    gaveUp = decision.gaveUp
                    if (decision.shouldRetry) {
                        armed = true
                        lastTargetAt = decision.nextLastTargetAt
                        Alerts.show(app, "Couldn't restore settings", "Setup permission may have been revoked", false)
                    } else {
                        armed = false
                        Alerts.attention(
                            app,
                            "Couldn't restore settings",
                            "Auto restore stopped retrying. Tap to open GPay Ready Plus.",
                        )
                    }
                }
            }
        } finally {
            releaseWakeLock()
            if (!shouldContinuePolling(screenOn, armed, restoreQueued) && ::handler.isInitialized) {
                handler.removeCallbacks(poll)
            }
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            // An exception here would take the whole app process down, so never let one escape.
            runCatching { tick() }
            // Fast while a target app is in front or a restore is pending; relaxed otherwise.
            // Stop once screen is off and no restore remains pending.
            if (shouldContinuePolling(screenOn, armed, restoreQueued)) {
                handler.postDelayed(this, if (busy()) FAST_MS else IDLE_MS)
            }
        }
    }

    /** True when the next few seconds matter: we're in a target app or armed/queued to restore. */
    private fun busy(): Boolean {
        val fg = currentFg
        return shouldPollFast(
            armed = armed,
            restoreQueued = restoreQueued,
            inTargetApp = fg != null && GpayFix.isTarget(this, fg),
            gaveUp = gaveUp,
        )
    }

    /** Pause polling while the screen is off unless a restore is pending; once it runs, stop. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (!::handler.isInitialized) return
            val action = i?.action ?: return
            handler.post {
                when (action) {
                    Intent.ACTION_SCREEN_ON -> {
                        screenOn = true
                        releaseWakeLock()
                        handler.removeCallbacks(poll)
                        handler.post(poll)
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        screenOn = false
                        syncWakeLock()
                        if (!shouldContinuePolling(screenOn, armed, restoreQueued)) {
                            handler.removeCallbacks(poll)
                        }
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundSafe()) {
            // Android refused a background restart. Don't vanish silently: tell the user (tapping the
            // card opens the app, which is allowed to start the service again).
            Alerts.attention(applicationContext, "Auto restore stopped", "Android stopped it in the background. Tap to start it again.")
            stopSelf(); return START_NOT_STICKY
        }
        running = true
        destroyed = false
        held = GpayFix.isHeld(applicationContext)
        if (thread == null) {
            thread = HandlerThread("gpaywatch").apply { start() }
            handler = Handler(thread!!.looper)
            // Look back on the first poll so a restarted service still learns which app is in front
            // (it otherwise has no idea, and would never disable or restore anything).
            lastQuery = System.currentTimeMillis() - SEED_LOOKBACK_MS
            seeded = false
            lastTargetAt = System.currentTimeMillis()
            runCatching {
                registerReceiver(screenReceiver, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
                })
            }
            val pm = getSystemService(android.os.PowerManager::class.java)
            screenOn = pm == null || pm.isInteractive
            if (shouldContinuePolling(screenOn, armed, restoreQueued)) handler.post(poll)
        }
        return START_STICKY
    }

    private fun tick() {
        if (!GpayFix.autoEnabled(this)) {
            cancelQueuedRestore()
            releaseWakeLock()
            stopSelf()
            return
        }
        try {
            tickBody()
        } finally {
            syncWakeLock()
        }
        if (GpayFix.debugMode(applicationContext)) {
            try { DebugStatus.post(applicationContext, ongoing = true) } catch (_: Throwable) {}
        }
    }

    private fun tickBody() {
        held = GpayFix.isHeld(applicationContext)
        val ua = checkUsageAccessState(GpayFix.hasUsageAccess(this), usageWarned)
        usageWarned = ua.nextWarned
        if (ua.abortTick) {
            currentFg = null
            armed = false
            cancelQueuedRestore()
            if (ua.notifyOnce) {
                Alerts.attention(
                    applicationContext,
                    "Usage access turned off",
                    "Auto restore cannot see which app is open. Tap to allow it again.",
                )
            }
            return
        }
        val usm = getSystemService(UsageStatsManager::class.java) ?: return
        val now = System.currentTimeMillis()
        if (hasClockMovedBackwards(now, lastQuery, lastEventTimeMs)) {
            lastEventTimeMs = 0L
            lastEventPkg = null
            if (lastTargetAt > now) lastTargetAt = now
        }
        val events = usm.queryEvents(queryStartMs(now, lastQuery), now)
        lastQuery = now
        val e = UsageEvents.Event()
        // Walk EVERY event, not just the last one: a target app opened and closed between two polls
        // would otherwise never be noticed (no alert, no restore).
        var sawTarget: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                val pkg = e.packageName
                val ts = e.timeStamp
                if (seeded && !isNewForegroundEvent(ts, pkg, lastEventTimeMs, lastEventPkg)) continue
                lastEventTimeMs = ts
                lastEventPkg = pkg
                currentFg = pkg
                if (seeded && GpayFix.isTarget(this, pkg)) sawTarget = pkg
            }
        }
        seeded = true
        if (sawTarget != null) {
            cancelQueuedRestore()
            lastTarget = sawTarget
            armed = true
            if (GpayFix.shouldClearHeldOnTargetOpen(GpayFix.restoreOnClose(this, sawTarget))) {
                held = false
                GpayFix.setHeld(applicationContext, false)
            }
            gaveUp = false
            retries = 0
            lastTargetAt = now
        }

        // No foreground observed yet (e.g. Usage Access not granted) → no signal, do nothing.
        val fg = currentFg ?: return

        if (GpayFix.isTarget(this, fg)) {
            // In a target app: keep accessibility + dev/USB debugging OFF, and ARM restore for when
            // we leave. Cancel any pending restore immediately so we never restore mid-payment.
            cancelQueuedRestore()
            lastTargetAt = now
            lastTarget = fg
            armed = true
            if (GpayFix.shouldClearHeldOnTargetOpen(GpayFix.restoreOnClose(this, fg))) {
                held = false
                GpayFix.setHeld(applicationContext, false)
            }
            gaveUp = false
            retries = 0
            if (!GpayFix.payState(applicationContext).ready) GpayFix.disableForPay(applicationContext, fg)
            announceOpen(fg)
            return
        }

        // Opened and closed between two polls: still tell the user it happened.
        if (sawTarget != null && !announced) announceOpen(sawTarget)
        announced = false
        val fixAt = GpayFix.fixActiveAt(applicationContext)
        val restoreDelayMs = GpayFix.restoreDelaySec(this) * 1000L
        if (shouldQueueRestore(armed, fixAt, held, restoreQueued, gaveUp, lastTargetAt, now, restoreDelayMs)) {
            val app = applicationContext
            val leaving = lastTarget ?: GpayFix.fixTarget(app)
            armed = false
            if (leaving == null || GpayFix.restoreOnClose(app, leaving)) {
                // Kill the app we just left (+ Play Services) BEFORE restoring accessibility, then wait a
                // beat so their live AccessibilityStateChange listeners are gone first.
                leaving?.let { GpayFix.killBackground(app, it) }
                GpayFix.killBackground(app, GpayFix.GMS)
                pendingRestorePkg = leaving
                pendingRestoreGen = GpayFix.fixGeneration(app)
                restoreQueued = true
                handler.postDelayed(restoreTask, RESTORE_QUEUE_DELAY_MS)
            } else {
                held = true
                GpayFix.setHeld(app, true)
                val name = GpayFix.labelFor(app, leaving)
                Alerts.show(app, "$name closed", "Accessibility stays off for the next app", true)
            }
        }
    }

    private fun announceOpen(pkg: String) {
        if (announced) return
        announced = true
        val app = applicationContext
        val name = GpayFix.labelFor(app, pkg)
        val st = GpayFix.payState(app)
        when {
            st.ready -> Alerts.show(app, "$name is open", "Accessibility & debugging are off — safe to pay", true)
            !GpayFix.isWriteGranted(app) -> Alerts.show(app, "$name is open", "Setup permission missing — finish adb grant", false)
            else -> Alerts.show(app, "$name is open", "Still ON: ${st.activeLabels().joinToString(", ")}", false)
        }
    }

    /** Promote to foreground; false if the OS refuses (e.g. a background restart it won't allow). */
    private fun startForegroundSafe(): Boolean {
        val mgr = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mgr.createNotificationChannel(
                NotificationChannel(CH, "GPay auto", NotificationManager.IMPORTANCE_MIN),
            )
        }
        // One notification only: the status card doubles as the foreground notification when it's on;
        // when it's off, a minimal silent one stands in (hide it from Android's notification settings).
        DebugStatus.invalidate()
        val n = if (GpayFix.debugMode(this)) DebugStatus.build(this) else Notification.Builder(this, CH)
            .setContentTitle("Auto restore is on")
            .setContentText("Your accessibility services return when you close a selected app")
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(DebugStatus.NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(DebugStatus.NID, n)
            }
        }.isSuccess
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
        destroyed = true
        DebugStatus.invalidate()
        runCatching { unregisterReceiver(screenReceiver) }
        runCatching {
            if (::handler.isInitialized) {
                handler.removeCallbacks(poll)
            }
            cancelQueuedRestore()
        }
        releaseWakeLock()
        thread?.quitSafely()
        thread = null
    }

    companion object {
        private const val CH = "gpay_auto"
        @Volatile var running = false
        private const val FAST_MS = 750L
        private const val IDLE_MS = 1000L
        private const val SEED_LOOKBACK_MS = 2 * 60 * 60_000L
        /** Wait this long after Google Pay leaves the foreground before restoring accessibility, so a
         *  brief mid-payment background (OTP app, bank redirect) doesn't restore early and re-block. */
        private const val RESTORE_DELAY_MS = GpayFix.DEFAULT_RESTORE_DELAY_SEC * 1000L
        /** A pending fix whose app was never seen opening is undone after this long away from targets. */
        private const val STALE_FIX_MS = 45_000L
        private const val RESTORE_QUEUE_DELAY_MS = 1200L
        private const val RETRY_DELAY_MS = 10_000L
        private const val MAX_RETRIES = 5
        private const val WAKE_TAG = "GPayReadyPlus:PendingRestore"
        private const val WAKE_LOCK_MARGIN_MS = 15_000L

        internal data class UsageAccessDecision(
            val abortTick: Boolean,
            val notifyOnce: Boolean,
            val nextWarned: Boolean,
        )

        internal fun checkUsageAccessState(hasAccess: Boolean, alreadyWarned: Boolean): UsageAccessDecision =
            if (!hasAccess) {
                UsageAccessDecision(abortTick = true, notifyOnce = !alreadyWarned, nextWarned = true)
            } else {
                UsageAccessDecision(abortTick = false, notifyOnce = false, nextWarned = false)
            }

        internal fun isNewForegroundEvent(
            eventTimeMs: Long,
            eventPkg: String?,
            lastTimeMs: Long,
            lastPkg: String?,
        ): Boolean = eventTimeMs > lastTimeMs || (eventTimeMs == lastTimeMs && eventPkg != lastPkg)

        internal data class RetryDecision(
            val nextRetries: Int,
            val shouldRetry: Boolean,
            val gaveUp: Boolean,
            val nextLastTargetAt: Long,
        )

        internal fun decideOnRestoreFailure(
            currentRetries: Int,
            now: Long,
            maxRetries: Int = MAX_RETRIES,
            retryDelayMs: Long = RETRY_DELAY_MS,
        ): RetryDecision {
            val next = currentRetries + 1
            return if (next <= maxRetries) {
                RetryDecision(
                    nextRetries = next,
                    shouldRetry = true,
                    gaveUp = false,
                    nextLastTargetAt = now + retryDelayMs,
                )
            } else {
                RetryDecision(
                    nextRetries = 0,
                    shouldRetry = false,
                    gaveUp = true,
                    nextLastTargetAt = now,
                )
            }
        }

        internal fun shouldQueueRestore(
            armed: Boolean,
            fixAt: Long,
            held: Boolean,
            restoreQueued: Boolean,
            gaveUp: Boolean,
            lastTargetAt: Long,
            now: Long,
            restoreDelayMs: Long = RESTORE_DELAY_MS,
        ): Boolean {
            if (gaveUp || restoreQueued) return false
            val sinceActive = maxOf(lastTargetAt, if (fixAt != 0L) fixAt else 0L)
            if (now - sinceActive < restoreDelayMs) return false
            val staleFixMs = GpayFix.effectiveStaleFixMs(restoreDelayMs, STALE_FIX_MS)
            val stale = fixAt != 0L && !held && now - fixAt >= staleFixMs
            return armed || stale
        }
        internal fun shouldPollFast(
            armed: Boolean,
            restoreQueued: Boolean,
            inTargetApp: Boolean,
            gaveUp: Boolean,
        ): Boolean = !gaveUp && (armed || restoreQueued || inTargetApp)

        internal fun shouldContinuePolling(
            screenOn: Boolean,
            armed: Boolean,
            restoreQueued: Boolean,
        ): Boolean = screenOn || armed || restoreQueued

        internal fun hasClockMovedBackwards(now: Long, lastQuery: Long, lastEventTimeMs: Long): Boolean =
            now < lastQuery || (lastEventTimeMs > 0L && now < lastEventTimeMs)

        internal fun queryStartMs(now: Long, lastQuery: Long): Long =
            maxOf(0L, minOf(lastQuery, now) - 2000L)

        internal fun shouldHoldWakeLock(
            screenOn: Boolean,
            armed: Boolean,
            restoreQueued: Boolean,
            inTargetApp: Boolean,
        ): Boolean = !screenOn && (armed || restoreQueued) && !inTargetApp

        internal fun wakeLockTimeoutMs(restoreDelaySec: Int): Long =
            restoreDelaySec * 1000L + WAKE_LOCK_MARGIN_MS

        fun start(ctx: Context) {
            val i = Intent(ctx, GpayWatchService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, GpayWatchService::class.java)) }
        }
    }
}
