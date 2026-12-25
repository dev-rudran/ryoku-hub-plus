package dev.ryoku.hub.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

private const val HOLD = 1200

/** Fills while held and acts only once full. Letting go or sliding away drains it. */
@Composable
internal fun HoldButton(label: String, icon: ImageVector, modifier: Modifier = Modifier, danger: Boolean = false,
                        enabled: Boolean = true, tall: Boolean = false, action: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val act by rememberUpdatedState(action)
    var held by remember { mutableStateOf(false) }
    val level = remember { Animatable(0f) }
    val calm = form.duration
    LaunchedEffect(held) {
        if (held) level.animateTo(1f, tween(((1f - level.value) * HOLD).toInt().coerceAtLeast(1), easing = LinearEasing))
        else level.animateTo(0f, tween(calm))
    }
    val fill = if (danger) Danger else colors.primary
    val base = colors.surfaceContainerHigh
    val shape = if (tall) form.panel else form.action
    val covered = level.value > .55f
    val ink = if (covered) (if (danger) Color.White else colors.onPrimary) else if (danger) Sun else colors.onSurface
    val gesture = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            held = true
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            try {
                val done = try {
                    withTimeout(HOLD.toLong()) { waitForUpOrCancellation() }
                    false
                } catch (_: PointerEventTimeoutCancellationException) { true }
                if (done) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    act()
                }
            } finally { held = false }
        }
    }
    Box(modifier.alpha(if (enabled) 1f else .5f).clip(shape).background(base)
        .border(1.dp, if (danger) Danger.copy(.7f) else colors.outlineVariant, shape)
        .then(gesture)
        .drawBehind {
            if (tall) drawRect(fill, Offset(0f, size.height * (1f - level.value)), Size(size.width, size.height * level.value))
            else drawRect(fill, size = Size(size.width * level.value, size.height))
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (!enabled) disabled() else onLongClick("Hold: $label") { act(); true }
        }, contentAlignment = Alignment.Center) {
        if (tall) Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(30.dp), tint = ink)
            Text(label, style = type.titleMedium, color = ink, textAlign = TextAlign.Center, maxLines = 1)
            Text("Hold", style = type.bodySmall, color = ink.copy(.75f))
        } else Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = ink)
            Text(label, Modifier.padding(start = 10.dp), style = type.titleMedium, color = ink)
        }
    }
}
