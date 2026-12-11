package com.gpayreadyplus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gpayreadyplus.ui.AppSwitch
import com.gpayreadyplus.ui.PrimaryButton
import com.gpayreadyplus.ui.Space
import com.gpayreadyplus.ui.animatedDp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private class OnbPage(val title: String, val body: String)

private val PAGES = listOf(
    OnbPage(
        "Pay without the hassle",
        "Google Pay and some banking apps refuse to run while an automation app is switched on. GPay Ready Plus turns the risky services off while you pay, then puts everything back.",
    ),
    OnbPage(
        "One permission, once",
        "Android needs a single permission granted over adb. Run this from a computer one time. After that the app works on its own.",
    ),
    OnbPage(
        "Shortcuts that do the work",
        "Pin any app to your Home screen or Quick Settings. Tapping it switches the services off in the background and opens the app as normal.",
    ),
    OnbPage(
        "Everything comes back",
        "Turn on Auto and your accessibility services return the moment you close the app. For apps that hand off to Google Pay, you can keep them off instead.",
    ),
    OnbPage(
        "Allow what it needs",
        "Tap Allow on each row. They turn green as you come back. You can finish this later from Settings → Permissions.",
    ),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val state = rememberPagerState(pageCount = { PAGES.size })
    val scope = rememberCoroutineScope()
    val last = state.currentPage == PAGES.lastIndex

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = Space.maxContent).fillMaxSize()
                .padding(horizontal = Space.gutter),
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDone, enabled = !last) {
                    Text(if (last) "" else "Skip", style = MaterialTheme.typography.labelLarge)
                }
            }

            HorizontalPager(state, Modifier.weight(1f), beyondViewportPageCount = 1) { i ->
                // Pages dim and slide slightly ahead of the swipe as they leave the centre.
                val offset = ((state.currentPage - i) + state.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).graphicsLayer {
                        alpha = 1f - offset * 0.85f
                        // Pages outside the centre travel a little faster than the pager, so a neighbour never peeks in at rest.
                        translationX = (i - state.currentPage - state.currentPageOffsetFraction) * size.width * 0.2f
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(Space.sm))
                    if (i != 4) Box(Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(vertical = Space.lg), contentAlignment = Alignment.Center) {
                        when (i) {
                            0 -> TogglesIllustration()
                            1 -> TerminalIllustration()
                            2 -> ShortcutsIllustration()
                            3 -> RestoreIllustration()
                            else -> Unit
                        }
                    }
                    Spacer(Modifier.height(if (i == 4) Space.sm else Space.lg))
                    Text(
                        PAGES[i].title, style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm),
                    )
                    Spacer(Modifier.height(Space.md))
                    Text(
                        PAGES[i].body, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.sm),
                    )
                    if (i == 1) {
                        Spacer(Modifier.height(Space.lg))
                        com.gpayreadyplus.CommandBlock(Modifier.padding(horizontal = Space.xs))
                    }
                    if (i == 4) {
                        Spacer(Modifier.height(Space.lg))
                        com.gpayreadyplus.PermissionList(onSecure = { scope.launch { state.animateScrollToPage(1) } })
                    }
                    Spacer(Modifier.height(Space.lg))
                }
            }

            // Progress: the active dot stretches into a pill.
            Row(
                Modifier.fillMaxWidth().padding(vertical = Space.lg),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(PAGES.size) { i ->
                    val sel = i == state.currentPage
                    val w = animatedDp(if (sel) 24.dp else 8.dp, "dot")
                    val c by animateColorAsState(
                        if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        tween(200), label = "dotColor",
                    )
                    Box(Modifier.padding(horizontal = 3.dp).size(w, 8.dp).clip(CircleShape).background(c))
                }
            }

            PrimaryButton(
                text = if (last) "Get started" else "Next",
                onClick = { if (last) onDone() else scope.launch { state.animateScrollToPage(state.currentPage + 1) } },
                modifier = Modifier.padding(bottom = Space.lg),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Illustrations — small live mock-ups built from the same components the real app uses
// ---------------------------------------------------------------------------------------------

@Composable
private fun MockCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.fillMaxWidth().widthIn(max = 360.dp),
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp, shadowElevation = 2.dp,
    ) { content() }
}

/** Three settings rows whose switches turn off one after another, then reset. */
@Composable
private fun TogglesIllustration() {
    val names = listOf("Accessibility", "Developer options", "USB debugging")
    var off by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { delay(900); off = (off + 1) % (names.size + 2) }
    }
    MockCard {
        Column(Modifier.padding(vertical = Space.sm)) {
            names.forEachIndexed { i, n ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Space.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    AppSwitch(checked = i >= off.coerceAtMost(names.size) || off > names.size, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun TerminalIllustration() {
    val blink by rememberInfiniteTransition(label = "cursor").animateFloat(
        0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "blink",
    )
    MockCard {
        Column {
            Row(Modifier.padding(Space.lg), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)) }
            }
            Row(Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.xl), verticalAlignment = Alignment.CenterVertically) {
                Text("$ adb shell pm grant …", style = com.gpayreadyplus.ui.Mono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    Modifier.padding(start = 4.dp).size(8.dp, 16.dp).graphicsLayer { alpha = blink }
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/** A Home-screen icon and a Quick Settings tile that drift gently out of phase. */
@Composable
private fun ShortcutsIllustration() {
    val t = rememberInfiniteTransition(label = "float")
    val a by t.animateFloat(-4f, 4f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(4f, -4f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xl)) {
        Surface(
            Modifier.size(76.dp).offset(y = a.dp), shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primary))
            }
        }
        Surface(
            Modifier.widthIn(max = 280.dp).fillMaxWidth().offset(y = b.dp), shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp,
        ) {
            Row(Modifier.heightIn(min = 64.dp).padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)))
                Spacer(Modifier.size(Space.md))
                Column {
                    Text("Google Pay", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary)
                    Text("Tap to run", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                }
            }
        }
    }
}

/** Alternates between "app open → services off" and "app closed → services back on". */
@Composable
private fun RestoreIllustration() {
    var open by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(1900); open = !open } }
    MockCard {
        AnimatedContent(
            open, label = "restore",
            transitionSpec = {
                (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 }) togetherWith
                    (fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 6 })
            },
        ) { isOpen ->
            Column(Modifier.fillMaxWidth().padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(
                    if (isOpen) "Google Pay is open" else "Google Pay closed",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Your accessibility services", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppSwitch(checked = !isOpen, onCheckedChange = null)
                }
            }
        }
    }
}
