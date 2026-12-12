package com.gpayreadyplus

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityManager

/**
 * The whole fix, in one object. Google Pay India started blocking payments when any accessibility
 * service that looks like an automation tool (MacroDroid, launchers, etc.) is enabled. Those are
 * legitimate apps, so the fix is simply to turn accessibility OFF while you pay and turn it back ON
 * after — exactly the state Google Pay's check wants — then nudge the cached state by killing the
 * Google Pay / Play Services background processes so they re-check on next open.
 *
 * Everything here is a documented, no-root mechanism:
 *  - Accessibility on/off: writing the `enabled_accessibility_services` secure setting, which needs
 *    WRITE_SECURE_SETTINGS. That permission is granted ONCE over adb (see the README) — no root.
 *  - Killing background processes: ActivityManager.killBackgroundProcesses, which only needs the
 *    normal KILL_BACKGROUND_PROCESSES permission (auto-granted). It is NOT a full `am force-stop`
 *    (it won't stop a running foreground service) but it drops the cached process.
 *
 * No Shizuku, no root, no wireless/USB debugging left on (banking apps read that state).
 */
object GpayFix {
    const val GPAY = "com.google.android.apps.nbu.paisa.user" // Google Pay India (Tez)
    const val GMS = "com.google.android.gms"                   // Google Play services
    private const val TAG = "GPAYREADY"

    private const val PREFS = "gpayreadyplus"
    private const val KEY_SAVED = "saved_a11y"
    private const val KEY_A11Y_OWED = "a11y_owed"
    private const val KEY_DEV_OWED = "dev_owed"
    private const val KEY_OWED_MIGRATED = "owed_migrated"
    private const val KEY_EXTERNAL_AUTO = "external_automation"
    private const val KEY_DISPATCH_TOKEN = "dispatch_token"
    // Persisted "the fix turned things off and has not restored yet" marker. Survives the watcher
    // service being killed/restarted, which is what lets restore still happen afterwards.
    private const val KEY_FIX_AT = "fix_active_at"
    private const val KEY_FIX_PKG = "fix_active_pkg"
    private const val KEY_FIX_GEN = "fix_generation"
    private const val KEY_HELD = "fix_held"
    private const val KEY_AUTO = "auto_enabled"

    internal val stateLock = Any()
    private const val KEY_TARGET = "target_pkg"      // legacy single (migrated)
    private const val KEY_TARGETS = "target_pkgs"    // newline-joined, ordered; first = primary

    data class AppItem(val pkg: String, val label: String)

    /** The apps the fix targets + the automation watches (default [Google Pay]; user can pick several). */
    /** Whether the app is on this phone — the default Google Pay entry is not on every phone. */
    fun isInstalled(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0); true }.getOrDefault(false)

    fun targetPackages(ctx: Context): List<String> {
        // The key being present (even if empty) means the user chose their own list; only a fresh
        // install, which has never saved one, falls back to Google Pay.
        if (prefs(ctx).contains(KEY_TARGETS)) {
            return prefs(ctx).getString(KEY_TARGETS, "").orEmpty().split("\n").filter { it.isNotBlank() }
        }
        // migrate the old single-app setting
        return listOf(prefs(ctx).getString(KEY_TARGET, GPAY).orEmpty().ifBlank { GPAY })
    }

    fun setTargetPackages(ctx: Context, pkgs: List<String>) {
        val clean = pkgs.distinct().filter { it.isNotBlank() }
        val dropped = targetPackages(ctx).filterNot { it in clean }
        prefs(ctx).edit().putString(KEY_TARGETS, clean.joinToString("\n")).apply()
        dropped.forEach { releaseApp(ctx, it) }
    }

    /** Free what an app that left the list was holding: its tile slot, icon and restore override. */
    private fun releaseApp(ctx: Context, pkg: String) {
        for (i in 0 until TILE_SLOTS) if (tileSlotApp(ctx, i) == pkg) { setTileSlotApp(ctx, i, null); setTileIcon(ctx, i, "") }
        setRestoreOnClose(ctx, pkg, true)
    }

    /** Remove one app from the selection, freeing its QS-tile slot and clearing its per-app restore
     *  override. Returns a function that puts everything back exactly as it was (for an Undo). */
    fun removeTarget(ctx: Context, pkg: String): () -> Unit {
        val list = targetPackages(ctx)
        val slots = (0 until TILE_SLOTS).filter { tileSlotApp(ctx, it) == pkg }.map { it to tileIcon(ctx, it) }
        val restore = restoreOnClose(ctx, pkg)
        setTargetPackages(ctx, list.filterNot { it == pkg })
        return {
            setTargetPackages(ctx, list)
            slots.forEach { (slot, icon) -> setTileSlotApp(ctx, slot, pkg); setTileIcon(ctx, slot, icon) }
            setRestoreOnClose(ctx, pkg, restore)
        }
    }

    fun isLaunchable(ctx: Context, pkg: String): Boolean = runCatching {
        isInstalled(ctx, pkg) && ctx.packageManager.getLaunchIntentForPackage(pkg) != null
    }.getOrDefault(false)

    internal fun selectPrimaryTarget(targets: List<String>, isLaunchable: (String) -> Boolean): String? =
        targets.firstOrNull { isLaunchable(it) }

    internal fun canDisableForTarget(openRequested: Boolean, launchable: Boolean): Boolean =
        !openRequested || launchable

    /** The first installed, launchable selected app (null if none). */
    fun primaryTarget(ctx: Context): String? =
        selectPrimaryTarget(targetPackages(ctx)) { isLaunchable(ctx, it) }
    fun isTarget(ctx: Context, pkg: String?): Boolean = pkg != null && pkg in targetPackages(ctx)

    private fun labelOf(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun primaryLabel(ctx: Context): String =
        primaryTarget(ctx)?.let { labelOf(ctx, it) } ?: "No app selected"

    /** "Google Pay" for one, or "Google Pay +2" for several. */
    fun targetsLabel(ctx: Context): String {
        val pkgs = targetPackages(ctx).filter { isLaunchable(ctx, it) }
        val firstPkg = pkgs.firstOrNull() ?: return "No app selected"
        val first = labelOf(ctx, firstPkg)
        return if (pkgs.size <= 1) first else "$first +${pkgs.size - 1}"
    }

    /** Installed apps that have a launcher entry, for the picker (A→Z). */
    fun launchableApps(ctx: Context): List<AppItem> = runCatching {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(main, 0)
            .map { AppItem(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    fun labelFor(ctx: Context, pkg: String): String = labelOf(ctx, pkg)

    // --- per-app "restore accessibility when this app closes" (default ON) ---
    // Apps in this set do NOT restore when you leave them — for affiliated apps (food delivery,
    // shopping) that DEEP-LINK into Google Pay to pay: leaving them means heading to GPay, so
    // accessibility must stay off, not snap back on.
    private const val KEY_NO_RESTORE = "no_restore_pkgs"
    fun noRestoreSet(ctx: Context): Set<String> =
        prefs(ctx).getString(KEY_NO_RESTORE, "").orEmpty().split("\n").filter { it.isNotBlank() }.toSet()
    fun restoreOnClose(ctx: Context, pkg: String?): Boolean = pkg != null && pkg !in noRestoreSet(ctx)
    fun setRestoreOnClose(ctx: Context, pkg: String, on: Boolean) {
        val s = noRestoreSet(ctx).toMutableSet()
        if (on) s.remove(pkg) else s.add(pkg)
        prefs(ctx).edit().putString(KEY_NO_RESTORE, s.joinToString("\n")).apply()
    }

    // --- per-app Quick Settings tile slots (a fixed pool of manifest-declared tiles) ---
    const val TILE_SLOTS = 5
    fun tileSlotApp(ctx: Context, slot: Int): String? = prefs(ctx).getString("qs_slot_$slot", null)
    fun setTileSlotApp(ctx: Context, slot: Int, pkg: String?) =
        prefs(ctx).edit().putString("qs_slot_$slot", pkg).apply()
    /** Return the slot already assigned to [pkg], else the first free slot, else null if all 5 are used. */
    internal fun findFreeOrExistingTileSlot(slots: List<String?>, pkg: String): Int? {
        val existing = slots.indexOfFirst { it == pkg }
        if (existing >= 0) return existing
        val free = slots.indexOfFirst { it.isNullOrBlank() }
        return if (free >= 0) free else null
    }

    fun freeOrExistingTileSlot(ctx: Context, pkg: String): Int? =
        findFreeOrExistingTileSlot((0 until TILE_SLOTS).map { tileSlotApp(ctx, it) }, pkg)

    fun tileSlotEntries(ctx: Context): List<Pair<Int, String?>> =
        (0 until TILE_SLOTS).map { it to tileSlotApp(ctx, it) }

    /** Per-tile icon spec: "" = the target app's own logo; "d:<drawable>" = a built-in white glyph that
     *  tints like the system Quick Settings icons; "e:<emoji>" = a custom emoji / Unicode symbol. */
    fun tileIcon(ctx: Context, slot: Int): String = prefs(ctx).getString("qs_icon_$slot", "").orEmpty()
    fun setTileIcon(ctx: Context, slot: Int, spec: String) =
        prefs(ctx).edit().putString("qs_icon_$slot", spec.trim()).apply()

    // These secure-setting keys are stable string constants.
    private const val ENABLED_A11Y = "enabled_accessibility_services"
    private const val A11Y_ENABLED = "accessibility_enabled"

    // Developer-options / debugging keys (Settings.Global) — writable with WRITE_SECURE_SETTINGS.
    private const val DEV = "development_settings_enabled"
    private const val ADB = "adb_enabled"
    private const val ADB_WIFI = "adb_wifi_enabled"
    private const val KEY_SAVED_DEV = "saved_dev"
    private const val KEY_SAVED_ADB = "saved_adb"
    private const val KEY_SAVED_ADB_WIFI = "saved_adb_wifi"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isWriteGranted(ctx: Context): Boolean =
        ctx.checkCallingOrSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    /** Normalize `pkg/.Cls` and `pkg/pkg.Cls` to lowercase `pkg/pkg.cls` for consistent matching. */
    fun canonicalComponent(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val slash = trimmed.indexOf('/')
        if (slash <= 0 || slash == trimmed.lastIndex) return trimmed.lowercase()
        val pkg = trimmed.substring(0, slash)
        val cls = trimmed.substring(slash + 1)
        val fullCls = if (cls.startsWith(".")) "$pkg$cls" else cls
        return "$pkg/$fullCls".lowercase()
    }

    /** Accessibility counts as "on" while any service the user has NOT chosen to keep is enabled. */
    fun accessibilityOn(ctx: Context): Boolean {
        val keep = keepSet(ctx)
        val rawOn = Settings.Secure.getString(ctx.contentResolver, ENABLED_A11Y).orEmpty()
            .split(":").any { it.isNotBlank() && canonicalComponent(it) !in keep }
        if (rawOn) return true
        return hasLiveNonKeptService(ctx, keep)
    }

    private fun hasLiveNonKeptService(ctx: Context, keep: Set<String>): Boolean = runCatching {
        val am = ctx.getSystemService(AccessibilityManager::class.java) ?: return false
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { info ->
            val si = info.resolveInfo?.serviceInfo ?: return@any false
            val comp = canonicalComponent(ComponentName(si.packageName, si.name).flattenToString())
            comp !in keep
        }
    }.getOrDefault(false)

    // --- services the user wants to stay ON while paying (e.g. a gesture-navigation app) ---
    private const val KEY_KEEP = "keep_on"
    fun keepSet(ctx: Context): Set<String> =
        prefs(ctx).getString(KEY_KEEP, "").orEmpty()
            .split(":").map { canonicalComponent(it) }.filter { it.isNotBlank() }.toSet()
    fun setKept(ctx: Context, component: String, on: Boolean) {
        val norm = canonicalComponent(component)
        if (norm.isBlank()) return
        val next = keepSet(ctx).toMutableSet()
        if (on) next.add(norm) else next.remove(norm)
        prefs(ctx).edit().putString(KEY_KEEP, next.joinToString(":")).apply()
    }

    fun devOptionsOn(ctx: Context): Boolean =
        runCatching { Settings.Global.getInt(ctx.contentResolver, DEV, 0) == 1 }.getOrDefault(false)
    fun usbDebugOn(ctx: Context): Boolean =
        runCatching { Settings.Global.getInt(ctx.contentResolver, ADB, 0) == 1 }.getOrDefault(false)
    fun wirelessDebugOn(ctx: Context): Boolean =
        runCatching { Settings.Global.getInt(ctx.contentResolver, ADB_WIFI, 0) == 1 }.getOrDefault(false)

    /** The things banking apps dislike; [ready] = all OFF. */
    data class PayState(
        val a11yOn: Boolean,
        val devOn: Boolean,
        val usbOn: Boolean,
        val wirelessOn: Boolean = false,
    ) {
        val ready: Boolean get() = !a11yOn && !devOn && !usbOn && !wirelessOn
        fun activeLabels(): List<String> = listOfNotNull(
            "Accessibility".takeIf { a11yOn },
            "Developer options".takeIf { devOn },
            "USB debugging".takeIf { usbOn },
            "Wireless debugging".takeIf { wirelessOn },
        )
    }
    fun payState(ctx: Context) = PayState(accessibilityOn(ctx), devOptionsOn(ctx), usbDebugOn(ctx), wirelessDebugOn(ctx))

    /** App-Info screen for a package — used for a REAL "Force stop" (flushes the cached block that the
     *  no-root [killBackground] cannot), e.g. Play Services when Google Pay is stuck in a blocked state. */
    fun appInfoIntent(pkg: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** When the fix last turned things off and hasn't restored yet (0 = nothing pending). */
    fun fixActiveAt(ctx: Context): Long = synchronized(stateLock) { prefs(ctx).getLong(KEY_FIX_AT, 0L) }
    /** Monotonic counter bumped on every [disableForPay], so stale queued restores abort. */
    fun fixGeneration(ctx: Context): Long = synchronized(stateLock) { prefs(ctx).getLong(KEY_FIX_GEN, 0L) }
    /** The app the pending fix was run for (null if unknown). */
    fun fixTarget(ctx: Context): String? = synchronized(stateLock) { prefs(ctx).getString(KEY_FIX_PKG, null) }
    private fun markFixLocked(ctx: Context, pkg: String?, keepTime: Boolean) {
        val p = prefs(ctx)
        val e = p.edit()
        if (!keepTime || p.getLong(KEY_FIX_AT, 0L) == 0L) e.putLong(KEY_FIX_AT, System.currentTimeMillis())
        if (pkg != null) e.putString(KEY_FIX_PKG, pkg)
        e.commit()
    }
    /** After a reboot a "pending" fix is stale: the user may have restarted on purpose to clear Google
     *  Pay's latch and wants accessibility to STAY off until they have paid. Forget the marker (the saved
     *  service list + owed flags stay), so only opening a target app again re-arms the restore. */
    fun forgetPendingFix(ctx: Context) = synchronized(stateLock) { clearFixLocked(ctx) }
    private fun clearFixLocked(ctx: Context) {
        prefs(ctx).edit().remove(KEY_FIX_AT).remove(KEY_FIX_PKG).commit()
    }
    fun isHeld(ctx: Context): Boolean = synchronized(stateLock) { prefs(ctx).getBoolean(KEY_HELD, false) }
    fun setHeld(ctx: Context, held: Boolean) {
        val _ = synchronized(stateLock) { prefs(ctx).edit().putBoolean(KEY_HELD, held).commit() }
    }
    private fun clearFixIfSettledLocked(ctx: Context) {
        if (!isA11yOwedLocked(ctx) && !isDevOwedLocked(ctx)) {
            clearFixLocked(ctx)
            prefs(ctx).edit().remove(KEY_HELD).commit()
        }
    }

    /** Union of two colon-separated service lists, keeping order and dropping blanks/duplicates. */
    internal fun mergeServices(a: String, b: String): String =
        (a.split(":") + b.split(":")).filter { it.isNotBlank() }.distinctBy { canonicalComponent(it) }.joinToString(":")

    // --- pure state-model helpers (unit-tested on JVM) ---

    sealed class RestoreResult {
        data class Restored(val count: Int) : RestoreResult()
        data object Nothing : RestoreResult()
        data object Failed : RestoreResult()
    }

    internal data class MigrationPlan(val a11yOwed: Boolean, val devOwed: Boolean)
    internal data class A11yDisablePlan(
        val nothingToDisable: Boolean,
        val nextSaved: String,
        val nextOwed: Boolean,
        val nextSetting: String,
        val nextEnabledFlag: Int,
    )
    internal data class A11yRestorePlan(val shouldRestore: Boolean, val nextSetting: String, val restoredCount: Int)
    internal data class DevDisablePlan(
        val nextSavedDev: Int,
        val nextSavedAdb: Int,
        val nextSavedWifi: Int,
        val nextOwed: Boolean,
        val anyCurrentlyOn: Boolean,
    )
    internal enum class RunBroadcastAction { RUN, RESTORE, IGNORE }

    internal fun planMigration(
        savedA11y: String,
        fixActiveAt: Long,
        currentA11ySetting: String,
        savedDev: Int,
        savedAdb: Int,
        savedWifi: Int,
    ): MigrationPlan {
        val a11yOwed = savedA11y.isNotBlank() && (fixActiveAt != 0L || currentA11ySetting.isBlank())
        val devOwed = fixActiveAt != 0L && (savedDev == 1 || savedAdb == 1 || savedWifi == 1)
        return MigrationPlan(a11yOwed = a11yOwed, devOwed = devOwed)
    }

    internal fun planDisableAccessibility(
        currentRaw: String,
        keepSet: Set<String>,
        savedRaw: String,
        a11yOwed: Boolean,
    ): A11yDisablePlan {
        val entries = currentRaw.split(":").filter { it.isNotBlank() }
        val toDisable = entries.filter { canonicalComponent(it) !in keepSet }
        if (toDisable.isEmpty()) {
            return A11yDisablePlan(
                nothingToDisable = true,
                nextSaved = savedRaw,
                nextOwed = a11yOwed,
                nextSetting = currentRaw,
                nextEnabledFlag = if (entries.isEmpty()) 0 else 1,
            )
        }
        val toDisableStr = toDisable.joinToString(":")
        val nextSaved = if (a11yOwed) mergeServices(savedRaw, toDisableStr) else toDisableStr
        val kept = entries.filter { canonicalComponent(it) in keepSet }
        return A11yDisablePlan(
            nothingToDisable = false,
            nextSaved = nextSaved,
            nextOwed = true,
            nextSetting = kept.joinToString(":"),
            nextEnabledFlag = if (kept.isEmpty()) 0 else 1,
        )
    }

    internal fun planRestoreAccessibility(
        currentRaw: String,
        savedRaw: String,
        a11yOwed: Boolean,
    ): A11yRestorePlan {
        if (!a11yOwed) {
            return A11yRestorePlan(shouldRestore = false, nextSetting = currentRaw, restoredCount = 0)
        }
        if (savedRaw.isBlank()) {
            return A11yRestorePlan(shouldRestore = true, nextSetting = currentRaw, restoredCount = 0)
        }
        val nextSetting = mergeServices(currentRaw, savedRaw)
        val count = savedRaw.split(":").count { it.isNotBlank() }
        return A11yRestorePlan(shouldRestore = true, nextSetting = nextSetting, restoredCount = count)
    }

    internal fun combineRestoreResults(
        a11yOwed: Boolean,
        a11yRes: RestoreResult,
        devOwed: Boolean,
        devRes: RestoreResult,
    ): RestoreResult {
        if (!a11yOwed && !devOwed) return RestoreResult.Nothing
        if ((a11yOwed && a11yRes is RestoreResult.Failed) || (devOwed && devRes is RestoreResult.Failed)) {
            return RestoreResult.Failed
        }
        val count = (a11yRes as? RestoreResult.Restored)?.count ?: 0
        return RestoreResult.Restored(count)
    }

    internal fun planDisableDevOptions(
        curDev: Int,
        curAdb: Int,
        curWifi: Int,
        savedDev: Int,
        savedAdb: Int,
        savedWifi: Int,
        devOwed: Boolean,
    ): DevDisablePlan {
        val baseDev = if (devOwed) savedDev else 0
        val baseAdb = if (devOwed) savedAdb else 0
        val baseWifi = if (devOwed) savedWifi else 0
        val nextDev = if (curDev == 1) 1 else baseDev
        val nextAdb = if (curAdb == 1) 1 else baseAdb
        val nextWifi = if (curWifi == 1) 1 else baseWifi
        val anyOn = curDev == 1 || curAdb == 1 || curWifi == 1
        return DevDisablePlan(
            nextSavedDev = nextDev,
            nextSavedAdb = nextAdb,
            nextSavedWifi = nextWifi,
            nextOwed = devOwed || anyOn,
            anyCurrentlyOn = anyOn,
        )
    }

    internal fun decideRunBroadcast(externalAllowed: Boolean, action: String?): RunBroadcastAction {
        if (!externalAllowed) return RunBroadcastAction.IGNORE
        return when (action) {
            RunReceiver.ACTION_RUN -> RunBroadcastAction.RUN
            RunReceiver.ACTION_RESTORE -> RunBroadcastAction.RESTORE
            else -> RunBroadcastAction.IGNORE
        }
    }

    internal fun shouldLaunchAfterFix(ready: Boolean, openRequested: Boolean): Boolean =
        openRequested && ready

    internal fun canDisableForPay(writeGranted: Boolean): Boolean = writeGranted

    internal fun shouldRestoreOnAutoDisable(anythingOwed: Boolean): Boolean = anythingOwed

    internal fun effectiveStaleFixMs(restoreDelayMs: Long, minStaleMs: Long = 45_000L): Long =
        maxOf(minStaleMs, restoreDelayMs + 30_000L)

    internal fun shouldClearHeldOnTargetOpen(restoreOnClose: Boolean): Boolean = restoreOnClose

    internal fun removeServiceFromSaved(savedRaw: String, component: String): Pair<String, Boolean> {
        val target = canonicalComponent(component)
        val remaining = savedRaw.split(":")
            .filter { it.isNotBlank() && canonicalComponent(it) != target }
        val nextSaved = remaining.joinToString(":")
        return nextSaved to nextSaved.isNotBlank()
    }

    internal fun shouldAbortQueuedRestore(
        capturedGen: Long,
        currentGen: Long,
        autoEnabled: Boolean,
        inTargetApp: Boolean,
    ): Boolean = !autoEnabled || inTargetApp || capturedGen != currentGen

    internal fun isDispatchAuthorized(tokenExtra: String?, expectedToken: String, externalAllowed: Boolean): Boolean {
        if (externalAllowed) return true
        if (tokenExtra.isNullOrBlank() || expectedToken.isBlank()) return false
        return java.security.MessageDigest.isEqual(tokenExtra.toByteArray(), expectedToken.toByteArray())
    }

    private fun ensureMigratedLocked(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean(KEY_OWED_MIGRATED, false)) return
        val curA11y = runCatching { Settings.Secure.getString(ctx.contentResolver, ENABLED_A11Y).orEmpty() }.getOrDefault("")
        val m = planMigration(
            savedA11y = p.getString(KEY_SAVED, "").orEmpty(),
            fixActiveAt = p.getLong(KEY_FIX_AT, 0L),
            currentA11ySetting = curA11y,
            savedDev = p.getInt(KEY_SAVED_DEV, 0),
            savedAdb = p.getInt(KEY_SAVED_ADB, 0),
            savedWifi = p.getInt(KEY_SAVED_ADB_WIFI, 0),
        )
        p.edit().apply {
            putBoolean(KEY_A11Y_OWED, m.a11yOwed)
            putBoolean(KEY_DEV_OWED, m.devOwed)
            putBoolean(KEY_OWED_MIGRATED, true)
            if (!m.a11yOwed) remove(KEY_SAVED)
            if (!m.devOwed) {
                remove(KEY_SAVED_DEV)
                remove(KEY_SAVED_ADB)
                remove(KEY_SAVED_ADB_WIFI)
            }
            commit()
        }
    }

    private fun isA11yOwedLocked(ctx: Context): Boolean {
        ensureMigratedLocked(ctx)
        return prefs(ctx).getBoolean(KEY_A11Y_OWED, false)
    }

    private fun isDevOwedLocked(ctx: Context): Boolean {
        ensureMigratedLocked(ctx)
        return prefs(ctx).getBoolean(KEY_DEV_OWED, false)
    }

    fun isA11yOwed(ctx: Context): Boolean = synchronized(stateLock) { isA11yOwedLocked(ctx) }
    fun isDevOwed(ctx: Context): Boolean = synchronized(stateLock) { isDevOwedLocked(ctx) }
    fun isAnythingOwed(ctx: Context): Boolean = synchronized(stateLock) {
        isA11yOwedLocked(ctx) || isDevOwedLocked(ctx)
    }

    /** Save the currently-enabled non-kept accessibility services and turn them OFF.
     *  If nothing non-kept is currently enabled, leaves saved state and `a11y_owed` untouched so a
     *  post-reboot run never overwrites previously owed services. */
    fun disableAccessibility(ctx: Context): Boolean = synchronized(stateLock) {
        disableAccessibilityLocked(ctx)
    }

    private fun disableAccessibilityLocked(ctx: Context): Boolean = runCatching {
        ensureMigratedLocked(ctx)
        val p = prefs(ctx)
        val cur = Settings.Secure.getString(ctx.contentResolver, ENABLED_A11Y).orEmpty()
        val plan = planDisableAccessibility(
            currentRaw = cur,
            keepSet = keepSet(ctx),
            savedRaw = p.getString(KEY_SAVED, "").orEmpty(),
            a11yOwed = p.getBoolean(KEY_A11Y_OWED, false),
        )
        if (plan.nothingToDisable) return@runCatching true
        // Persist synchronously before modifying secure settings so reboot/process-death never loses state.
        p.edit().putString(KEY_SAVED, plan.nextSaved).putBoolean(KEY_A11Y_OWED, plan.nextOwed).commit()
        val okStr = Settings.Secure.putString(ctx.contentResolver, ENABLED_A11Y, plan.nextSetting)
        val okInt = Settings.Secure.putInt(ctx.contentResolver, A11Y_ENABLED, plan.nextEnabledFlag)
        Log.i(TAG, "accessibility OFF @ ${System.currentTimeMillis()} (ok=$okStr/$okInt)")
        okStr && okInt
    }.getOrDefault(false)

    fun savedCount(ctx: Context): Int = synchronized(stateLock) {
        if (!isA11yOwedLocked(ctx)) return@synchronized 0
        prefs(ctx).getString(KEY_SAVED, "").orEmpty().split(":").count { it.isNotBlank() }
    }

    internal fun removeFromSavedIfOwed(ctx: Context, component: String) = synchronized(stateLock) {
        ensureMigratedLocked(ctx)
        val p = prefs(ctx)
        if (!p.getBoolean(KEY_A11Y_OWED, false)) return@synchronized
        val (nextSaved, nextOwed) = removeServiceFromSaved(p.getString(KEY_SAVED, "").orEmpty(), component)
        p.edit().apply {
            if (nextOwed) {
                putString(KEY_SAVED, nextSaved)
                putBoolean(KEY_A11Y_OWED, true)
            } else {
                remove(KEY_SAVED)
                putBoolean(KEY_A11Y_OWED, false)
            }
            commit()
        }
        clearFixIfSettledLocked(ctx)
    }

    /** Restore accessibility services only if the app owes a restore (`a11y_owed == true`), merging
     *  with anything the user turned on meanwhile. */
    fun restoreAccessibility(ctx: Context): RestoreResult = synchronized(stateLock) {
        restoreAccessibilityLocked(ctx)
    }

    private fun restoreAccessibilityLocked(ctx: Context): RestoreResult {
        ensureMigratedLocked(ctx)
        val p = prefs(ctx)
        val owed = p.getBoolean(KEY_A11Y_OWED, false)
        if (!owed) return RestoreResult.Nothing
        val saved = p.getString(KEY_SAVED, "").orEmpty()
        return runCatching {
            val cur = Settings.Secure.getString(ctx.contentResolver, ENABLED_A11Y).orEmpty()
            val plan = planRestoreAccessibility(cur, saved, owed)
            if (plan.restoredCount == 0 || saved.isBlank()) return@runCatching RestoreResult.Failed
            val okStr = Settings.Secure.putString(ctx.contentResolver, ENABLED_A11Y, plan.nextSetting)
            val okInt = Settings.Secure.putInt(ctx.contentResolver, A11Y_ENABLED, 1)
            if (okStr && okInt) {
                p.edit().putBoolean(KEY_A11Y_OWED, false).remove(KEY_SAVED).commit()
                clearFixIfSettledLocked(ctx)
                Log.i(TAG, "accessibility RESTORED (${plan.restoredCount}) @ ${System.currentTimeMillis()}")
                RestoreResult.Restored(plan.restoredCount)
            } else RestoreResult.Failed
        }.getOrDefault(RestoreResult.Failed)
    }

    /** Turn OFF Developer Options + USB debugging + Wireless debugging, recording only flags that
     *  were ON and preserving owed 1s across reboots. */
    fun disableDevOptions(ctx: Context): Boolean = synchronized(stateLock) {
        disableDevOptionsLocked(ctx)
    }

    private fun disableDevOptionsLocked(ctx: Context): Boolean = runCatching {
        ensureMigratedLocked(ctx)
        val cr = ctx.contentResolver
        val p = prefs(ctx)
        fun g(k: String) = runCatching { Settings.Global.getInt(cr, k, 0) }.getOrDefault(0)
        val curDev = g(DEV)
        val curAdb = g(ADB)
        val curWifi = g(ADB_WIFI)
        val devOwed = p.getBoolean(KEY_DEV_OWED, false)
        val plan = planDisableDevOptions(
            curDev = curDev,
            curAdb = curAdb,
            curWifi = curWifi,
            savedDev = p.getInt(KEY_SAVED_DEV, 0),
            savedAdb = p.getInt(KEY_SAVED_ADB, 0),
            savedWifi = p.getInt(KEY_SAVED_ADB_WIFI, 0),
            devOwed = devOwed,
        )
        if (!devOwed || plan.anyCurrentlyOn) {
            p.edit()
                .putInt(KEY_SAVED_DEV, plan.nextSavedDev)
                .putInt(KEY_SAVED_ADB, plan.nextSavedAdb)
                .putInt(KEY_SAVED_ADB_WIFI, plan.nextSavedWifi)
                .putBoolean(KEY_DEV_OWED, plan.nextOwed)
                .commit()
        }
        if (curAdb == 1) { try { Settings.Global.putInt(cr, ADB, 0) } catch (_: Throwable) {} }
        if (curWifi == 1) { try { Settings.Global.putInt(cr, ADB_WIFI, 0) } catch (_: Throwable) {} }
        if (curDev == 1) { try { Settings.Global.putInt(cr, DEV, 0) } catch (_: Throwable) {} }
        true
    }.getOrDefault(false)

    /** Put Developer Options / debugging back to whatever is owed, in order DEV -> ADB -> ADB_WIFI. */
    fun restoreDevOptions(ctx: Context): RestoreResult = synchronized(stateLock) {
        restoreDevOptionsLocked(ctx)
    }

    private fun restoreDevOptionsLocked(ctx: Context): RestoreResult {
        ensureMigratedLocked(ctx)
        val p = prefs(ctx)
        if (!p.getBoolean(KEY_DEV_OWED, false)) return RestoreResult.Nothing
        val cr = ctx.contentResolver
        val needDev = p.getInt(KEY_SAVED_DEV, 0) == 1
        val needAdb = p.getInt(KEY_SAVED_ADB, 0) == 1
        val needWifi = p.getInt(KEY_SAVED_ADB_WIFI, 0) == 1
        val okDev = if (needDev) runCatching { Settings.Global.putInt(cr, DEV, 1) }.getOrDefault(false) else true
        val okAdb = if (needAdb) runCatching { Settings.Global.putInt(cr, ADB, 1) }.getOrDefault(false) else true
        val okWifi = if (needWifi) runCatching { Settings.Global.putInt(cr, ADB_WIFI, 1) }.getOrDefault(false) else true
        return if (okDev && okAdb && okWifi) {
            p.edit()
                .putBoolean(KEY_DEV_OWED, false)
                .remove(KEY_SAVED_DEV)
                .remove(KEY_SAVED_ADB)
                .remove(KEY_SAVED_ADB_WIFI)
                .commit()
            clearFixIfSettledLocked(ctx)
            RestoreResult.Restored(0)
        } else {
            RestoreResult.Failed
        }
    }

    /** The full "get ready to pay" state: accessibility OFF + Developer Options / debugging OFF. */
    fun disableForPay(ctx: Context, pkg: String? = null) {
        if (!canDisableForPay(isWriteGranted(ctx))) return
        synchronized(stateLock) {
            val p = prefs(ctx)
            val nextGen = p.getLong(KEY_FIX_GEN, 0L) + 1L
            p.edit().putLong(KEY_FIX_GEN, nextGen).commit()
            val pending = p.getLong(KEY_FIX_AT, 0L) != 0L
            disableAccessibilityLocked(ctx)
            disableDevOptionsLocked(ctx)
            if (pkg != null && shouldClearHeldOnTargetOpen(restoreOnClose(ctx, pkg))) {
                p.edit().remove(KEY_HELD).commit()
            }
            if (isA11yOwedLocked(ctx) || isDevOwedLocked(ctx)) markFixLocked(ctx, pkg, keepTime = pending)
        }
        if (debugMode(ctx)) { try { DebugStatus.post(ctx) } catch (_: Throwable) {} }
    }

    /** Restore everything the fix owes (Developer Options + accessibility). */
    fun restoreAll(ctx: Context): RestoreResult {
        val res = synchronized(stateLock) { restoreAllLocked(ctx) }
        if (debugMode(ctx)) { try { DebugStatus.post(ctx) } catch (_: Throwable) {} }
        return res
    }

    /** Atomically restores only if [expectedGen] still matches `fix_generation`; null if aborted. */
    internal fun restoreAllForGeneration(ctx: Context, expectedGen: Long): RestoreResult? {
        val res = synchronized(stateLock) {
            if (prefs(ctx).getLong(KEY_FIX_GEN, 0L) != expectedGen) return null
            restoreAllLocked(ctx)
        }
        if (debugMode(ctx)) { try { DebugStatus.post(ctx) } catch (_: Throwable) {} }
        return res
    }

    private fun restoreAllLocked(ctx: Context): RestoreResult {
        ensureMigratedLocked(ctx)
        val a11yOwed = isA11yOwedLocked(ctx)
        val devOwed = isDevOwedLocked(ctx)
        if (!a11yOwed && !devOwed) {
            clearFixIfSettledLocked(ctx)
            return RestoreResult.Nothing
        }
        val devRes = restoreDevOptionsLocked(ctx)
        val a11yRes = restoreAccessibilityLocked(ctx)
        val res = combineRestoreResults(a11yOwed, a11yRes, devOwed, devRes)
        if (res is RestoreResult.Restored) prefs(ctx).edit().remove(KEY_HELD).commit()
        clearFixIfSettledLocked(ctx)
        return res
    }

    /** Restore AFTER using a payment app: BEST-EFFORT nudge the target apps' + Play Services' processes
     *  before turning accessibility back on, so Google Pay's live AccessibilityStateChange listener is
     *  (ideally) gone before accessibility returns — otherwise it can re-latch the block, so the NEXT
     *  open is already flagged.
     *  CAVEAT: on Android 14+, killBackgroundProcesses can only stop THIS app's own process, so it can't
     *  actually kill Google Pay. On modern Android the reliable way to avoid the re-latch is to keep
     *  "restore on close" OFF for Google Pay and clear a latch with a real restart. */
    fun restoreAfterUse(ctx: Context): RestoreResult {
        targetPackages(ctx).forEach { killBackground(ctx, it) }
        killBackground(ctx, GMS)
        Log.i(TAG, "restoreAfterUse (kill best-effort) @ ${System.currentTimeMillis()}")
        return restoreAll(ctx)
    }

    /** Kill an app's cached/background process (headless; needs only KILL_BACKGROUND_PROCESSES). */
    fun killBackground(ctx: Context, pkg: String) = runCatching {
        ctx.getSystemService(ActivityManager::class.java)?.killBackgroundProcesses(pkg)
    }

    fun openApp(ctx: Context, pkg: String) = runCatching {
        ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { ctx.startActivity(it) }
    }

    fun openTarget(ctx: Context) = primaryTarget(ctx)?.let { openApp(ctx, it) }

    /** The full fix for ONE app: verify launchability (when [open] = true) BEFORE changing any
     *  setting → accessibility OFF + Developer Options / USB-debugging OFF → stop that app + Play
     *  Services → wait up to ~500ms for AccessibilityManager to unbind → open only if ready.
     *  If not ready, keeps owed state intact so restore still works and alerts what stayed on. */
    fun runFixFor(ctx: Context, pkg: String, open: Boolean = true): Boolean {
        if (!canDisableForTarget(open, isLaunchable(ctx, pkg))) {
            Alerts.show(ctx, "Choose an app", "${labelFor(ctx, pkg)} is not installed or cannot be opened", false)
            return false
        }
        if (!isWriteGranted(ctx)) {
            Alerts.attention(ctx, "Setup permission missing", "Grant WRITE_SECURE_SETTINGS over adb first.")
            return false
        }
        disableForPay(ctx, pkg)
        // Entry points like the tile / Home icon never open the app's UI, so make sure the watcher that
        // does the restoring is alive (it can be killed by the OS or never started after an update).
        if (autoEnabled(ctx) && hasUsageAccess(ctx)) { try { GpayWatchService.start(ctx) } catch (_: Throwable) {} }
        killBackground(ctx, pkg)
        killBackground(ctx, GMS)
        awaitAccessibilityUnbound(ctx)
        val st = payState(ctx)
        if (!st.ready) {
            val stillOn = st.activeLabels().joinToString(", ")
            Alerts.show(ctx, "Could not turn everything off", "Still ON: $stillOn", false)
            return false
        }
        if (shouldLaunchAfterFix(st.ready, open)) openApp(ctx, pkg)
        return true
    }

    /** AccessibilityManagerService updates via a ContentObserver; give it up to ~500ms to unbind
     *  non-kept services before checking readiness and launching the payment app. */
    private fun awaitAccessibilityUnbound(ctx: Context) {
        val keep = keepSet(ctx)
        repeat(20) {
            if (!hasLiveNonKeptService(ctx, keep)) return
            runCatching { Thread.sleep(25) }
        }
    }

    /** The full fix for the primary app (the main action / generic tile). */
    fun runFix(ctx: Context, open: Boolean = true): Boolean {
        val pkg = primaryTarget(ctx)
        if (pkg == null) {
            Alerts.show(ctx, "Choose an app", "Pick an installed payment app in GPay Ready Plus first", false)
            return false
        }
        return runFixFor(ctx, pkg, open)
    }

    // --- external automation guard (off by default) & per-install dispatch token ---
    fun externalAutomation(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_EXTERNAL_AUTO, false)
    fun setExternalAutomation(ctx: Context, on: Boolean) =
        prefs(ctx).edit().putBoolean(KEY_EXTERNAL_AUTO, on).apply()

    fun dispatchToken(ctx: Context): String {
        val p = prefs(ctx)
        val existing = p.getString(KEY_DISPATCH_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(16)
        java.security.SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        p.edit().putString(KEY_DISPATCH_TOKEN, token).commit()
        return token
    }

    fun isDispatchAuthorized(ctx: Context, tokenExtra: String?): Boolean =
        isDispatchAuthorized(tokenExtra, dispatchToken(ctx), externalAutomation(ctx))

    // --- the Usage-Access automation flag ---
    const val DEFAULT_RESTORE_DELAY_SEC = 15
    val RESTORE_DELAY_OPTIONS = listOf(5, 15, 30, 60)
    fun autoEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_AUTO, false)
    fun setAutoEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(KEY_AUTO, on).apply()
    fun restoreDelaySec(ctx: Context): Int =
        prefs(ctx).getInt("restore_delay_sec", DEFAULT_RESTORE_DELAY_SEC).coerceIn(4, 60)
    fun setRestoreDelaySec(ctx: Context, sec: Int) =
        prefs(ctx).edit().putInt("restore_delay_sec", sec.coerceIn(4, 60)).apply()

    // --- debug / "pay-ready" status notification flag (on by default) ---
    fun debugMode(ctx: Context): Boolean = prefs(ctx).getBoolean("debug_mode", true)
    fun setDebugMode(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("debug_mode", on).apply()
        if (on) DebugStatus.post(ctx) else DebugStatus.clear(ctx)
    }

    // --- open / close confirmation alerts (on by default) ---
    fun alertsOn(ctx: Context): Boolean = prefs(ctx).getBoolean("alerts_on", true)
    fun setAlertsOn(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("alerts_on", on).apply()
    /** How alerts are delivered: 0/1 = banner (falls back to toast if unavailable), 2 = toast only. */
    fun alertStyle(ctx: Context): Int = prefs(ctx).getInt("alert_style", 0)
    fun setAlertStyle(ctx: Context, v: Int) = prefs(ctx).edit().putInt("alert_style", v).apply()

    // --- first-run onboarding flag ---
    fun onboarded(ctx: Context): Boolean = prefs(ctx).getBoolean("onboarded", false)
    fun setOnboarded(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("onboarded", v).apply()

    fun hasUsageAccess(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(android.app.AppOpsManager::class.java) ?: return false
        val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(
                android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), ctx.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), ctx.packageName,
            )
        }
        mode == android.app.AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun accessibilitySettings(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun usageAccessSettings(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
