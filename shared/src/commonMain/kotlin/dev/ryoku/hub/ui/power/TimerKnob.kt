package dev.ryoku.hub.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

/** Like the knob on a microwave: turn it to set the time, then watch it wind back. */
@Composable
internal fun TimerKnob(minutes: Int, left: Int?, clock: String, onTurn: (Float) -> Unit, onSet: (Int) -> Unit,
                       modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val running = left != null
    val turn by rememberUpdatedState(onTurn)
    var known by remember { mutableIntStateOf(minutes) }
    LaunchedEffect(minutes) {
        if (minutes != known && !running) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        known = minutes
    }
    val shown = if (left != null) left / 60f else minutes.toFloat()
    val pointer by animateFloatAsState(shown * 6f, if (running) tween(form.duration) else snap())
    val accent = if (running) Sun else colors.primary
    val face = colors.surfaceContainerHigh
    val rim = colors.outlineVariant
    val quiet = colors.onSurfaceVariant
    Box(modifier.size(236.dp).semantics(mergeDescendants = true) {
        contentDescription = "Shutdown timer"
        if (!running) {
            progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), 1f..LONGEST_TIMER.toFloat())
            setProgress { onSet(it.toInt()); true }
        }
    }.then(if (running) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val finger = awaitFirstDown()
            // The page must not scroll while the knob is being turned.
            finger.consume()
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == finger.id } ?: break
                if (!change.pressed) break
                val from = change.previousPosition - Offset(size.width / 2f, size.height / 2f)
                val to = change.position - Offset(size.width / 2f, size.height / 2f)
                // Close to the middle a tiny move is a huge angle.
                if (from.getDistance() > 20.dp.toPx() && to.getDistance() > 20.dp.toPx()) turn(turned(from.x, from.y, to.x, to.y))
                change.consume()
            }
        }
    }), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val outer = size.minDimension / 2f
            // Minute marks around the knob, lit up to the chosen time. Past an hour they all stay lit.
            val lit = if (shown >= 60f) 60f else shown
            for (mark in 0 until 60) rotate(mark * 6f) {
                val major = mark % 5 == 0
                val on = mark <= lit
                drawLine(if (on) accent else rim, Offset(center.x, center.y - outer + 2.dp.toPx()),
                    Offset(center.x, center.y - outer + (if (major) 14 else 9).dp.toPx()),
                    (if (major) 3 else 2).dp.toPx(), StrokeCap.Round)
            }
            val knob = outer - 24.dp.toPx()
            drawCircle(face, knob)
            drawCircle(rim, knob, style = Stroke(1.5.dp.toPx()))
            rotate(pointer) {
                drawLine(accent, Offset(center.x, center.y - knob + 7.dp.toPx()), Offset(center.x, center.y - knob + 27.dp.toPx()),
                    6.dp.toPx(), StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (left != null) countdown(left) else duration(minutes), style = type.headlineSmall, maxLines = 1)
            Text("Off at $clock", style = type.bodySmall, color = quiet, textAlign = TextAlign.Center)
        }
    }
}
