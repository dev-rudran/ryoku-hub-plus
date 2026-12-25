package dev.ryoku.hub.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

@Composable
internal fun PowerPage(s: HubState, a: Actions) {
    val power = a.power.state
    ScrollPage {
        Header("Power", a::back)
        // A computer that was just turned off drops its connection. Say what happened, not that it's missing.
        if (power.message != null) Text(power.message, Modifier.fillMaxWidth().padding(vertical = 4.dp),
            style = type.titleMedium, textAlign = TextAlign.Center)
        if (s.desktop == null) {
            if (power.message == null) ConnectionHint(s, a)
            return@ScrollPage
        }
        if (!s.desktop.controls) {
            Panel { Item(icons.Lock, "Controls paused", "On the computer, open Super + K → Phone. Enable Desktop controls and, " +
                "if needed, Allow controls while locked for this phone.") }
            return@ScrollPage
        }
        if (power.error != null) Panel { Item(icons.ErrorOutline, "Something’s in the way", power.error) }
        val enabled = !power.busy && power.message == null
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (action in PowerAction.entries) HoldButton(action.label, when (action) {
                PowerAction.Sleep -> icons.Bedtime
                PowerAction.Restart -> icons.RestartAlt
                PowerAction.Shutdown -> icons.PowerSettingsNew
            }, Modifier.weight(1f), action == PowerAction.Shutdown, enabled, tall = true) { a.power.run(action) }
        }
        ShutdownTimer(power, enabled, a.power)
    }
}

@Composable
private fun ShutdownTimer(state: PowerState, enabled: Boolean, power: PowerControl) {
    val dial = remember { TimerDial() }
    var minutes by remember { mutableIntStateOf(dial.minutes) }
    var open by remember { mutableStateOf(false) }
    val left = state.left
    LaunchedEffect(left != null) { if (left != null) open = true }
    Panel(Modifier.padding(top = 2.dp)) {
        Item(icons.Timer, "Shutdown timer", if (left != null) "Turns off in ${countdown(left)}" else "Turn the computer off later",
            { open = !open }) {
            Icon(if (open) icons.ExpandLess else icons.ExpandMore, if (open) "Collapse" else "Expand", tint = colors.onSurfaceVariant)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(form.duration, easing = form.curve)) + fadeIn(),
            exit = shrinkVertically(tween(form.duration, easing = form.curve)) + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                TimerKnob(minutes, left, power.clockIn(left ?: (minutes * 60)),
                    { dial.turn(it); minutes = dial.minutes }, { dial.set(it); minutes = dial.minutes })
                if (left != null) HoldButton("Hold to cancel", icons.Close, Modifier.fillMaxWidth(), danger = true, enabled = enabled) {
                    power.cancelTimer()
                } else HoldButton("Hold to start", icons.Timer, Modifier.fillMaxWidth(), enabled = enabled && state.ready) {
                    power.startTimer(minutes)
                }
            }
        }
    }
}
