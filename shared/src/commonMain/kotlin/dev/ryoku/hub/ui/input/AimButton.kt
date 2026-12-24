package dev.ryoku.hub.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

/** Moves the pointer by turning the phone, only while a finger rests here. */
@Composable
internal fun AimButton(aim: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val point by rememberUpdatedState(aim)
    var held by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (held) colors.primary else colors.primaryContainer, tween(form.press))
    val ink by animateColorAsState(if (held) colors.onPrimary else colors.onPrimaryContainer, tween(form.press))
    DisposableEffect(Unit) { onDispose { point(false) } }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(form.action).background(fill)
        .semantics(mergeDescendants = true) {
            role = Role.Button
            stateDescription = if (held) "Aiming" else "Hold, then turn or tilt the phone to move the pointer"
        }.pointerInput(Unit) {
            awaitEachGesture {
                val finger = awaitFirstDown()
                finger.consume()
                held = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                point(true)
                try {
                    // Sliding off the button keeps it held, since the hand is moving anyway.
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.id == finger.id && it.pressed })
                } finally {
                    held = false
                    point(false)
                }
            }
        }.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icons.ScreenRotation, null, Modifier.size(22.dp), tint = ink)
        Text(if (held) "Turn or tilt to point" else "Hold to use gyroscope", Modifier.padding(start = 10.dp),
            style = type.titleMedium, color = ink)
    }
}
