package com.gpayreadyplus

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gpayreadyplus.ui.GlyphTile
import com.gpayreadyplus.ui.ListRow
import com.gpayreadyplus.ui.Panel
import com.gpayreadyplus.ui.Pill
import com.gpayreadyplus.ui.RowDivider
import com.gpayreadyplus.ui.Space
import com.gpayreadyplus.ui.TonalButton
import com.gpayreadyplus.ui.status

/** Everything the app needs from Android, how to check it, and how to ask for it. */
object Perms {
    enum class Id { SECURE, USAGE, NOTIF, BATTERY, BACKGROUND }

    class Item(
        val id: Id, val title: String, val why: String, val icon: ImageVector,
        /** null = Android gives no way to read this one, so it is a reminder, not a check. */
        val granted: Boolean?, val required: Boolean,
    )

    fun notifOk(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val runtime = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return runtime && nm?.areNotificationsEnabled() != false
    }

    fun batteryOk(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    fun items(ctx: Context): List<Item> = listOf(
        Item(Id.SECURE, "Secure settings", "Switches accessibility off and on. Granted once over adb.",
            Icons.Filled.Build, GpayFix.isWriteGranted(ctx), true),
        Item(Id.USAGE, "Usage access", "Lets Auto restore see which app is open.",
            Icons.Filled.Search, GpayFix.hasUsageAccess(ctx), usageAccessRequired(GpayFix.autoEnabled(ctx))),
        Item(Id.NOTIF, "Notifications", "Open and close alerts, and the status card.",
            Icons.Filled.Notifications, notifOk(ctx), true),
        Item(Id.BATTERY, "Unrestricted battery", "Keeps Android from closing the watcher in the background.",
            Icons.Filled.Refresh, batteryOk(ctx), false),
        Item(Id.BACKGROUND, "Allow background activity", "Xiaomi, Oppo, Vivo, Samsung: turn on Autostart and lock the app in recents.",
            Icons.Filled.Home, null, false),
    )

    internal fun usageAccessRequired(autoEnabled: Boolean): Boolean = autoEnabled

    internal fun countMissingRequired(items: List<Pair<Boolean?, Boolean>>): Int =
        items.count { (granted, required) -> required && granted == false }

    fun missing(ctx: Context): Int = countMissingRequired(items(ctx).map { it.granted to it.required })

    fun appDetails(ctx: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun notificationSettings(ctx: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The system's own one-tap "let this app run unrestricted" dialog, or the list if a phone lacks it. */
    fun askBattery(ctx: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(direct) }.onFailure {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { runCatching { ctx.startActivity(appDetails(ctx)) } }
        }
    }
}

/**
 * The live checklist: one row per permission, with a button that goes straight to the right place.
 * Re-checks every time the app comes back to the front, so a row turns green as soon as you return.
 */
@Composable
fun PermissionList(onSecure: () -> Unit, onChanged: () -> Unit = {}) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { version++; onChanged() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        version++; onChanged()
        // Denied for good (or blocked at channel level): the only route left is Android's own page.
        if (!ok) runCatching { ctx.startActivity(Perms.notificationSettings(ctx)) }
    }
    val items = remember(version) { Perms.items(ctx) }
    val s = MaterialTheme.status

    Panel {
        items.forEachIndexed { i, it ->
            val act: () -> Unit = {
                when (it.id) {
                    Perms.Id.SECURE -> onSecure()
                    Perms.Id.USAGE -> runCatching { ctx.startActivity(GpayFix.usageAccessSettings()) }
                    Perms.Id.NOTIF ->
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else runCatching { ctx.startActivity(Perms.notificationSettings(ctx)) }
                    Perms.Id.BATTERY -> Perms.askBattery(ctx)
                    Perms.Id.BACKGROUND -> runCatching { ctx.startActivity(Perms.appDetails(ctx)) }
                }
            }
            ListRow(
                it.title,
                subtitle = it.why,
                leading = {
                    GlyphTile(
                        if (it.granted == true) Icons.Filled.Check else it.icon,
                        container = when (it.granted) { true -> s.okContainer; false -> if (it.required) s.badContainer else s.warnContainer; null -> MaterialTheme.colorScheme.secondaryContainer },
                        tint = when (it.granted) { true -> s.onOkContainer; false -> if (it.required) s.onBadContainer else s.onWarnContainer; null -> MaterialTheme.colorScheme.onSecondaryContainer },
                    )
                },
                trailing = {
                    when (it.granted) {
                        true -> Pill("Allowed", s.okContainer, s.onOkContainer)
                        false -> TonalButton(if (it.id == Perms.Id.SECURE) "Set up" else "Allow", act)
                        null -> TonalButton("Open", act)
                    }
                },
            )
            if (i < items.lastIndex) RowDivider()
        }
    }
}

/** Settings → Permissions. */
@Composable
fun PermissionsSheet(onSecure: () -> Unit, onChanged: () -> Unit, onDismiss: () -> Unit) {
    com.gpayreadyplus.ui.AppSheet(onDismiss, "Permissions", "Everything GPay Ready Plus needs, and whether Android has allowed it.") { close ->
        Column(Modifier.padding(horizontal = Space.gutter), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.md)) {
            PermissionList(onSecure = onSecure, onChanged = onChanged)
            Text(
                "Nothing here reaches the internet — the app has no network permission at all.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            com.gpayreadyplus.ui.PrimaryButton("Done", { close() }, Modifier.padding(bottom = Space.lg))
        }
    }
}
