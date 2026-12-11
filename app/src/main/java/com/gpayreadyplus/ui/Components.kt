package com.gpayreadyplus.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gpayreadyplus.TileIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Press feedback
// ---------------------------------------------------------------------------------------------

/** Clickable with a subtle spring "press in" so every tappable surface feels the same. */
@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.975f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return this.scale(s).clickable(
        interactionSource = source, indication = LocalIndication.current,
        enabled = enabled, role = role, onClick = onClick,
    )
}

// ---------------------------------------------------------------------------------------------
// Entrance animation for list content
// ---------------------------------------------------------------------------------------------

/** Fades + slides content in once, staggered by [index]. */
@Composable
fun Reveal(index: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { delay((index.coerceAtMost(8) * 45).toLong()); state.targetState = true }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(280)) + slideInVertically(tween(320)) { it / 10 },
        modifier = modifier,
    ) { content() }
}

// ---------------------------------------------------------------------------------------------
// App icon (loaded off the main thread, cached, cross-faded in)
// ---------------------------------------------------------------------------------------------

private val iconCache = object : LruCache<String, Bitmap>(64) {}

@Composable
fun AppAvatar(pkg: String, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(iconCache.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                TileIcons.appIconBitmap(ctx, pkg, 128)?.also { iconCache.put(pkg, it) }
            }
        }
    }
    val shape = RoundedCornerShape(size * 0.28f)
    Box(modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Crossfade(bmp, animationSpec = tween(200), label = "avatar") { b ->
            if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Layout primitives
// ---------------------------------------------------------------------------------------------

/** Rounded group container. Rows inside are separated with [RowDivider]. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = container) {
        Column(content = content)
    }
}

@Composable
fun RowDivider(startInset: Dp = 72.dp) {
    Box(
        Modifier.fillMaxWidth().padding(start = startInset, end = Space.lg).height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action?.invoke(this)
    }
}

/** Square-ish tinted tile that carries a glyph. Standard 40dp. */
@Composable
fun GlyphTile(
    icon: ImageVector,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    size: Dp = 40.dp,
) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(container),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f)) }
}

/** The one settings-style row used across the app: 56dp+ tall, leading / text / trailing. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val base = if (onClick != null) modifier.pressable(role = Role.Button, onClick = onClick) else modifier
    Row(
        base.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(Space.lg)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (supporting != null) Box(Modifier.padding(top = 4.dp)) { supporting() }
            if (subtitle != null) {
                Text(
                    subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) { Spacer(Modifier.width(Space.md)); trailing() }
    }
}

@Composable
fun Pill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Surface(modifier, color = container, shape = CircleShape) {
        Text(
            text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1,
        )
    }
}

@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    Switch(
        checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
        thumbContent = {
            AnimatedVisibility(checked, enter = scaleIn(tween(150)), exit = scaleOut(tween(100))) {
                Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize))
            }
        },
    )
}

/** Round multi-select marker that animates between an empty ring and a filled check. */
@Composable
fun SelectMark(checked: Boolean) {
    val fill by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primary else Color.Transparent, tween(180), label = "markFill",
    )
    val ring by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, tween(180), label = "markRing",
    )
    Box(
        Modifier.size(24.dp).drawBehind {
            drawCircle(fill)
            drawCircle(ring, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(checked, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)), exit = scaleOut(tween(90))) {
            Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Buttons (standard sizes: 56dp primary, 48dp secondary)
// ---------------------------------------------------------------------------------------------

@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, enabled: Boolean = true,
    container: Color = MaterialTheme.colorScheme.primary, content: Color = MaterialTheme.colorScheme.onPrimary,
) {
    androidx.compose.material3.Button(
        onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.large,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------------------------
// Search field
// ---------------------------------------------------------------------------------------------

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    TextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            AnimatedVisibility(value.isNotEmpty(), enter = scaleIn(), exit = scaleOut()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "Clear search") }
            }
        },
        keyboardOptions = KeyboardOptions.Default,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// Bottom sheet scaffold (replaces every AlertDialog)
// ---------------------------------------------------------------------------------------------

/**
 * Standard modal sheet. [content] receives `close()`, which animates the sheet away before
 * telling the caller — so buttons inside a sheet dismiss smoothly instead of popping.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    val notifier = LocalNotifier.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetMaxWidth = Space.maxContent + 80.dp,
    ) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (title != null) {
                Column(Modifier.padding(horizontal = Space.xl).padding(bottom = Space.md)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (subtitle != null) {
                        Text(
                            subtitle, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            // Tall content (big fonts, landscape, small phones) scrolls inside the sheet instead of being
            // clipped. Sheets that host their own lazy list opt out and manage scrolling themselves.
            if (scrollable) Column(Modifier.verticalScroll(rememberScrollState())) { content(close) }
            else content(close)
        }
        // The sheet is its own window, so it carries its own snackbar host (same state as the screen's).
        NotifyHost(notifier.host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Snackbar notifications (replace system Toasts)
// ---------------------------------------------------------------------------------------------

enum class NoteKind { Info, Success, Warning }

private class Note(
    override val message: String,
    val kind: NoteKind,
    override val actionLabel: String?,
) : SnackbarVisuals {
    override val withDismissAction = false
    override val duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
}

class Notifier(val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(message: String, kind: NoteKind = NoteKind.Info, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            if (host.showSnackbar(Note(message, kind, actionLabel)) == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }
}

val LocalNotifier = compositionLocalOf<Notifier> { error("Notifier not provided") }

@Composable
fun NotifyHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data -> NoteCard(data) }
}

@Composable
private fun NoteCard(data: SnackbarData) {
    val note = data.visuals as? Note
    val kind = note?.kind ?: NoteKind.Info
    val s = MaterialTheme.status
    val (icon, tint) = when (kind) {
        NoteKind.Success -> Icons.Filled.CheckCircle to s.ok
        NoteKind.Warning -> Icons.Filled.Warning to s.warn
        NoteKind.Info -> Icons.Filled.Info to MaterialTheme.colorScheme.inversePrimary
    }
    Surface(
        Modifier.padding(horizontal = Space.gutter, vertical = Space.sm).widthIn(max = Space.maxContent),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.inverseSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(start = Space.lg, end = if (data.visuals.actionLabel != null) 4.dp else Space.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = if (kind == NoteKind.Info) tint else tintOnDark(kind, tint), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Space.md))
            Text(
                data.visuals.message, Modifier.weight(1f).padding(vertical = Space.md),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.inverseOnSurface,
            )
            data.visuals.actionLabel?.let { label ->
                TextButton(onClick = { data.performAction() }) {
                    Text(label, color = MaterialTheme.colorScheme.inversePrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

// Success/warning tints sit on the inverse (dark-on-light / light-on-dark) surface, so use the
// brighter variants that stay legible there.
private fun tintOnDark(kind: NoteKind, base: Color): Color = when (kind) {
    NoteKind.Success -> Color(0xFF7ED9A4)
    NoteKind.Warning -> Color(0xFFFFB95C)
    NoteKind.Info -> base
}

@Composable
fun rememberNotifier(host: SnackbarHostState): Notifier {
    val scope = rememberCoroutineScope()
    return remember(host, scope) { Notifier(host, scope) }
}

/** Animated width helper for pager dots etc. */
@Composable
fun animatedDp(target: Dp, label: String = "dp"): Dp {
    val v by animateDpAsState(target, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = label)
    return v
}

/** Material "palette" glyph — not part of icons-core, so it's drawn here. */
val PaletteIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        "Palette", 24.dp, 24.dp, 24f, 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
            "M12,2C6.49,2 2,6.49 2,12s4.49,10 10,10c1.38,0 2.5,-1.12 2.5,-2.5 0,-0.61 -0.23,-1.2 -0.64,-1.67 -0.08,-0.1 -0.13,-0.21 -0.13,-0.33 0,-0.28 0.22,-0.5 0.5,-0.5H16c3.31,0 6,-2.69 6,-6 0,-4.96 -4.49,-9 -10,-9zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5S18.33,12 17.5,12z",
        ).toNodes(),
        fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
    ).build()
}
