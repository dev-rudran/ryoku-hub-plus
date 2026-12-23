package dev.ryoku.hub.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

data class WallpaperItem(val id: String, val name: String, val live: Boolean)

data class WallpaperShelf(
    val items: List<WallpaperItem> = emptyList(), val current: String = "",
    val applying: String? = null, val syncing: Boolean = false, val error: String? = null
)

interface Wallpapers {
    val shelf: WallpaperShelf
    fun open()
    fun choose(item: WallpaperItem)
    suspend fun thumbnail(item: WallpaperItem): ImageBitmap?
}

@Composable
internal fun WallpaperDock(visible: Boolean, walls: Wallpapers, modifier: Modifier = Modifier) {
    val duration = form.duration
    val curve = form.curve
    AnimatedVisibility(visible, modifier,
        enter = slideInVertically(tween(duration, easing = curve)) { it } + expandVertically(tween(duration, easing = curve)) + fadeIn(),
        exit = slideOutVertically(tween(duration, easing = curve)) { it } + shrinkVertically(tween(duration, easing = curve)) + fadeOut()) {
        LaunchedEffect(Unit) { walls.open() }
        val shelf = walls.shelf
        val grid = rememberLazyGridState()
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(shelf.items, shelf.current) {
            val at = shelf.items.indexOfFirst { it.id == shelf.current }
            if (!placed && at >= 0) {
                grid.scrollToItem((at - 2).coerceAtLeast(0))
                placed = true
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 10.dp), shape = form.shape(form.dialog),
            color = Ink.copy(.78f), contentColor = Ivory, border = BorderStroke(1.dp, Ivory.copy(.12f))) {
            Column(Modifier.padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 24.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallpapers", Modifier.weight(1f).semantics { heading() }, style = type.titleMedium)
                    if (shelf.syncing) CircularProgressIndicator(Modifier.size(16.dp), color = Ivory, strokeWidth = 2.dp)
                    else if (shelf.items.isNotEmpty()) Text("${shelf.items.size}", style = type.labelMedium, color = Ivory.copy(.7f))
                }
                shelf.error?.let {
                    Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = type.bodyMedium, color = Sun)
                }
                if (shelf.items.isNotEmpty()) LazyHorizontalGrid(GridCells.Fixed(2), Modifier.fillMaxWidth().padding(top = 10.dp).height(176.dp),
                    grid, contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shelf.items, key = { it.id }) { item ->
                        WallpaperTile(item, item.id == shelf.current, item.id == shelf.applying, shelf.applying == null, walls)
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperTile(item: WallpaperItem, current: Boolean, applying: Boolean, enabled: Boolean, walls: Wallpapers) {
    val image by produceState<ImageBitmap?>(null, item.id) { value = walls.thumbnail(item) }
    val edge by animateColorAsState(if (current) colors.primary else Color.Transparent, tween(form.press))
    Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(form.panel).background(Ivory.copy(.08f))
        .border(3.dp, edge, form.panel)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Set as wallpaper") { walls.choose(item) }
        .semantics {
            selected = current
            contentDescription = item.name + if (item.live) ", live wallpaper" else ""
        }) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (item.live) Row(Modifier.align(Alignment.TopStart).padding(6.dp).background(Ink.copy(.78f), form.action)
            .padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icons.PlayArrow, null, Modifier.size(12.dp), tint = Ivory)
            Text("Live", style = type.labelSmall, color = Ivory, maxLines = 1, overflow = TextOverflow.Clip)
        }
        if (applying) Box(Modifier.matchParentSize().background(Ink.copy(.5f)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp), color = Ivory, strokeWidth = 2.dp)
        }
    }
}
