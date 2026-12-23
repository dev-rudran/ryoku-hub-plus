package dev.ryoku.hub.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

/** How far the player has folded: 0 is full, 1 is the mini player. The list drives it. */
@Stable
internal class PlayerCollapse(initial: Float = 0f) {
    var progress by mutableFloatStateOf(initial)
        private set
    val collapsed by derivedStateOf { progress >= 1f }

    /** Pixels each part gives back to the list, so the list keeps pace with the finger. */
    var headerRange = 0
    var playerRange = 0
    private var folding = false
    private val range get() = headerRange + playerRange

    /** Takes a vertical drag and returns the part of it that folded or opened the player. */
    fun drag(dy: Float): Float {
        if (range <= 0) return 0f
        val before = progress
        folding = dy < 0f
        progress = (before - dy / range).coerceIn(0f, 1f)
        return (before - progress) * range
    }

    /** A short pull is enough to finish the move in the direction it was going. */
    val rest get() = if (if (folding) progress > .2f else progress > .8f) 1f else 0f

    suspend fun settle(target: Float, spec: AnimationSpec<Float>) {
        if (progress != target) animate(progress, target, animationSpec = spec) { value, _ -> progress = value }
    }

    fun connection(spec: AnimationSpec<Float>) = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource) =
            if (available.y < 0f) Offset(0f, drag(available.y)) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
            if (available.y > 0f) Offset(0f, drag(available.y)) else Offset.Zero

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle(rest, spec)
            return Velocity.Zero
        }
    }

    companion object {
        val Saver = Saver<PlayerCollapse, Float>({ it.progress.roundToInt().toFloat() }, { PlayerCollapse(it) })
    }
}

/** Folds a line above the player away completely. */
internal fun Modifier.foldAway(fold: PlayerCollapse, report: (Int) -> Unit) = clipToBounds().layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    report(content.height)
    val height = (content.height * (1f - fold.progress)).roundToInt()
    layout(content.width, height) {
        if (height > 0) content.placeWithLayer(0, height - content.height) { alpha = (1f - fold.progress * 1.6f).coerceAtLeast(0f) }
    }
}

/** Fades between both players inside one card while its height follows the list. */
@Composable
internal fun FoldingPlayer(fold: PlayerCollapse, full: @Composable () -> Unit, mini: @Composable () -> Unit) {
    DisposableEffect(fold) { onDispose { fold.playerRange = 0 } }
    Layout({ Box { full() }; Box { mini() } }, Modifier.fillMaxWidth().clipToBounds()) { parts, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val large = parts[0].measure(loose)
        val small = parts[1].measure(loose)
        fold.playerRange = (large.height - small.height).coerceAtLeast(0)
        val height = lerp(large.height, small.height, fold.progress)
        layout(constraints.maxWidth, height) {
            val at = fold.progress
            // A part that isn't placed takes no touches and is skipped by TalkBack.
            if (at < 1f) large.placeWithLayer(0, 0) { alpha = (1f - at * 1.7f).coerceIn(0f, 1f) }
            if (at > .3f) small.placeWithLayer(0, 0) { alpha = ((at - .4f) / .6f).coerceIn(0f, 1f) }
        }
    }
}

@Composable
internal fun MiniPlayer(m: MusicState, now: NowPlaying, controls: Boolean, a: Actions, open: () -> Unit) {
    val image = albumArt(m.media, now.art)
    val accent = musicAccent()
    val dim = colors.outlineVariant
    val played = if (now.durationMs > 0) (now.positionMs / now.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open full player", onClick = open)
        .drawBehind {
            val y = size.height - 1.dp.toPx()
            drawLine(dim, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
            if (played > 0f) drawLine(accent, Offset(0f, y), Offset(size.width * played, y), 2.dp.toPx())
        }.padding(start = 10.dp, top = 9.dp, bottom = 11.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Album(Modifier.size(46.dp), image)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(now.title, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (now.artist.isNotBlank()) Text(now.artist, style = type.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (controls) {
            IconButton({ a.music(MusicEvent.Toggle) }, enabled = m.pending == null) {
                Icon(if (now.playing) icons.Pause else icons.PlayArrow, if (now.playing) "Pause" else "Play", Modifier.size(28.dp))
            }
            IconButton({ a.music(MusicEvent.Next) }, enabled = m.pending == null) {
                Icon(icons.SkipNext, "Next song", Modifier.size(26.dp))
            }
        }
    }
}
