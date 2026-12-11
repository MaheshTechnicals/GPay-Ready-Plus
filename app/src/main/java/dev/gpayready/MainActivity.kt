package dev.gpayready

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
import android.provider.MediaStore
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.gpayready.ui.AppAvatar
import dev.gpayready.ui.AppSwitch
import dev.gpayready.ui.Appearance
import dev.gpayready.ui.GPayTheme
import dev.gpayready.ui.GlyphTile
import dev.gpayready.ui.PaletteIcon
import dev.gpayready.ui.ListRow
import dev.gpayready.ui.LocalNotifier
import dev.gpayready.ui.NoteKind
import dev.gpayready.ui.NotifyHost
import dev.gpayready.ui.Notifier
import dev.gpayready.ui.Panel
import dev.gpayready.ui.Pill
import dev.gpayready.ui.PrimaryButton
import dev.gpayready.ui.Reveal
import dev.gpayready.ui.RowDivider
import dev.gpayready.ui.SectionHeader
import dev.gpayready.ui.Space
import dev.gpayready.ui.TonalButton
import dev.gpayready.ui.pressable
import dev.gpayready.ui.rememberNotifier
import dev.gpayready.ui.status
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Revive the automation if it's enabled but not running (killed by reinstall / low memory).
        if (GpayFix.autoEnabled(this) && GpayFix.hasUsageAccess(this)) {
            runCatching { GpayWatchService.start(this) }
        }
        setContent { GPayTheme { Root() } }
    }
}

@Composable
private fun Root() {
    val ctx = LocalContext.current
    val host = remember { SnackbarHostState() }
    val notifier = rememberNotifier(host)
    var onboarding by remember { mutableStateOf(!GpayFix.onboarded(ctx)) }

    // Re-opened from the info button: back returns to the app instead of closing it.
    androidx.activity.compose.BackHandler(enabled = onboarding && GpayFix.onboarded(ctx)) { onboarding = false }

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

    var showPicker by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(false) }
    var showAudit by remember { mutableStateOf(false) }
    var showRestart by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showPerms by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = showSettings) { showSettings = false }
    var homeSheetPkg by remember { mutableStateOf<String?>(null) }
    var tileSheetPkg by remember { mutableStateOf<String?>(null) }
    var pendingImagePkg by remember { mutableStateOf<String?>(null) }

    var overlayVersion by remember { mutableIntStateOf(0) }
    val overlaySuspects by androidx.compose.runtime.produceState(emptyList<GpayFix.AppItem>(), overlayVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { OverlayApps.suspects(ctx) }
    }
    val usageOk = remember(tick) { GpayFix.hasUsageAccess(ctx) }
    val granted = remember(tick) { GpayFix.isWriteGranted(ctx) }
    val pay = remember(tick) { GpayFix.payState(ctx) }
    val targets = remember(tick) { GpayFix.targetPackages(ctx) }
    val controlCount = remember(tick) { A11yAudit.controllingCount(ctx) }

    fun enableAuto(): Boolean {
        if (!GpayFix.hasUsageAccess(ctx)) {
            pendingAuto = true
            notify.show("Allow Usage Access for GPay Ready, then come back", NoteKind.Info)
            ctx.startActivity(GpayFix.usageAccessSettings())
            return false
        }
        GpayFix.setAutoEnabled(ctx, true); autoOn = true; pendingAuto = false
        GpayWatchService.start(ctx)
        return true
    }

    LaunchedEffect(tick) { GpayFix.rememberIfOn(ctx) }
    // Keep the status live (it can change from the automation / tile / another app).
    // Only while the screen is actually visible — a stopped activity must not keep waking the CPU.
    val lifecycle = (ctx as androidx.activity.ComponentActivity).lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                tick++
                // Overlay permissions change in another screen; look again every ~16s.
                if (tick % 8 == 0) overlayVersion++
                if (GpayFix.debugMode(ctx)) runCatching { DebugStatus.post(ctx) }
                // Back from the Usage Access screen with the permission granted → finish turning Auto on.
                if (pendingAuto && GpayFix.hasUsageAccess(ctx)) {
                    if (enableAuto()) notify.show("Auto restore is on", NoteKind.Success)
                }
                delay(2000)
            }
        }
    }

    val requestNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    fun needsNotifPerm() = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    LaunchedEffect(Unit) {
        if (GpayFix.debugMode(ctx) && needsNotifPerm()) requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val pkg = pendingImagePkg
        if (uri != null && pkg != null) pinToHome(ctx, pkg, loadBitmap(ctx, uri), notify)
        pendingImagePkg = null
    }

    // ---- sheets ----
    if (showPicker) AppPickerSheet(
        selected = targets,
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
    tileSheetPkg?.let { pkg ->
        TileIconSheet(pkg, onConfirm = { spec -> addTileForApp(ctx, pkg, spec, notify) }, onDismiss = { tileSheetPkg = null })
    }
    if (showOverlay) OverlaySheet(overlaySuspects, onDismiss = { showOverlay = false; overlayVersion++ })
    if (showAudit) A11yAuditSheet(granted, onChanged = { tick++ }, onDismiss = { showAudit = false })
    if (showRestart) RestartSheet(onDismiss = { showRestart = false })
    if (showSetup) SetupSheet(granted, onDismiss = { showSetup = false })
    if (showPerms) PermissionsSheet(onSecure = { showSetup = true }, onChanged = { tick++ }, onDismiss = { showPerms = false })
    if (showAppearance) AppearanceSheet(onDismiss = { showAppearance = false })

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    // ---- sections ----
    val statusSection: @Composable () -> Unit = {
        Reveal(0) { StatusHero(granted, pay, onSetup = { showSetup = true }, onRestart = { showRestart = true }) }
    }

    val appsSection: @Composable () -> Unit = {
        Reveal(1) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("Your apps") {
                    TextButton(onClick = { showPicker = true }) {
                        Text(if (targets.isEmpty()) "Choose" else "Edit", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (targets.isEmpty()) {
                    EmptyApps(onChoose = { showPicker = true })
                } else {
                    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        targets.forEach { pkg ->
                            androidx.compose.runtime.key(pkg) {
                                AppCard(
                                    pkg = pkg, tick = tick, autoOn = autoOn && usageOk,
                                    onRun = {
                                        when {
                                            !granted -> {
                                                notify.show("Finish the one-time setup first", NoteKind.Warning)
                                                showSetup = true
                                            }
                                            ctx.packageManager.getLaunchIntentForPackage(pkg) == null ->
                                                notify.show("${GpayFix.labelFor(ctx, pkg)} isn't installed", NoteKind.Warning)
                                            else -> {
                                                GpayFix.runFixFor(ctx, pkg)
                                                if (!autoOn) notify.show("Switched off. Turn on Auto restore to bring it back.", NoteKind.Info)
                                            }
                                        }
                                        tick++
                                    },
                                    onAddHome = { homeSheetPkg = pkg },
                                    onAddTile = { tileSheetPkg = pkg },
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

    val permSection: @Composable () -> Unit = {
        Reveal(1) {
            val missing = remember(tick) { Perms.missing(ctx) }
            val st = MaterialTheme.status
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Panel {
                    ListRow(
                        "Permissions",
                        subtitle = if (missing == 0) "Everything is allowed" else "$missing still need${if (missing == 1) "s" else ""} your OK",
                        leading = { GlyphTile(if (missing == 0) Icons.Filled.Check else Icons.Filled.Warning, if (missing == 0) st.okContainer else st.warnContainer, if (missing == 0) st.onOkContainer else st.onWarnContainer) },
                        trailing = {
                            if (missing > 0) Pill("$missing to allow", st.warnContainer, st.onWarnContainer)
                            else Pill("All set", st.okContainer, st.onOkContainer)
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
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SectionHeader("Automation")
                Panel {
                    ListRow(
                        "Auto restore",
                        subtitle = when {
                            autoOn && !usageOk -> "Usage Access was turned off. Tap to allow it again."
                            autoOn -> "Accessibility comes back when you close a selected app"
                            else -> "Switch services back on automatically after you pay"
                        },
                        leading = { GlyphTile(Icons.Filled.Refresh) },
                        onClick = if (autoOn && !usageOk) ({ enableAuto() }) else null,
                        trailing = {
                            AppSwitch(autoOn, { on ->
                                if (on) enableAuto()
                                else { GpayFix.setAutoEnabled(ctx, false); autoOn = false; pendingAuto = false; GpayWatchService.stop(ctx); DebugStatus.invalidate(); tick++ }
                            })
                        },
                    )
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
                    ListRow(
                        "Accessibility check",
                        subtitle = "See which services Google Pay blocks",
                        leading = {
                            GlyphTile(
                                if (controlCount > 0) Icons.Filled.Warning else Icons.Filled.Check,
                                container = if (controlCount > 0) s.warnContainer else s.okContainer,
                                tint = if (controlCount > 0) s.onWarnContainer else s.onOkContainer,
                            )
                        },
                        trailing = {
                            if (controlCount > 0) Pill("$controlCount block", s.badContainer, s.onBadContainer)
                            else Pill("All clear", s.okContainer, s.onOkContainer)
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
                            val n = GpayFix.restoreAfterUse(ctx)
                            if (n > 0) notify.show("Restored $n service${if (n > 1) "s" else ""}", NoteKind.Success)
                            else notify.show("Nothing saved to restore yet", NoteKind.Info)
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
                        subtitle = if (granted) "Permission granted" else "Needed once, over adb",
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
                        "Share GPay Ready",
                        subtitle = "Send the app to a friend",
                        leading = { GlyphTile(Icons.Filled.Share) },
                        trailing = { Chevron() },
                        onClick = { shareApk(ctx, notify) },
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
                title = { AnimatedContent(if (showSettings) "Settings" else "GPay Ready", transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "barTitle") { Text(it) } },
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

private enum class Readiness { NeedsSetup, NotReady, Ready }

@Composable
private fun StatusHero(granted: Boolean, pay: GpayFix.PayState, onSetup: () -> Unit, onRestart: () -> Unit) {
    val s = MaterialTheme.status
    val state = when {
        !granted -> Readiness.NeedsSetup
        pay.ready -> Readiness.Ready
        else -> Readiness.NotReady
    }
    val container by animateColorAsState(
        when (state) { Readiness.Ready -> s.okContainer; Readiness.NotReady -> s.warnContainer; Readiness.NeedsSetup -> s.badContainer },
        tween(400), label = "heroBg",
    )
    val content by animateColorAsState(
        when (state) { Readiness.Ready -> s.onOkContainer; Readiness.NotReady -> s.onWarnContainer; Readiness.NeedsSetup -> s.onBadContainer },
        tween(400), label = "heroFg",
    )
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.large, color = container, contentColor = content) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(content.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Crossfade(state, animationSpec = tween(300), label = "heroIcon") { st ->
                        Icon(if (st == Readiness.Ready) Icons.Filled.Check else Icons.Filled.Warning, null, Modifier.size(22.dp))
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
                                Readiness.Ready -> "Ready to pay"
                                Readiness.NotReady -> "Not ready yet"
                                Readiness.NeedsSetup -> "Setup needed"
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            when (st) {
                                Readiness.Ready -> "Accessibility, Developer options and USB debugging are off."
                                Readiness.NotReady -> "Still on: " + listOfNotNull(
                                    "Accessibility".takeIf { pay.a11yOn }, "Developer options".takeIf { pay.devOn }, "USB debugging".takeIf { pay.usbOn },
                                ).joinToString(" · ")
                                Readiness.NeedsSetup -> "Grant one permission over adb so the app can switch things off."
                            },
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }

            if (granted) {
                val bigText = LocalConfiguration.current.fontScale > 1.3f
                if (bigText) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                        StateChip("Accessibility", pay.a11yOn, Modifier.fillMaxWidth())
                        StateChip("Dev options", pay.devOn, Modifier.fillMaxWidth())
                        StateChip("USB debug", pay.usbOn, Modifier.fillMaxWidth())
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                    StateChip("Accessibility", pay.a11yOn, Modifier.weight(1f))
                    StateChip("Dev options", pay.devOn, Modifier.weight(1f))
                    StateChip("USB debug", pay.usbOn, Modifier.weight(1f))
                }
                // The one thing the three chips can't show: Google Pay may still remember an earlier block.
                if (state == Readiness.Ready) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
                            .pressable(role = androidx.compose.ui.semantics.Role.Button, onClick = onRestart),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Still blocked? Restart once to clear Google Pay's saved check.",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        )
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp))
                    }
                } else {
                    Text(
                        "Tap Run fix on an app below, and everything switches off before it opens.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                dev.gpayready.CommandBlock()
                PrimaryButton("Open setup guide", onSetup, container = content, content = container)
            }
        }
    }
}

@Composable
private fun StateChip(label: String, on: Boolean, modifier: Modifier = Modifier) {
    val s = MaterialTheme.status
    val dot by animateColorAsState(if (on) s.warn else s.ok, tween(300), label = "chipDot")
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)) {
        Column(Modifier.padding(horizontal = Space.md, vertical = Space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (on) "On" else "Off", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Apps
// ---------------------------------------------------------------------------------------------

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

private fun loadBitmap(ctx: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri))
    } else {
        @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
    }.copy(Bitmap.Config.ARGB_8888, false)
}.getOrNull()

private fun addTileForApp(ctx: Context, pkg: String, spec: String, notify: Notifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        notify.show("Add the tile from the Quick Settings edit screen", NoteKind.Info); return
    }
    val slot = GpayFix.assignTileSlot(ctx, pkg)
    GpayFix.setTileIcon(ctx, slot, spec)
    val label = GpayFix.labelFor(ctx, pkg)
    runCatching {
        ctx.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
            SlotTileService.componentFor(ctx, slot), label, TileIcons.forSlot(ctx, slot),
            ContextCompat.getMainExecutor(ctx),
        ) { result ->
            when (result) {
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                    notify.show("Tile added to Quick Settings", NoteKind.Success)
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    notify.show("Tile updated", NoteKind.Success)
                else -> notify.show("Tile not added. You can add it from the Quick Settings edit screen.", NoteKind.Info)
            }
        }
    }.onFailure { notify.show("Add the tile from the Quick Settings edit screen", NoteKind.Info) }
}

private fun shareApk(ctx: Context, notify: Notifier) {
    runCatching {
        val apk = File(ctx.applicationInfo.sourceDir)
        val dest = File(ctx.cacheDir, "GPayReady.apk").also { apk.copyTo(it, overwrite = true) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", dest)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "GPay Ready — pay without turning off your accessibility apps by hand. https://github.com/gdr1999/gpay-india-accessibility-fix")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share GPay Ready").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val info = ShortcutInfo.Builder(ctx, "pin_$pkg")
        .setShortLabel(GpayFix.labelFor(ctx, pkg))
        .setIcon(icon).setIntent(target).build()
    runCatching { sm.requestPinShortcut(info, null); notify.show("Added to Home screen", NoteKind.Success) }
        .onFailure { notify.show("Couldn't add to Home screen", NoteKind.Warning) }
}

/** Opens Android's own settings page for the background notification so it can be switched off there. */
private fun openChannelSettings(ctx: android.content.Context) {
    val i = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, "gpay_auto")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }
}
