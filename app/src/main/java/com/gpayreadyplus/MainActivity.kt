package com.gpayreadyplus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.gpayreadyplus.ui.AppAvatar
import com.gpayreadyplus.ui.AppSwitch
import com.gpayreadyplus.ui.Appearance
import com.gpayreadyplus.ui.GPayTheme
import com.gpayreadyplus.ui.GlyphTile
import com.gpayreadyplus.ui.PaletteIcon
import com.gpayreadyplus.ui.ListRow
import com.gpayreadyplus.ui.LocalNotifier
import com.gpayreadyplus.ui.NoteKind
import com.gpayreadyplus.ui.NotifyHost
import com.gpayreadyplus.ui.Notifier
import com.gpayreadyplus.ui.Panel
import com.gpayreadyplus.ui.Pill
import com.gpayreadyplus.ui.PrimaryButton
import com.gpayreadyplus.ui.Reveal
import com.gpayreadyplus.ui.RowDivider
import com.gpayreadyplus.ui.SectionHeader
import com.gpayreadyplus.ui.Space
import com.gpayreadyplus.ui.TonalButton
import com.gpayreadyplus.ui.pressable
import com.gpayreadyplus.ui.rememberNotifier
import com.gpayreadyplus.ui.status
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private var externalBlockedNotice by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNoticeIntent(intent)
        // Revive the automation if it's enabled but not running (killed by reinstall / low memory).
        if (GpayFix.autoEnabled(this) && GpayFix.hasUsageAccess(this)) {
            try { GpayWatchService.start(this) } catch (_: Throwable) {}
        }
        setContent {
            GPayTheme {
                Root(
                    externalBlocked = externalBlockedNotice,
                    onConsumeExternalBlocked = { externalBlockedNotice = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNoticeIntent(intent)
    }

    private fun handleNoticeIntent(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_EXTERNAL_BLOCKED, false) == true) {
            externalBlockedNotice = true
            i.removeExtra(EXTRA_EXTERNAL_BLOCKED)
        }
    }

    companion object {
        const val EXTRA_EXTERNAL_BLOCKED = "external_blocked"
    }
}

@Composable
private fun Root(externalBlocked: Boolean = false, onConsumeExternalBlocked: () -> Unit = {}) {
    val ctx = LocalContext.current
    val host = remember { SnackbarHostState() }
    val notifier = rememberNotifier(host)
    var onboarding by remember { mutableStateOf(!GpayFix.onboarded(ctx)) }

    // Re-opened from the info button: back returns to the app instead of closing it.
    androidx.activity.compose.BackHandler(enabled = onboarding && GpayFix.onboarded(ctx)) { onboarding = false }

    LaunchedEffect(externalBlocked) {
        if (externalBlocked) {
            notifier.show(
                "External shortcut blocked. Turn on “Allow external automation” in Settings, or re-create the shortcut.",
                NoteKind.Warning,
            )
            onConsumeExternalBlocked()
        }
    }

    CompositionLocalProvider(LocalNotifier provides notifier) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Crossfade(onboarding, animationSpec = tween(320), label = "root") { showing ->
                if (showing) {
                    OnboardingScreen(onDone = { GpayFix.setOnboarded(ctx, true); onboarding = false })
                } else {
                    HomeScreen(onHowItWorks = { onboarding = true })
                }
            }
            NotifyHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding())
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(onHowItWorks: () -> Unit) {
    val ctx = LocalContext.current
    val notify = LocalNotifier.current
    var tick by remember { mutableIntStateOf(0) }
    var autoOn by remember { mutableStateOf(GpayFix.autoEnabled(ctx)) }
    var pendingAuto by rememberSaveable { mutableStateOf(false) }
    var debugOn by remember { mutableStateOf(GpayFix.debugMode(ctx)) }
    var alertsOn by remember { mutableStateOf(GpayFix.alertsOn(ctx)) }
    var externalOn by remember { mutableStateOf(GpayFix.externalAutomation(ctx)) }
    var delaySec by remember { mutableIntStateOf(GpayFix.restoreDelaySec(ctx)) }

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(false) }
    var showAudit by remember { mutableStateOf(false) }
    var showRestart by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showPerms by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = showSettings) { showSettings = false }
    var homeSheetPkg by remember { mutableStateOf<String?>(null) }
    var tileSheetTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var replaceTilePkg by remember { mutableStateOf<String?>(null) }
    var pendingImagePkg by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    var overlayVersion by remember { mutableIntStateOf(0) }
    val overlaySuspects by androidx.compose.runtime.produceState(emptyList<GpayFix.AppItem>(), overlayVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { OverlayApps.suspects(ctx) }
    }
    val status by androidx.compose.runtime.produceState<HomeStatusSnapshot?>(null, tick) {
        value = withContext(Dispatchers.Default) {
            HomeStatusSnapshot(
                usageOk = GpayFix.hasUsageAccess(ctx),
                granted = GpayFix.isWriteGranted(ctx),
                pay = GpayFix.payState(ctx),
                targets = GpayFix.targetPackages(ctx).filter { GpayFix.isInstalled(ctx, it) },
                controlCount = A11yAudit.controllingCount(ctx),
                keptControlCount = A11yAudit.keptControllingCount(ctx),
                missingPerms = Perms.missing(ctx),
            )
        }
    }

    fun enableAuto(): Boolean {
        if (!GpayFix.hasUsageAccess(ctx)) {
            pendingAuto = true
            notify.show("Allow Usage Access for GPay Ready Plus, then come back", NoteKind.Info)
            ctx.startActivity(GpayFix.usageAccessSettings())
            return false
        }
        GpayFix.setAutoEnabled(ctx, true); autoOn = true; pendingAuto = false
        GpayWatchService.start(ctx)
        return true
    }

    // Keep the status live (it can change from the automation / tile / another app).
    // Only while the screen is actually visible — a stopped activity must not keep waking the CPU.
    val lifecycle = (ctx as androidx.activity.ComponentActivity).lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                tick++
                // Overlay permissions change in another screen; look again every ~16s.
                if (tick % 8 == 0) overlayVersion++
                if (GpayFix.debugMode(ctx)) { withContext(Dispatchers.Default) { try { DebugStatus.post(ctx) } catch (_: Throwable) {} } }
                // Back from the Usage Access screen with the permission granted → finish turning Auto on.
                if (pendingAuto && GpayFix.hasUsageAccess(ctx)) {
                    if (enableAuto()) notify.show("Auto restore is on", NoteKind.Success)
                }
                delay(2000)
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP && GpayFix.debugMode(ctx) && !GpayWatchService.running) {
                DebugStatus.invalidate()
                try { DebugStatus.post(ctx, ongoing = false) } catch (_: Throwable) {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    val requestNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    fun needsNotifPerm() = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    LaunchedEffect(Unit) {
        if (GpayFix.debugMode(ctx) && needsNotifPerm()) requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val pkg = pendingImagePkg
        pendingImagePkg = null
        if (uri != null && pkg != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.Default) { loadBitmap(ctx, uri) }
                pinToHome(ctx, pkg, bmp, notify)
            }
        }
    }

    // ---- sheets ----
    if (showPicker && status != null) AppPickerSheet(
        selected = status?.targets ?: emptyList(),
        onDone = { pkgs -> GpayFix.setTargetPackages(ctx, pkgs); tick++ },
        onDismiss = { showPicker = false },
    )
    homeSheetPkg?.let { pkg ->
        HomeIconSheet(
            pkg = pkg,
            onPickImage = {
                pendingImagePkg = pkg
                pickIcon.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onChosen = { bmp -> pinToHome(ctx, pkg, bmp, notify) },
            onDismiss = { homeSheetPkg = null },
        )
    }
    replaceTilePkg?.let { pkg ->
        TileReplaceSheet(
            pkg = pkg,
            slots = GpayFix.tileSlotEntries(ctx),
            onPickSlot = { slot -> replaceTilePkg = null; tileSheetTarget = pkg to slot },
            onDismiss = { replaceTilePkg = null },
        )
    }
    tileSheetTarget?.let { (pkg, slot) ->
        TileIconSheet(pkg, onConfirm = { spec -> addTileForApp(ctx, pkg, slot, spec, notify) }, onDismiss = { tileSheetTarget = null })
    }
    if (showOverlay) OverlaySheet(overlaySuspects, onDismiss = { showOverlay = false; overlayVersion++ })
    if (showAudit) A11yAuditSheet(status?.granted == true, onChanged = { tick++ }, onDismiss = { showAudit = false })
    if (showRestart) RestartSheet(onDismiss = { showRestart = false })
    if (showSetup) SetupSheet(status?.granted == true, onDismiss = { showSetup = false })
    if (showPerms) PermissionsSheet(onSecure = { showSetup = true }, onChanged = { tick++ }, onDismiss = { showPerms = false })
    if (showAppearance) AppearanceSheet(onDismiss = { showAppearance = false })

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    // ---- sections ----
    val statusSection: @Composable () -> Unit = {
        Reveal(0) { StatusHero(status, onSetup = { showSetup = true }, onRestart = { showRestart = true }) }
    }

    val appsSection: @Composable () -> Unit = {
        val loaded = status
        val appsState = resolveAppsState(loaded?.targets)
        Reveal(1) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("Your apps") {
                    if (appsState != AppsLoadState.Loading) {
                        TextButton(onClick = { showPicker = true }) {
                            Text(if (appsState == AppsLoadState.Empty) "Choose" else "Edit", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                when (appsState) {
                    AppsLoadState.Loading -> LoadingApps()
                    AppsLoadState.Empty -> EmptyApps(onChoose = { showPicker = true })
                    AppsLoadState.Loaded -> {
                        val targets = loaded?.targets.orEmpty()
                        val grantedNow = loaded?.granted == true
                        val autoReady = loaded?.usageOk == true
                        Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                            targets.forEach { pkg ->
                                androidx.compose.runtime.key(pkg) {
                                    AppCard(
                                        pkg = pkg, tick = tick, autoOn = autoOn && autoReady,
                                        onRun = {
                                            when {
                                                !grantedNow -> {
                                                    notify.show("Finish the one-time setup first", NoteKind.Warning)
                                                    showSetup = true
                                                }
                                                ctx.packageManager.getLaunchIntentForPackage(pkg) == null ->
                                                    notify.show("${GpayFix.labelFor(ctx, pkg)} isn't installed", NoteKind.Warning)
                                                else -> {
                                                    val ok = GpayFix.runFixFor(ctx, pkg)
                                                    val st = GpayFix.payState(ctx)
                                                    when {
                                                        !ok || !st.ready -> notify.show(
                                                            "Still on: ${st.activeLabels().joinToString(" · ")} — ${GpayFix.labelFor(ctx, pkg)} not opened",
                                                            NoteKind.Warning,
                                                        )
                                                        A11yAudit.keptControllingCount(ctx) > 0 -> notify.show("A kept blocking service is still on — GPay may block", NoteKind.Warning)
                                                        !autoOn -> notify.show("Switched off. Turn on Auto restore to bring it back.", NoteKind.Info)
                                                    }
                                                }
                                            }
                                            tick++
                                        },
                                        onAddHome = { homeSheetPkg = pkg },
                                        onAddTile = {
                                            val slot = GpayFix.freeOrExistingTileSlot(ctx, pkg)
                                            if (slot != null) tileSheetTarget = pkg to slot
                                            else replaceTilePkg = pkg
                                        },
                                        onToggleRestore = { on ->
                                            GpayFix.setRestoreOnClose(ctx, pkg, on)
                                            // "Restore on close" only does anything while Auto is running — so
                                            // turning it on also turns Auto on (asking for Usage Access if needed).
                                            if (on && !autoOn) enableAuto()
                                            tick++
                                        },
                                        onNeedAuto = { enableAuto() },
                                        onRemove = {
                                            val name = GpayFix.labelFor(ctx, pkg)
                                            val undo = GpayFix.removeTarget(ctx, pkg); tick++
                                            notify.show("Removed $name", NoteKind.Info, "Undo") { undo(); tick++ }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val permSection: @Composable () -> Unit = {
        Reveal(1) {
            val missing = status?.missingPerms
            val permBadge = resolvePermBadgeState(missing)
            val st = MaterialTheme.status
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Panel {
                    ListRow(
                        "Permissions",
                        subtitle = when (permBadge) {
                            PermBadgeState.Loading -> "Checking permissions…"
                            PermBadgeState.AllAllowed -> "Everything is allowed"
                            PermBadgeState.Missing -> {
                                val count = missing ?: 0
                                "$count still need${if (count == 1) "s" else ""} your OK"
                            }
                        },
                        leading = {
                            when (permBadge) {
                                PermBadgeState.Loading -> GlyphTile(
                                    Icons.Filled.Refresh,
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                PermBadgeState.AllAllowed -> GlyphTile(Icons.Filled.Check, st.okContainer, st.onOkContainer)
                                PermBadgeState.Missing -> GlyphTile(Icons.Filled.Warning, st.warnContainer, st.onWarnContainer)
                            }
                        },
                        trailing = {
                            when (permBadge) {
                                PermBadgeState.Loading -> Pill(
                                    "Checking",
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                PermBadgeState.AllAllowed -> Pill("All set", st.okContainer, st.onOkContainer)
                                PermBadgeState.Missing -> Pill("${missing ?: 0} to allow", st.warnContainer, st.onWarnContainer)
                            }
                            Spacer(Modifier.width(Space.xs)); Chevron()
                        },
                        onClick = { showPerms = true },
                    )
                }
            }
        }
    }

    val autoSection: @Composable () -> Unit = {
        Reveal(2) {
            val loaded = status
            val usageDenied = loaded != null && !loaded.usageOk
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("Automation")
                Panel {
                    ListRow(
                        "Auto restore",
                        subtitle = when {
                            autoOn && usageDenied -> "Usage Access was turned off. Tap to allow it again."
                            autoOn -> "Accessibility comes back when you close a selected app"
                            else -> "Switch services back on automatically after you pay"
                        },
                        leading = { GlyphTile(Icons.Filled.Refresh) },
                        onClick = if (autoOn && usageDenied) ({ enableAuto() }) else null,
                        trailing = {
                            AppSwitch(autoOn, { on ->
                                if (on) enableAuto()
                                else {
                                    GpayFix.setAutoEnabled(ctx, false)
                                    autoOn = false
                                    pendingAuto = false
                                    GpayWatchService.stop(ctx)
                                    if (GpayFix.shouldRestoreOnAutoDisable(GpayFix.isAnythingOwed(ctx))) {
                                        when (val res = GpayFix.restoreAfterUse(ctx)) {
                                            is GpayFix.RestoreResult.Restored -> {
                                                val msg = if (res.count > 0) {
                                                    "Auto restore off — restored ${res.count} service${if (res.count > 1) "s" else ""}"
                                                } else {
                                                    "Auto restore off — restored Developer options / debugging"
                                                }
                                                notify.show(msg, NoteKind.Success)
                                            }
                                            GpayFix.RestoreResult.Failed -> notify.show(
                                                "Auto restore off, but couldn't restore — check adb permission",
                                                NoteKind.Warning,
                                            )
                                            GpayFix.RestoreResult.Nothing -> Unit
                                        }
                                    }
                                    DebugStatus.invalidate()
                                    if (GpayFix.debugMode(ctx)) {
                                        try { DebugStatus.post(ctx, ongoing = false) } catch (_: Throwable) {}
                                    }
                                    tick++
                                }
                            })
                        },
                    )
                    RowDivider()
                    var showDelayMenu by remember { mutableStateOf(false) }
                    Box {
                        ListRow(
                            "Restore delay",
                            subtitle = "Wait $delaySec s after leaving an app before restoring",
                            leading = { GlyphTile(Icons.Filled.Refresh) },
                            trailing = {
                                Pill("$delaySec s", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.width(Space.xs)); Chevron()
                            },
                            onClick = { showDelayMenu = true },
                        )
                        DropdownMenu(showDelayMenu, { showDelayMenu = false }, shape = MaterialTheme.shapes.large) {
                            GpayFix.RESTORE_DELAY_OPTIONS.forEach { sec ->
                                DropdownMenuItem(
                                    text = { Text(if (sec == GpayFix.DEFAULT_RESTORE_DELAY_SEC) "$sec seconds (default)" else "$sec seconds") },
                                    onClick = {
                                        GpayFix.setRestoreDelaySec(ctx, sec)
                                        delaySec = sec
                                        showDelayMenu = false
                                    },
                                )
                            }
                        }
                    }
                    RowDivider()
                    ListRow(
                        "Status notification",
                        subtitle = if (autoOn) "One card in the shade: ready to pay, and Auto restore is running"
                        else "A glanceable “ready to pay?” card in the shade",
                        leading = { GlyphTile(Icons.Filled.Notifications) },
                        trailing = {
                            AppSwitch(debugOn, { on ->
                                GpayFix.setDebugMode(ctx, on); debugOn = on
                                if (on && needsNotifPerm()) requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                                tick++
                            })
                        },
                    )
                    RowDivider()
                    ListRow(
                        "Open and close alerts",
                        subtitle = "A quick card when a selected app opens with accessibility off, and when it comes back",
                        leading = { GlyphTile(Icons.Filled.Check) },
                        trailing = { AppSwitch(alertsOn, { on -> GpayFix.setAlertsOn(ctx, on); alertsOn = on }) },
                    )
                    RowDivider()
                    ListRow(
                        "Allow external automation",
                        subtitle = "Let Tasker, MacroDroid or adb trigger the fix and restore",
                        leading = { GlyphTile(Icons.Filled.Settings) },
                        trailing = { AppSwitch(externalOn, { on -> GpayFix.setExternalAutomation(ctx, on); externalOn = on }) },
                    )
                    if (autoOn && !debugOn) {
                        RowDivider()
                        ListRow(
                            "Hide background notification",
                            subtitle = "Android keeps one while Auto restore runs. Switch it off in Android's settings.",
                            leading = { GlyphTile(Icons.Filled.Notifications) },
                            trailing = { Chevron() },
                            onClick = { openChannelSettings(ctx) },
                        )
                    }
                }
            }
        }
    }

    val checksSection: @Composable () -> Unit = {
        Reveal(3) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("Check your phone")
                val s = MaterialTheme.status
                Panel {
                    val loaded = status
                    val controlCount = loaded?.controlCount
                    val keptControlCount = loaded?.keptControlCount
                    val auditBadge = resolveAuditBadgeState(controlCount, keptControlCount)
                    ListRow(
                        "Accessibility check",
                        subtitle = when (auditBadge) {
                            AuditBadgeState.Loading -> "Checking accessibility services…"
                            AuditBadgeState.Blocking -> "See which services Google Pay blocks"
                            AuditBadgeState.KeptOnly -> {
                                val kept = keptControlCount ?: 0
                                "$kept kept service${if (kept > 1) "s" else ""} can block Google Pay"
                            }
                            AuditBadgeState.AllClear -> "See which services Google Pay blocks"
                        },
                        leading = {
                            when (auditBadge) {
                                AuditBadgeState.Loading -> GlyphTile(
                                    Icons.Filled.Refresh,
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                AuditBadgeState.Blocking, AuditBadgeState.KeptOnly ->
                                    GlyphTile(Icons.Filled.Warning, s.warnContainer, s.onWarnContainer)
                                AuditBadgeState.AllClear ->
                                    GlyphTile(Icons.Filled.Check, s.okContainer, s.onOkContainer)
                            }
                        },
                        trailing = {
                            when (auditBadge) {
                                AuditBadgeState.Loading -> Pill(
                                    "Checking",
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                AuditBadgeState.Blocking -> Pill("${controlCount ?: 0} block", s.badContainer, s.onBadContainer)
                                AuditBadgeState.KeptOnly -> Pill("${keptControlCount ?: 0} kept", s.warnContainer, s.onWarnContainer)
                                AuditBadgeState.AllClear -> Pill("All clear", s.okContainer, s.onOkContainer)
                            }
                        },
                        onClick = { showAudit = true },
                    )
                    if (overlaySuspects.isNotEmpty()) {
                        RowDivider()
                        ListRow(
                            "Apps drawing over the screen",
                            subtitle = "Overlays can stop Google Pay from running",
                            leading = { GlyphTile(Icons.Filled.Info, s.warnContainer, s.onWarnContainer) },
                            trailing = { Pill("${overlaySuspects.size}", s.warnContainer, s.onWarnContainer) },
                            onClick = { showOverlay = true },
                        )
                    }
                    RowDivider()
                    ListRow(
                        "Still blocked?",
                        subtitle = "Why a restart is needed on Google Pay 356",
                        leading = { GlyphTile(Icons.Filled.Refresh, s.badContainer, s.onBadContainer) },
                        trailing = { Chevron() },
                        onClick = { showRestart = true },
                    )
                }
            }
        }
    }

    val toolsSection: @Composable () -> Unit = {
        Reveal(4) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("More")
                Panel {
                    ListRow(
                        "Restore now",
                        subtitle = "Turn your saved services back on",
                        leading = { GlyphTile(Icons.Filled.Refresh) },
                        trailing = { Chevron() },
                        onClick = {
                            when (val res = GpayFix.restoreAfterUse(ctx)) {
                                is GpayFix.RestoreResult.Restored ->
                                    if (res.count > 0) notify.show("Restored ${res.count} service${if (res.count > 1) "s" else ""}", NoteKind.Success)
                                    else notify.show("Restored Developer options / debugging", NoteKind.Success)
                                GpayFix.RestoreResult.Nothing -> notify.show("Nothing to restore", NoteKind.Info)
                                GpayFix.RestoreResult.Failed -> notify.show("Couldn't restore — check adb permission", NoteKind.Warning)
                            }
                            tick++
                        },
                    )
                    RowDivider()
                    ListRow(
                        "Appearance",
                        subtitle = "${Appearance.mode.label} theme · ${Appearance.accent.label}",
                        leading = { GlyphTile(PaletteIcon) },
                        trailing = { Chevron() },
                        onClick = { showAppearance = true },
                    )
                    RowDivider()
                    ListRow(
                        "One-time setup",
                        subtitle = when (status?.granted) {
                            null -> "Checking permission…"
                            true -> "Permission granted"
                            false -> "Needed once, over adb"
                        },
                        leading = { GlyphTile(Icons.Filled.Settings) },
                        trailing = { Chevron() },
                        onClick = { showSetup = true },
                    )
                    RowDivider()
                    ListRow(
                        "How it works",
                        subtitle = "Replay the quick intro",
                        leading = { GlyphTile(Icons.Filled.Info) },
                        trailing = { Chevron() },
                        onClick = onHowItWorks,
                    )
                    RowDivider()
                    ListRow(
                        "Share GPay Ready Plus",
                        subtitle = "Send the app to a friend",
                        leading = { GlyphTile(Icons.Filled.Share) },
                        trailing = { Chevron() },
                        onClick = { scope.launch { shareApk(ctx, notify) } },
                    )
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { AnimatedContent(if (showSettings) "Settings" else "GPay Ready Plus", transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "barTitle") { Text(it) } },
                navigationIcon = {
                    if (showSettings) IconButton(onClick = { showSettings = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (!showSettings) IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        AnimatedContent(
            showSettings, modifier = Modifier.fillMaxSize().padding(pad), label = "screen",
            transitionSpec = {
                if (targetState) (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 6 }) togetherWith fadeOut(tween(120))
                else fadeIn(tween(240)) togetherWith (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { it / 6 })
            },
        ) { settings ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 840.dp
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                    if (wide) {
                        Row(
                            Modifier.widthIn(max = 1040.dp).fillMaxWidth().padding(horizontal = Space.gutter).padding(bottom = Space.xxl),
                            horizontalArrangement = Arrangement.spacedBy(Space.xl),
                        ) {
                            if (settings) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xl)) { permSection(); autoSection() }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xl)) { toolsSection() }
                            } else {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xl)) { statusSection(); appsSection() }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xl)) { checksSection() }
                            }
                        }
                    } else {
                        Column(
                            Modifier.widthIn(max = Space.maxContent).fillMaxWidth().padding(horizontal = Space.gutter).padding(bottom = Space.xxl),
                            verticalArrangement = Arrangement.spacedBy(Space.xl),
                        ) {
                            if (settings) { permSection(); autoSection(); toolsSection() }
                            else { statusSection(); appsSection(); checksSection() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// Status hero
// ---------------------------------------------------------------------------------------------

internal enum class Readiness { Loading, NeedsSetup, NotReady, Ready }

@Composable
private fun StatusHero(status: HomeStatusSnapshot?, onSetup: () -> Unit, onRestart: () -> Unit) {
    val s = MaterialTheme.status
    val state = resolveReadiness(status?.granted, status?.pay?.ready)
    val neutralBg = MaterialTheme.colorScheme.secondaryContainer
    val neutralFg = MaterialTheme.colorScheme.onSecondaryContainer
    val container by animateColorAsState(
        when (state) {
            Readiness.Loading -> neutralBg
            Readiness.Ready -> s.okContainer
            Readiness.NotReady -> s.warnContainer
            Readiness.NeedsSetup -> s.badContainer
        },
        tween(400), label = "heroBg",
    )
    val content by animateColorAsState(
        when (state) {
            Readiness.Loading -> neutralFg
            Readiness.Ready -> s.onOkContainer
            Readiness.NotReady -> s.onWarnContainer
            Readiness.NeedsSetup -> s.onBadContainer
        },
        tween(400), label = "heroFg",
    )
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.large, color = container, contentColor = content) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(content.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Crossfade(state, animationSpec = tween(300), label = "heroIcon") { st ->
                        val icon = when (st) {
                            Readiness.Loading -> Icons.Filled.Refresh
                            Readiness.Ready -> Icons.Filled.Check
                            Readiness.NotReady, Readiness.NeedsSetup -> Icons.Filled.Warning
                        }
                        Icon(icon, null, Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(Space.md))
                AnimatedContent(
                    state, label = "heroText",
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 4 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 4 })
                    },
                ) { st ->
                    Column {
                        Text(
                            when (st) {
                                Readiness.Loading -> "Checking status…"
                                Readiness.Ready -> "Ready to pay"
                                Readiness.NotReady -> "Not ready yet"
                                Readiness.NeedsSetup -> "Setup needed"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            when (st) {
                                Readiness.Loading -> "Checking accessibility, debugging and setup…"
                                Readiness.Ready -> "Accessibility, Developer options and debugging are off."
                                Readiness.NotReady -> "Still on: " + (status?.pay?.activeLabels()?.joinToString(" · ") ?: "")
                                Readiness.NeedsSetup -> "Grant one permission over adb so the app can switch things off."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (status != null) {
                if (status.granted) {
                    val pay = status.pay
                    val keptControlCount = status.keptControlCount
                    val bigText = LocalConfiguration.current.fontScale > 1.3f
                    val debugOn = pay.usbOn || pay.wirelessOn
                    if (bigText) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                            StateChip("Accessibility", pay.a11yOn, Modifier.fillMaxWidth())
                            StateChip("Dev options", pay.devOn, Modifier.fillMaxWidth())
                            StateChip("USB debug", debugOn, Modifier.fillMaxWidth())
                        }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                        StateChip("Accessibility", pay.a11yOn, Modifier.weight(1f))
                        StateChip("Dev options", pay.devOn, Modifier.weight(1f))
                        StateChip("USB debug", debugOn, Modifier.weight(1f))
                    }
                    if (state == Readiness.Ready && keptControlCount > 0) {
                        Text(
                            "$keptControlCount blocking service${if (keptControlCount > 1) "s" else ""} marked “Stays on” — Google Pay may still block.",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    // The one thing the three chips can't show: Google Pay may still remember an earlier block.
                    if (state == Readiness.Ready) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(MaterialTheme.shapes.medium)
                                .pressable(role = androidx.compose.ui.semantics.Role.Button, onClick = onRestart),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Still blocked? Restart once to clear Google Pay's saved check.",
                                Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp))
                        }
                    }
                } else {
                    com.gpayreadyplus.CommandBlock()
                    PrimaryButton("Open setup guide", onSetup, container = content, content = container)
                }
            }
        }
    }
}

@Composable
private fun StateChip(label: String, on: Boolean, modifier: Modifier = Modifier) {
    val s = MaterialTheme.status
    val dot by animateColorAsState(if (on) s.warn else s.ok, tween(300), label = "chipDot")
    Surface(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$label: ${if (on) "on" else "off"}" },
        shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
        Row(
            Modifier.heightIn(min = 36.dp).padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
            Text(
                label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Apps
// ---------------------------------------------------------------------------------------------

@Composable
private fun LoadingApps() {
    Panel {
        Row(
            Modifier.fillMaxWidth().padding(Space.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Text(
                "Loading your apps…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyApps(onChoose: () -> Unit) {
    Panel {
        Column(Modifier.fillMaxWidth().padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphTile(Icons.Filled.Add, size = 48.dp)
            Text(
                "No apps yet", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.lg),
            )
            Text(
                "Choose Google Pay, your bank, or any app that blocks payments while accessibility is on.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Space.xs, bottom = Space.lg),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            PrimaryButton("Choose apps", onChoose, icon = Icons.Filled.Add)
        }
    }
}

@Composable
private fun AppCard(
    pkg: String, tick: Int, autoOn: Boolean,
    onRun: () -> Unit, onAddHome: () -> Unit, onAddTile: () -> Unit,
    onToggleRestore: (Boolean) -> Unit, onNeedAuto: () -> Unit, onRemove: () -> Unit,
) {
    val ctx = LocalContext.current
    val s = MaterialTheme.status
    val label = remember(pkg) { GpayFix.labelFor(ctx, pkg) }
    val restoreOn = remember(pkg, tick) { GpayFix.restoreOnClose(ctx, pkg) }
    var menu by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppAvatar(pkg, 48.dp)
                Spacer(Modifier.width(Space.lg))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options for $label") }
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                        DropdownMenuItem(text = { Text("Remove from list") }, onClick = { menu = false; onRemove() })
                    }
                }
            }

            PrimaryButton("Run fix and open", onRun, icon = Icons.Filled.PlayArrow)

            if (LocalConfiguration.current.fontScale > 1.3f) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    TonalButton("Home screen", onAddHome, Modifier.fillMaxWidth(), Icons.Filled.Home)
                    TonalButton("Quick tile", onAddTile, Modifier.fillMaxWidth(), Icons.Filled.Star)
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                TonalButton("Home screen", onAddHome, Modifier.weight(1f), Icons.Filled.Home)
                TonalButton("Quick tile", onAddTile, Modifier.weight(1f), Icons.Filled.Star)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Restore on close", style = MaterialTheme.typography.bodyLarge)
                    AnimatedContent(
                        when {
                            restoreOn && !autoOn -> 2
                            restoreOn -> 1
                            else -> 0
                        },
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "restoreHint",
                    ) { mode ->
                        when (mode) {
                            1 -> Text("Services come back when you leave", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            2 -> Text(
                                "Needs Auto restore — tap to turn it on", style = MaterialTheme.typography.bodyMedium,
                                color = s.warn, modifier = Modifier.pressable(onClick = onNeedAuto),
                            )
                            else -> Text("Stays off, for apps that hand off to Google Pay", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                AppSwitch(restoreOn, onToggleRestore)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Actions
// ---------------------------------------------------------------------------------------------

private fun loadBitmap(ctx: Context, uri: Uri, targetPx: Int = 192): Bitmap? = runCatching {
    val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
    val decoded = android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
        val (tw, th) = TileIcons.computeIconTargetSize(info.size.width, info.size.height, targetPx)
        decoder.setTargetSize(tw, th)
        decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val size = minOf(decoded.width, decoded.height)
    val x = (decoded.width - size) / 2
    val y = (decoded.height - size) / 2
    val cropped = Bitmap.createBitmap(decoded, x, y, size, size)
    if (cropped != decoded) decoded.recycle()
    cropped.copy(Bitmap.Config.ARGB_8888, false)
}.getOrNull()

internal fun shouldPreSaveTileSlot(sdkInt: Int): Boolean = sdkInt < Build.VERSION_CODES.TIRAMISU

internal fun legacyTileHintMessage(appLabel: String, slot: Int): String =
    "Add the “$appLabel” tile (GPay Ready Plus #${slot + 1}) from the Quick Settings edit screen"

private fun saveTileSlotAndRefresh(ctx: Context, slot: Int, pkg: String, spec: String, comp: android.content.ComponentName) {
    GpayFix.setTileSlotApp(ctx, slot, pkg)
    GpayFix.setTileIcon(ctx, slot, spec)
    try { android.service.quicksettings.TileService.requestListeningState(ctx, comp) } catch (_: Throwable) {}
}

private fun addTileForApp(ctx: Context, pkg: String, slot: Int, spec: String, notify: Notifier) {
    val label = GpayFix.labelFor(ctx, pkg)
    val comp = SlotTileService.componentFor(ctx, slot)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        saveTileSlotAndRefresh(ctx, slot, pkg, spec, comp)
        notify.show(legacyTileHintMessage(label, slot), NoteKind.Info)
        return
    }
    val icon = TileIcons.forSpec(ctx, pkg, spec)
    runCatching {
        ctx.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
            comp, label, icon,
            ContextCompat.getMainExecutor(ctx),
        ) { result ->
            val added = android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
            val already = android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            if (TileIcons.shouldCommitTileSlot(result, added, already)) {
                saveTileSlotAndRefresh(ctx, slot, pkg, spec, comp)
                notify.show(
                    if (result == added) "Tile added to Quick Settings" else "Tile updated",
                    NoteKind.Success,
                )
            } else {
                notify.show("Tile not added. You can add it from the Quick Settings edit screen.", NoteKind.Info)
            }
        }
    }.onFailure { notify.show("Add the tile from the Quick Settings edit screen", NoteKind.Info) }
}

private data class HomeStatusSnapshot(
    val usageOk: Boolean,
    val granted: Boolean,
    val pay: GpayFix.PayState,
    val targets: List<String>,
    val controlCount: Int,
    val keptControlCount: Int,
    val missingPerms: Int,
)

internal enum class AppsLoadState { Loading, Empty, Loaded }
internal enum class PermBadgeState { Loading, AllAllowed, Missing }
internal enum class AuditBadgeState { Loading, Blocking, KeptOnly, AllClear }

internal fun resolveReadiness(granted: Boolean?, payReady: Boolean?): Readiness = when {
    granted == null || payReady == null -> Readiness.Loading
    !granted -> Readiness.NeedsSetup
    payReady -> Readiness.Ready
    else -> Readiness.NotReady
}

internal fun resolveAppsState(targets: List<String>?): AppsLoadState = when {
    targets == null -> AppsLoadState.Loading
    targets.isEmpty() -> AppsLoadState.Empty
    else -> AppsLoadState.Loaded
}

internal fun resolvePermBadgeState(missing: Int?): PermBadgeState = when {
    missing == null -> PermBadgeState.Loading
    missing == 0 -> PermBadgeState.AllAllowed
    else -> PermBadgeState.Missing
}

internal fun resolveAuditBadgeState(controlCount: Int?, keptControlCount: Int?): AuditBadgeState = when {
    controlCount == null || keptControlCount == null -> AuditBadgeState.Loading
    controlCount > 0 -> AuditBadgeState.Blocking
    keptControlCount > 0 -> AuditBadgeState.KeptOnly
    else -> AuditBadgeState.AllClear
}

private const val RELEASES_URL = "https://github.com/MaheshTechnicals/GPay-Ready-Plus/releases/latest"

internal fun abiDirsFromEntryNames(entryNames: Sequence<String>): Set<String> =
    entryNames.mapNotNull { name ->
        if (!name.startsWith("lib/")) null
        else name.removePrefix("lib/").substringBefore('/', "").takeIf { it.isNotEmpty() }
    }.toSet()

internal fun isUniversalApk(abiDirs: Set<String>, hasSplits: Boolean): Boolean =
    !hasSplits && abiDirs.size != 1

private suspend fun shareApk(ctx: Context, notify: Notifier) {
    val result = runCatching {
        withContext(Dispatchers.IO) {
            val info = ctx.applicationInfo
            val apk = File(info.sourceDir)
            val hasSplits = !info.splitSourceDirs.isNullOrEmpty()
            val universal = !hasSplits && java.util.zip.ZipFile(apk).use { zip ->
                isUniversalApk(abiDirsFromEntryNames(zip.entries().asSequence().map { it.name }), hasSplits = false)
            }
            if (!universal) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "GPay Ready Plus — pay without turning off your accessibility apps by hand. $RELEASES_URL")
                }
            } else {
                val dest = File(ctx.cacheDir, "GPayReadyPlus.apk").also { apk.copyTo(it, overwrite = true) }
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", dest)
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "GPay Ready Plus — pay without turning off your accessibility apps by hand. https://github.com/MaheshTechnicals/GPay-Ready-Plus")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
    }
    result.onSuccess { send ->
        runCatching {
            ctx.startActivity(Intent.createChooser(send, "Share GPay Ready Plus").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { notify.show("Couldn't share the app", NoteKind.Warning) }
    }.onFailure { notify.show("Couldn't share the app", NoteKind.Warning) }
}

private fun pinToHome(ctx: Context, pkg: String, bmp: Bitmap?, notify: Notifier) {
    val sm = ctx.getSystemService(ShortcutManager::class.java)
    if (sm == null || !sm.isRequestPinShortcutSupported) {
        notify.show("Your launcher doesn't support pinning", NoteKind.Warning); return
    }
    val icon = if (bmp != null) Icon.createWithBitmap(bmp) else Icon.createWithResource(ctx, R.drawable.ic_launcher_fg)
    val target = Intent(ctx, DispatchActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .putExtra(DispatchActivity.EXTRA_PKG, pkg)
        .putExtra(DispatchActivity.EXTRA_TOKEN, GpayFix.dispatchToken(ctx))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val id = "pin_$pkg"
    val info = ShortcutInfo.Builder(ctx, id)
        .setShortLabel(GpayFix.labelFor(ctx, pkg))
        .setIcon(icon).setIntent(target).build()
    runCatching {
        val alreadyPinned = sm.pinnedShortcuts.any { it.id == id }
        if (alreadyPinned) sm.updateShortcuts(listOf(info))
        if (sm.requestPinShortcut(info, null)) {
            notify.show(
                if (alreadyPinned) "Shortcut updated — confirm on your launcher if asked" else "Confirm on your launcher",
                NoteKind.Info,
            )
        } else {
            notify.show("Couldn't add to Home screen", NoteKind.Warning)
        }
    }.onFailure { notify.show("Couldn't add to Home screen", NoteKind.Warning) }
}

/** Opens Android's own settings page for the background notification so it can be switched off there. */
private fun openChannelSettings(ctx: android.content.Context) {
    val i = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, "gpay_auto")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (_: Throwable) {}
}
