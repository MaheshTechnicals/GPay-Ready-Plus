package com.gpayreadyplus

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/**
 * Classifies accessibility services by **capability**, so you can turn off only the ones Google Pay
 * actually objects to and keep the harmless ones on permanently.
 *
 * GPay's flag is `ACCESSIBILITY_SERVICE_WITH_POTENTIAL_AUTOMATION_USE` — it doesn't block *all*
 * accessibility apps, only ones that can **control or capture** the screen. We read each service's
 * capability bitmask (`AccessibilityServiceInfo.getCapabilities()`):
 *  - CONTROL  = can perform gestures / filter key events / take a screenshot / fingerprint gestures
 *               → these are what GPay treats as automation and blocks.
 *  - READ     = can only retrieve window content → may be treated as "capturing"; borderline.
 *  - MINIMAL  = neither → safe to leave on.
 *
 * Writing a subset of `enabled_accessibility_services` needs WRITE_SECURE_SETTINGS (the app already
 * has it), so turning one off is headless and sticks until you (or the app) turn it back on.
 */
object A11yAudit {

    // AccessibilityServiceInfo capability bits
    private const val RETRIEVE_CONTENT = 0x0001
    private const val FILTER_KEYS = 0x0008
    private const val PERFORM_GESTURES = 0x0020
    private const val FINGERPRINT = 0x0040
    private const val TAKE_SCREENSHOT = 0x0080
    private const val CONTROL_MASK = FILTER_KEYS or PERFORM_GESTURES or FINGERPRINT or TAKE_SCREENSHOT

    private const val KEY = "enabled_accessibility_services"
    private const val ENABLED = "accessibility_enabled"

    enum class Tier { CONTROL, READ, MINIMAL }

    data class Svc(val component: String, val label: String, val pkg: String, val caps: Int, val enabled: Boolean) {
        val tier: Tier get() = when {
            caps and CONTROL_MASK != 0 -> Tier.CONTROL
            caps and RETRIEVE_CONTENT != 0 -> Tier.READ
            else -> Tier.MINIMAL
        }
        /** Short human list of what it can do, for the UI. */
        fun powers(): String = buildList {
            if (caps and PERFORM_GESTURES != 0) add("perform gestures")
            if (caps and TAKE_SCREENSHOT != 0) add("take screenshots")
            if (caps and FILTER_KEYS != 0) add("filter key events")
            if (caps and FINGERPRINT != 0) add("fingerprint gestures")
            if (caps and RETRIEVE_CONTENT != 0) add("read screen")
            if (isEmpty()) add("events only")
        }.joinToString(" · ")
    }

    private fun enabledSet(ctx: Context): List<String> =
        Settings.Secure.getString(ctx.contentResolver, KEY).orEmpty()
            .split(":").filter { it.isNotBlank() }

    internal fun shouldReadLiveManager(writeGranted: Boolean): Boolean = !writeGranted

    /** Canonical lowercase keys for enabled services. When WRITE_SECURE_SETTINGS is granted, the
     *  secure setting is treated as the source of truth so UI switches do not bounce back while
     *  AccessibilityManager catches up asynchronously. */
    private fun enabledKeys(ctx: Context, am: AccessibilityManager): Set<String> {
        val keys = enabledSet(ctx).mapTo(mutableSetOf()) { GpayFix.canonicalComponent(it) }
        if (shouldReadLiveManager(GpayFix.isWriteGranted(ctx))) {
            try {
                am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).forEach { info ->
                    val si = info.resolveInfo?.serviceInfo ?: return@forEach
                    keys.add(GpayFix.canonicalComponent(ComponentName(si.packageName, si.name).flattenToString()))
                }
            } catch (_: Throwable) {}
        }
        return keys
    }

    /** Every installed accessibility service (enabled + available), classified, enabled ones first. */
    fun services(ctx: Context): List<Svc> = runCatching {
        val am = ctx.getSystemService(AccessibilityManager::class.java) ?: return emptyList()
        val on = enabledKeys(ctx, am)
        am.installedAccessibilityServiceList.mapNotNull { info ->
            val si = info.resolveInfo?.serviceInfo ?: return@mapNotNull null
            val comp = ComponentName(si.packageName, si.name).flattenToString()
            val label = runCatching { info.resolveInfo.loadLabel(ctx.packageManager).toString() }
                .getOrDefault(si.packageName)
            Svc(comp, label, si.packageName, info.capabilities, GpayFix.canonicalComponent(comp) in on)
        }.sortedWith(compareByDescending<Svc> { it.enabled }.thenBy { it.tier.ordinal }.thenBy { it.label.lowercase() })
    }.getOrDefault(emptyList())

    /** Turn one service on/off by rewriting the enabled-services subset (needs WRITE_SECURE_SETTINGS). */
    fun setEnabled(ctx: Context, component: String, on: Boolean): Boolean = synchronized(GpayFix.stateLock) {
        runCatching {
            val target = GpayFix.canonicalComponent(component)
            val set = enabledSet(ctx).toMutableList()
            val present = set.any { GpayFix.canonicalComponent(it) == target }
            if (on && !present) set.add(component)
            if (!on) set.removeAll { GpayFix.canonicalComponent(it) == target }
            val okStr = Settings.Secure.putString(ctx.contentResolver, KEY, set.joinToString(":"))
            val okInt = Settings.Secure.putInt(ctx.contentResolver, ENABLED, if (set.isEmpty()) 0 else 1)
            if (okStr && okInt) {
                if (!on) GpayFix.removeFromSavedIfOwed(ctx, component)
                true
            } else false
        }.getOrDefault(false)
    }

    /** Turn OFF every currently-enabled CONTROL-tier service; returns how many were actually disabled. */
    fun disableControlling(ctx: Context): Int = synchronized(GpayFix.stateLock) {
        val keep = GpayFix.keepSet(ctx)
        val control = services(ctx).filter {
            it.enabled && it.tier == Tier.CONTROL && GpayFix.canonicalComponent(it.component) !in keep
        }
        var disabled = 0
        control.forEach { if (setEnabled(ctx, it.component, false)) disabled++ }
        disabled
    }

    /** Cheap count for the home screen (polled every couple of seconds): no label loading. */
    fun controllingCount(ctx: Context): Int = countControlling(ctx, includeKept = false)

    /** Enabled CONTROL-tier services the user explicitly marked "Stays on" — these still block GPay. */
    fun keptControllingCount(ctx: Context): Int =
        countControlling(ctx, includeKept = true) - countControlling(ctx, includeKept = false)

    private fun countControlling(ctx: Context, includeKept: Boolean): Int = runCatching {
        val am = ctx.getSystemService(AccessibilityManager::class.java) ?: return 0
        val keep = if (includeKept) emptySet() else GpayFix.keepSet(ctx)
        val on = enabledKeys(ctx, am).filter { it !in keep }.toSet()
        if (on.isEmpty()) return 0
        am.installedAccessibilityServiceList.count { info ->
            val si = info.resolveInfo?.serviceInfo ?: return@count false
            val comp = GpayFix.canonicalComponent(ComponentName(si.packageName, si.name).flattenToString())
            comp in on && info.capabilities and CONTROL_MASK != 0
        }
    }.getOrDefault(0)
}
