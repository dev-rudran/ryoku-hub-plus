package dev.ryoku.hub.ui

import androidx.compose.animation.core.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.delay

private var hinted = false

/** Reads upwards along the edge, shows once each time the app starts, then fades away. */
@Composable
internal fun EdgeHint(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(!hinted) }
    if (!show) return
    val level = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(700)
        level.animateTo(.6f, tween(500))
        delay(3500)
        level.animateTo(0f, tween(900))
        hinted = true
        show = false
    }
    Text(text, modifier.graphicsLayer { alpha = level.value }.clearAndSetSemantics {}.layout { measurable, _ ->
        val line = measurable.measure(Constraints())
        layout(line.height, line.width) {
            line.placeWithLayer((line.height - line.width) / 2, (line.width - line.height) / 2) { rotationZ = -90f }
        }
    }, style = style, color = Ivory, maxLines = 1, softWrap = false)
}
