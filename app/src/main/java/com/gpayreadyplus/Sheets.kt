package com.gpayreadyplus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpayreadyplus.ui.Accent
import com.gpayreadyplus.ui.AppAvatar
import com.gpayreadyplus.ui.Appearance
import com.gpayreadyplus.ui.ThemeMode
import com.gpayreadyplus.ui.swatch
import com.gpayreadyplus.ui.AppSheet
import com.gpayreadyplus.ui.AppSwitch
import com.gpayreadyplus.ui.GlyphTile
import com.gpayreadyplus.ui.ListRow
import com.gpayreadyplus.ui.LocalNotifier
import com.gpayreadyplus.ui.Mono
import com.gpayreadyplus.ui.NoteKind
import com.gpayreadyplus.ui.Panel
import com.gpayreadyplus.ui.Pill
import com.gpayreadyplus.ui.PrimaryButton
import com.gpayreadyplus.ui.RowDivider
import com.gpayreadyplus.ui.SearchField
import com.gpayreadyplus.ui.SelectMark
import com.gpayreadyplus.ui.Space
import com.gpayreadyplus.ui.TonalButton
import com.gpayreadyplus.ui.pressable
import com.gpayreadyplus.ui.status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SETUP_COMMAND = "adb shell pm grant com.gpayreadyplus android.permission.WRITE_SECURE_SETTINGS"

/** Monospace command block with a one-tap copy. Used in onboarding, status card and setup sheet. */
@Composable
fun CommandBlock(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val notify = LocalNotifier.current
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(Space.lg)) {
            Text(SETUP_COMMAND, style = Mono, color = MaterialTheme.colorScheme.onSurface)
            TextButton(
                onClick = {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("adb command", SETUP_COMMAND))
                    notify.show("Command copied", NoteKind.Success)
                },
                modifier = Modifier.padding(top = Space.xs).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) { Text("Copy command", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// One-time setup
// ---------------------------------------------------------------------------------------------

@Composable
fun SetupSheet(granted: Boolean, onDismiss: () -> Unit) {
    AppSheet(onDismiss, "One-time setup", "Grant one permission over adb. You never need the computer again.") { close ->
        Column(Modifier.padding(horizontal = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            val s = MaterialTheme.status
            Pill(
                if (granted) "Permission granted" else "Not granted yet",
                if (granted) s.okContainer else s.warnContainer,
                if (granted) s.onOkContainer else s.onWarnContainer,
            )
            Step(1, "Enable USB debugging in Developer options, then connect the phone to a computer.")
            Step(2, "Run this command once in a terminal:")
            CommandBlock()
            Step(3, "Unplug. Turn USB debugging off again — the app only needs the permission, not the connection.")
            PrimaryButton("Done", { close() }, Modifier.padding(top = Space.sm, bottom = Space.lg))
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(Space.md))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 3.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// App picker
// ---------------------------------------------------------------------------------------------

@Composable
fun AppPickerSheet(selected: List<String>, onDone: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps by produceState<List<GpayFix.AppItem>?>(null) {
        value = withContext(Dispatchers.Default) {
            runCatching { GpayFix.launchableApps(ctx) }.getOrDefault(emptyList())
        }
    }
    val pickedSaver = remember {
        Saver<List<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toList() })
    }
    var picked by rememberSaveable(stateSaver = pickedSaver) { mutableStateOf(selected) }
    // A saved app that has since been uninstalled isn't listed, so drop it only when apps loaded non-empty.
    LaunchedEffect(apps) { picked = pruneUnavailablePicked(picked, apps) }
    var query by rememberSaveable { mutableStateOf("") }
    // Chosen apps float to the top when the sheet opens; the order then stays put while tapping.
    val ordered by remember(apps) {
        derivedStateOf { apps?.sortedByDescending { it.pkg in selected } }
    }
    val shown by remember { derivedStateOf {
        val all = ordered ?: emptyList()
        if (query.isBlank()) all else all.filter { it.label.contains(query, true) || it.pkg.contains(query, true) }
    } }

    AppSheet(onDismiss, "Choose apps", "Pick the apps that should run with accessibility off.", scrollable = false) { close ->
        SearchField(query, { query = it }, "Search apps", Modifier.padding(horizontal = Space.xl))
        Spacer(Modifier.size(Space.sm))
        Box(Modifier.weight(1f, fill = false).heightIn(min = 240.dp)) {
            if (apps == null) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), strokeWidth = 3.dp)
            } else if (shown.isEmpty()) {
                val emptyMsg = if (apps.isNullOrEmpty() && query.isBlank()) "No launchable apps found" else "No apps match “$query”"
                Text(
                    emptyMsg, Modifier.align(Alignment.Center).padding(Space.xl),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = Space.sm)) {
                    items(shown, key = { it.pkg }) { app ->
                        val on = app.pkg in picked
                        val bg by animateColorAsState(
                            if (on) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                            tween(180), label = "rowBg",
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(MaterialTheme.shapes.large).background(bg)
                                .pressable(role = androidx.compose.ui.semantics.Role.Checkbox) {
                                    picked = if (on) picked.filter { it != app.pkg } else picked + app.pkg
                                }
                                .heightIn(min = 64.dp).padding(horizontal = Space.lg, vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppAvatar(app.pkg, 40.dp)
                            Spacer(Modifier.width(Space.lg))
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    app.pkg, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(Space.md))
                            SelectMark(on)
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(horizontal = Space.xl, vertical = Space.lg)) {
            PrimaryButton(
                if (picked.isEmpty()) "Done" else "Done · ${picked.size} selected",
                { onDone(picked); close() },
            )
        }
    }
}

internal fun pruneUnavailablePicked(picked: List<String>, loadedApps: List<GpayFix.AppItem>?): List<String> {
    if (loadedApps.isNullOrEmpty()) return picked
    val known = loadedApps.mapTo(HashSet(loadedApps.size)) { it.pkg }
    return picked.filter { it in known }
}

// ---------------------------------------------------------------------------------------------
// Home-screen shortcut icon source
// ---------------------------------------------------------------------------------------------

@Composable
fun HomeIconSheet(pkg: String, onPickImage: () -> Unit, onChosen: (Bitmap?) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val notify = LocalNotifier.current
    val scope = rememberCoroutineScope()
    val packs by produceState<List<IconPacks.Pack>?>(null) {
        value = withContext(Dispatchers.Default) { IconPacks.installed(ctx) }
    }
    val label by produceState(pkg, pkg) {
        value = withContext(Dispatchers.Default) { GpayFix.labelFor(ctx, pkg) }
    }
    var loading by remember { mutableStateOf(false) }
    AppSheet(onDismiss, "Home screen icon", "Choose how “$label” looks on your Home screen.") { close ->
        Panel(Modifier.padding(horizontal = Space.gutter)) {
            ListRow(
                "App's own icon", leading = { AppAvatar(pkg, 40.dp) },
                trailing = { Chevron() },
                onClick = {
                    if (loading) return@ListRow
                    loading = true
                    scope.launch {
                        val bmp = withContext(Dispatchers.Default) { TileIcons.appIconBitmap(ctx, pkg, 192) }
                        onChosen(bmp); close()
                    }
                },
            )
            RowDivider()
            ListRow(
                "Choose an image", subtitle = "Pick a picture from your gallery",
                leading = { GlyphTile(Icons.Filled.Add) },
                trailing = { Chevron() },
                onClick = { onPickImage(); close() },
            )
        }
        Spacer(Modifier.size(Space.lg))
        Text(
            "Icon packs", Modifier.padding(horizontal = Space.xl).padding(bottom = Space.sm),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val loadedPacks = packs
        if (loadedPacks == null) {
            Box(Modifier.fillMaxWidth().padding(Space.xl)) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.5.dp)
            }
        } else if (loadedPacks.isEmpty()) {
            Text(
                "No icon packs installed.", Modifier.padding(horizontal = Space.xl).padding(bottom = Space.xl),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Panel(Modifier.padding(horizontal = Space.gutter).padding(bottom = Space.xl)) {
                Column {
                    loadedPacks.forEachIndexed { idx, pack ->
                        if (idx > 0) RowDivider()
                        ListRow(
                            pack.label, leading = { AppAvatar(pack.pkg, 40.dp) }, trailing = { Chevron() },
                            onClick = {
                                if (loading) return@ListRow
                                loading = true
                                scope.launch {
                                    val (icon, missing) = withContext(Dispatchers.Default) {
                                        val chosen = IconPacks.iconFor(ctx, pack.pkg, pkg)
                                        (chosen ?: TileIcons.appIconBitmap(ctx, pkg, 192)) to (chosen == null)
                                    }
                                    if (missing) notify.show("No icon for this app in the pack — using its own icon", NoteKind.Info)
                                    onChosen(icon); close()
                                }
                            },
                        )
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
// Quick Settings tile icon
// ---------------------------------------------------------------------------------------------

private val TILE_ICONS = listOf(
    "ic_tile_payment", "ic_tile_bank", "ic_tile_wallet", "ic_tile_bolt", "ic_tile_lock",
    "ic_tile_shield", "ic_tile_star", "ic_tile_scan", "ic_tile_phone",
    "ic_tile_rupee", "ic_tile_cash", "ic_tile_coin", "ic_tile_receipt", "ic_tile_qr",
    "ic_tile_send", "ic_tile_swap", "ic_tile_cart", "ic_tile_done", "ic_tile_home",
    "ic_tile_heart",
)

@Composable
fun TileIconSheet(pkg: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val label = remember(pkg) { GpayFix.labelFor(ctx, pkg) }
    // spec: "d:<drawable>" (white glyph) | "" (app logo) | "e:<emoji>"
    var spec by remember { mutableStateOf("d:ic_tile_payment") }
    var custom by remember { mutableStateOf("") }

    AppSheet(onDismiss, "Quick Settings tile", "Pick the icon for the “$label” tile.") { close ->
        Column(Modifier.padding(horizontal = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            // Live preview, drawn like a real Quick Settings tile.
            Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.heightIn(min = 72.dp).padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(spec, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) }, label = "preview") { sp ->
                            when {
                                sp.startsWith("e:") -> Text(sp.removePrefix("e:"), style = MaterialTheme.typography.titleMedium)
                                sp.isBlank() -> AppAvatar(pkg, 28.dp)
                                else -> {
                                    val id = ctx.resources.getIdentifier(sp.removePrefix("d:"), "drawable", ctx.packageName)
                                    if (id != 0) Icon(painterResource(id), null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(Space.md))
                    Column {
                        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Tap to run", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                    }
                }
            }

            Text("Glyphs", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                TILE_ICONS.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        row.forEach { name ->
                            val sel = spec == "d:$name"
                            val id = remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName) }
                            val bg by animateColorAsState(
                                if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                tween(160), label = "glyphBg",
                            )
                            Box(
                                Modifier.weight(1f).heightIn(min = 56.dp).clip(MaterialTheme.shapes.large).background(bg)
                                    .pressable { spec = "d:$name"; custom = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (id != 0) Icon(
                                    painterResource(id), name.removePrefix("ic_tile_"),
                                    tint = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        // keep the last row's cells the same width as the full rows
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            Panel(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
                ListRow(
                    "Use the app's logo", leading = { AppAvatar(pkg, 40.dp) },
                    trailing = { SelectMark(spec.isBlank()) },
                    onClick = { spec = ""; custom = "" },
                )
            }

            OutlinedTextField(
                value = custom,
                onValueChange = { v ->
                    val trimmed = trimGraphemes(v, 4)
                    custom = trimmed
                    spec = if (trimmed.isBlank()) "d:ic_tile_payment" else "e:$trimmed"
                },
                singleLine = true, label = { Text("Or type an emoji / symbol") },
                shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Quick Settings tints tile icons to one colour, so the glyphs read best.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton("Add tile", { onConfirm(spec); close() }, Modifier.padding(bottom = Space.lg))
        }
    }
}

internal fun trimGraphemes(text: String, maxGraphemes: Int): String {
    if (text.isEmpty() || maxGraphemes <= 0) return ""
    // android.icu.text.BreakIterator handles ZWJ emoji on Android 28+; in JVM unit tests
    // framework stubs return null, so fall back to java.text.BreakIterator.
    val icu = runCatching { android.icu.text.BreakIterator.getCharacterInstance() }.getOrNull()
    val end = if (icu != null) {
        icu.setText(text)
        advanceGraphemes(maxGraphemes, icu.first(), { icu.next() }, android.icu.text.BreakIterator.DONE)
    } else {
        val bi = java.text.BreakIterator.getCharacterInstance()
        bi.setText(text)
        advanceGraphemes(maxGraphemes, bi.first(), { bi.next() }, java.text.BreakIterator.DONE)
    }
    return text.substring(0, end)
}

private inline fun advanceGraphemes(maxGraphemes: Int, start: Int, next: () -> Int, done: Int): Int {
    var count = 0
    var end = start
    while (count < maxGraphemes) {
        val pos = next()
        if (pos == done) break
        end = pos
        count++
    }
    return end
}

@Composable
fun TileReplaceSheet(
    pkg: String,
    slots: List<Pair<Int, String?>>,
    onPickSlot: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val label = remember(pkg) { GpayFix.labelFor(ctx, pkg) }
    AppSheet(
        onDismiss,
        "All 5 tiles are used",
        "Choose which existing tile to replace with “$label”.",
    ) { close ->
        Panel(Modifier.padding(horizontal = Space.gutter).padding(bottom = Space.xl)) {
            Column {
                slots.forEachIndexed { idx, (slot, existingPkg) ->
                    if (idx > 0) RowDivider()
                    val existingLabel = existingPkg?.let { GpayFix.labelFor(ctx, it) } ?: "Tile ${slot + 1}"
                    ListRow(
                        existingLabel,
                        subtitle = "Tile ${slot + 1}${if (existingPkg != null) " · $existingPkg" else ""}",
                        leading = {
                            if (existingPkg != null) AppAvatar(existingPkg, 40.dp)
                            else GlyphTile(Icons.Filled.Settings)
                        },
                        trailing = { Pill("Replace", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) },
                        onClick = { onPickSlot(slot); close() },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Overlay apps
// ---------------------------------------------------------------------------------------------

@Composable
fun OverlaySheet(apps: List<GpayFix.AppItem>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AppSheet(
        onDismiss, "Apps drawing over the screen",
        "With “Display over other apps” on, these can make Google Pay refuse to run. Tap a row and find the app in the list to turn it off.",
    ) { close ->
        Panel(Modifier.padding(horizontal = Space.gutter)) {
            Column {
                apps.forEachIndexed { idx, app ->
                    if (idx > 0) RowDivider()
                    ListRow(
                        app.label, subtitle = app.pkg,
                        leading = { AppAvatar(app.pkg, 40.dp) },
                        trailing = { Pill("Open list", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) },
                        onClick = { runCatching { ctx.startActivity(OverlayApps.settingsIntent(app.pkg)) } },
                    )
                }
            }
        }
        Text(
            "Tip: once your browser's popups work again, the overlay is gone.",
            Modifier.padding(horizontal = Space.xl, vertical = Space.lg),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PrimaryButton("Done", { close() }, Modifier.padding(horizontal = Space.xl).padding(bottom = Space.lg))
    }
}

// ---------------------------------------------------------------------------------------------
// Still blocked → restart
// ---------------------------------------------------------------------------------------------

@Composable
fun RestartSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AppSheet(onDismiss, "Still blocked?", "Google Pay 356 remembers the blocked check until the phone restarts.") { close ->
        Column(Modifier.padding(horizontal = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Step(1, "Turn off the red services in the accessibility check.")
            Step(2, "Restart the phone. This is the only thing that forces a fresh check.")
            Step(3, "Open Google Pay and pay before turning those services back on.")
            Text(
                "Force-stopping Google Play services does not clear it on version 356. A “device doesn't meet security standards” message is a different check (Play Integrity) that this app can't change.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TonalButton(
                "Open Play services info",
                { runCatching { ctx.startActivity(GpayFix.appInfoIntent(GpayFix.GMS)) }; close() },
                Modifier.fillMaxWidth(), icon = Icons.Filled.Settings,
            )
            PrimaryButton("Got it", { close() }, Modifier.padding(bottom = Space.lg))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Accessibility audit
// ---------------------------------------------------------------------------------------------

@Composable
fun A11yAuditSheet(granted: Boolean, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val notify = LocalNotifier.current
    val s = MaterialTheme.status
    var version by remember { mutableIntStateOf(0) }
    val svcs = remember(version) { A11yAudit.services(ctx) }
    var keepVersion by remember { mutableIntStateOf(0) }
    val keep = remember(keepVersion) { GpayFix.keepSet(ctx) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                version++
                keepVersion++
                onChanged()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val controlOn = svcs.count { it.enabled && it.tier == A11yAudit.Tier.CONTROL && GpayFix.canonicalComponent(it.component) !in keep }
    val keptControlOn = svcs.count { it.enabled && it.tier == A11yAudit.Tier.CONTROL && GpayFix.canonicalComponent(it.component) in keep }

    fun tierContainer(t: A11yAudit.Tier) = when (t) {
        A11yAudit.Tier.CONTROL -> s.badContainer; A11yAudit.Tier.READ -> s.warnContainer; A11yAudit.Tier.MINIMAL -> s.okContainer
    }
    fun tierOn(t: A11yAudit.Tier) = when (t) {
        A11yAudit.Tier.CONTROL -> s.onBadContainer; A11yAudit.Tier.READ -> s.onWarnContainer; A11yAudit.Tier.MINIMAL -> s.onOkContainer
    }
    fun tierDot(t: A11yAudit.Tier) = when (t) {
        A11yAudit.Tier.CONTROL -> s.bad; A11yAudit.Tier.READ -> s.warn; A11yAudit.Tier.MINIMAL -> s.ok
    }
    fun tierLabel(t: A11yAudit.Tier) = when (t) {
        A11yAudit.Tier.CONTROL -> "Blocks GPay"; A11yAudit.Tier.READ -> "Reads screen"; A11yAudit.Tier.MINIMAL -> "Safe"
    }

    AppSheet(onDismiss, "Accessibility check", "Google Pay only objects to services that can control or capture the screen.") { close ->
        Column(Modifier.padding(horizontal = Space.gutter), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            // Summary
            val allClear = controlOn == 0 && keptControlOn == 0
            val sumContainer = when {
                controlOn > 0 -> s.badContainer
                keptControlOn > 0 -> s.warnContainer
                else -> s.okContainer
            }
            val sumOnContainer = when {
                controlOn > 0 -> s.onBadContainer
                keptControlOn > 0 -> s.onWarnContainer
                else -> s.onOkContainer
            }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = sumContainer,
                modifier = Modifier.fillMaxWidth().animateContentSize(),
            ) {
                Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (allClear) Icons.Filled.Check else Icons.Filled.Warning, null,
                        tint = sumOnContainer, modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(Space.md))
                    Column {
                        Text(
                            when {
                                controlOn > 0 -> "$controlOn enabled service${if (controlOn > 1) "s" else ""} can block GPay"
                                keptControlOn > 0 -> "$keptControlOn kept service${if (keptControlOn > 1) "s" else ""} can still block GPay"
                                else -> "Nothing here will block payments"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = sumOnContainer,
                        )
                        Text(
                            when {
                                controlOn > 0 -> "Turn them off, then restart the phone to clear the block."
                                keptControlOn > 0 -> "Marked “Stays on” — tap a row below to let the app turn it off."
                                else -> "Reboot once if you just turned something off."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = sumOnContainer,
                        )
                    }
                }
            }

            if (!granted) {
                Text(
                    "Switching services off in one tap needs the one-time adb setup. Until then you can turn them off in Settings → Accessibility.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (svcs.isEmpty()) {
                Text(
                    "No accessibility services are installed.", Modifier.padding(Space.xl),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Panel {
                    Column {
                        svcs.forEachIndexed { idx, sv ->
                            val kept = GpayFix.canonicalComponent(sv.component) in keep
                            ListRow(
                                sv.label,
                                onClick = {
                                    GpayFix.setKept(ctx, sv.component, !kept); keepVersion++; onChanged()
                                    notify.show(
                                        if (!kept) "${sv.label} will stay on while you pay" else "${sv.label} will be turned off while you pay",
                                        if (!kept && sv.tier == A11yAudit.Tier.CONTROL) NoteKind.Warning else NoteKind.Info,
                                    )
                                },
                                leading = {
                                    Box {
                                        AppAvatar(sv.pkg, 40.dp)
                                        Box(
                                            Modifier.align(Alignment.BottomEnd).size(14.dp)
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                                .padding(2.dp).background(tierDot(sv.tier), CircleShape),
                                        )
                                    }
                                },
                                supporting = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                                    ) {
                                        if (kept) Pill("Stays on", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                        else Pill(tierLabel(sv.tier), tierContainer(sv.tier), tierOn(sv.tier))
                                        Text(
                                            sv.powers(), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailing = {
                                    if (granted) {
                                        AppSwitch(sv.enabled, { on ->
                                            val ok = A11yAudit.setEnabled(ctx, sv.component, on)
                                            version++; onChanged()
                                            if (!ok) notify.show("Couldn't change ${sv.label} — check adb permission", NoteKind.Warning)
                                        })
                                    } else if (sv.enabled) {
                                        Pill("On", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                            )
                            if (idx < svcs.lastIndex) RowDivider()
                        }
                    }
                }
            }

            Text(
                "Tap a service to keep it on while you pay — GPay Ready Plus will leave it alone when it switches accessibility off. Services marked “Reads screen” or “Safe” can usually stay on; “Blocks GPay” ones may stop payments.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            AnimatedVisibility(granted && controlOn > 0) {
                PrimaryButton(
                    "Turn off $controlOn blocking service${if (controlOn > 1) "s" else ""}",
                    {
                        val n = A11yAudit.disableControlling(ctx)
                        version++; onChanged()
                        if (n > 0) {
                            notify.show("Turned off $n service${if (n > 1) "s" else ""}. Restart the phone to clear the block.", NoteKind.Success)
                        } else {
                            notify.show("Couldn't turn off blocking services — check adb permission", NoteKind.Warning)
                        }
                    },
                    container = s.bad, content = s.onBad,
                )
            }
            if (!granted) {
                PrimaryButton("Open Accessibility settings", { runCatching { ctx.startActivity(GpayFix.accessibilitySettings()) } })
            }
            TextButton(onClick = { close() }, Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = Space.sm)) {
                Text("Close", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Appearance
// ---------------------------------------------------------------------------------------------

@Composable
fun AppearanceSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val accents = remember { Accent.entries.filter { !it.dynamic || android.os.Build.VERSION.SDK_INT >= 31 } }
    AppSheet(onDismiss, title = "Appearance", subtitle = "Choose how GPay Ready Plus looks.") { close ->
        Column(Modifier.padding(horizontal = Space.lg)) {
            Text("Theme", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                ThemeMode.entries.forEach { m ->
                    val on = Appearance.mode == m
                    val bg by animateColorAsState(
                        if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, tween(200), label = "mode",
                    )
                    val fg by animateColorAsState(
                        if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, tween(200), label = "modeFg",
                    )
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(bg)
                            .pressable(role = Role.RadioButton, onClick = { Appearance.set(ctx, m) }),
                        contentAlignment = Alignment.Center,
                    ) { Text(m.label, style = MaterialTheme.typography.labelLarge, color = fg) }
                }
            }
            Spacer(Modifier.height(Space.lg))
            Text("Accent colour", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.sm))
            accents.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = Space.sm), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { a ->
                        val on = Appearance.accent == a
                        Column(
                            Modifier.width(56.dp).pressable(role = Role.RadioButton, onClick = { Appearance.set(ctx, a) }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(a.swatch())
                                    .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (on) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Text(
                                a.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    // Keep the last row's swatches left-aligned on the same grid.
                    repeat(5 - row.size) { Spacer(Modifier.width(56.dp)) }
                }
            }
            Spacer(Modifier.height(Space.md))
            PrimaryButton("Done", close)
        }
    }
}
