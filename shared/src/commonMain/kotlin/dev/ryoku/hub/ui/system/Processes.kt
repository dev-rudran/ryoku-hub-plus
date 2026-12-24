package dev.ryoku.hub.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.Processes(load: SystemLoad, system: SystemMonitor) {
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(SystemSort.Cpu) }
    var closed by remember { mutableStateOf(setOf(SystemKind.System)) }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var swiped by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<EndTarget?>(null) }
    var sliding by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val dragging by list.interactionSource.collectIsDraggedAsState()

    // Rows sort again with every reading. Hold their places while one of them is being handled.
    val holding = swiped != null || sliding || asking != null || dragging || list.isScrollInProgress || system.state.ending != null
    val order = remember { mutableStateOf<List<String>>(emptyList()) }
    val groups = remember(load, query, sort, holding) {
        load.groups.matching(query).arranged(sort, order.value.takeIf { holding && it.isNotEmpty() })
            .also { order.value = it.map(SystemGroup::key) }
    }
    val searching = query.isNotBlank()

    OutlinedTextField(query, { query = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, shape = form.action,
        placeholder = { Text("Search ${load.count} processes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icons.Search, null) },
        trailingIcon = if (query.isEmpty()) null else ({ IconButton({ query = "" }) { Icon(icons.Close, "Clear search") } }))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (choice in SystemSort.entries) FilterChip(sort == choice, { sort = choice; swiped = null },
            { Text(choice.label) }, shape = form.action)
        Text(system.state.message ?: "Swipe left to kill", Modifier.weight(1f), style = type.bodySmall,
            color = colors.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (groups.isEmpty()) item("empty") {
            Text("No matching process", Modifier.fillMaxWidth().padding(vertical = 32.dp), textAlign = TextAlign.Center,
                color = colors.onSurfaceVariant)
        }
        for (kind in SystemKind.entries) {
            val section = groups.filter { it.kind == kind }
            if (section.isEmpty()) continue
            val open = searching || kind !in closed
            item("kind/$kind") {
                Row(Modifier.fillMaxWidth().clip(form.panel).clickable(enabled = !searching, role = Role.Button) {
                    closed = if (kind in closed) closed - kind else closed + kind
                }.padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${kind.label.uppercase()} · ${section.size}", Modifier.weight(1f).semantics { heading() },
                        style = type.labelSmall, color = colors.onSurfaceVariant)
                    if (!searching) Icon(if (open) icons.ExpandLess else icons.ExpandMore, if (open) "Collapse" else "Expand",
                        Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
            }
            if (!open) continue
            for (group in section) {
                val unfolded = group.key in expanded
                val whole = group.count == group.members.size
                item(group.key) {
                    SwipeToKill(group.name, group.guard.isEmpty() && group.members.isNotEmpty(), swiped == group.key,
                        { swiped = if (it) group.key else null }, { sliding = it }, { asking = group.target() }) {
                        ProcessRow(group.name, when {
                            group.guard.isNotEmpty() && unfolded -> group.guard
                            !whole && group.members.isNotEmpty() -> "${group.members.size} of ${group.count} processes match"
                            group.count == 1 -> "PID ${group.members.firstOrNull()?.pid ?: "—"}"
                            else -> "${group.count} processes"
                        }, group.cpu, group.memory, load.memoryTotal, group.guard.isNotEmpty(), false) {
                            if (swiped != null) swiped = null
                            else expanded = if (unfolded) expanded - group.key else expanded + group.key
                        }
                    }
                }
                if (unfolded && (group.count > 1 || !whole)) items(group.members, { "${it.pid}/${it.start}" }) { process ->
                    val key = "${process.pid}/${process.start}"
                    SwipeToKill(process.name, process.guard.isEmpty(), swiped == key, { swiped = if (it) key else null },
                        { sliding = it }, { asking = process.target() }) {
                        ProcessRow(process.name, "PID ${process.pid}", process.cpu, process.memory, load.memoryTotal,
                            process.guard.isNotEmpty(), true) { swiped = null }
                    }
                }
            }
        }
    }
    asking?.let { target ->
        AlertDialog({ asking = null }, title = { Text("Kill ${target.name}?") },
            text = { Text(if (target.processes.size > 1) "All ${target.processes.size} of its processes will close. Unsaved work may be lost."
                else "Unsaved work in it may be lost.") },
            shape = form.shape(form.dialog),
            dismissButton = { TextButton({ asking = null; swiped = null }) { Text("Cancel") } },
            confirmButton = { KillButton("Kill") { system.end(target); asking = null; swiped = null } })
    }
}

@Composable
private fun ProcessRow(name: String, detail: String, cpu: Float, memory: Long, memoryTotal: Long, guarded: Boolean,
                       nested: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick)
        .padding(start = if (nested) 28.dp else 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, Modifier.weight(1f, fill = false), style = if (nested) type.bodyMedium else type.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (guarded) Icon(icons.Lock, "Protected", Modifier.size(13.dp), tint = colors.onSurfaceVariant)
            }
            Text(detail, style = type.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Reading(share(cpu), cpu / 100f, 50.dp)
        Reading(size(memory), if (memoryTotal > 0) memory / memoryTotal.toFloat() else 0f, 64.dp)
    }
}

@Composable
private fun Reading(text: String, level: Float, width: Dp) {
    Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(text, Modifier.fillMaxWidth(), style = type.labelMedium, textAlign = TextAlign.End, maxLines = 1)
        Bar(level, Modifier.fillMaxWidth())
    }
}

/** Swiping only uncovers the button, like in a mail list. Nothing ends until it is tapped and confirmed. */
@Composable
private fun SwipeToKill(name: String, enabled: Boolean, open: Boolean, setOpen: (Boolean) -> Unit,
                        slide: (Boolean) -> Unit, kill: () -> Unit,
                        content: @Composable () -> Unit) {
    val width = 84.dp
    val reach = with(LocalDensity.current) { width.toPx() }
    val fling = with(LocalDensity.current) { 420.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val spec = tween<Float>(form.duration, easing = form.curve)
    val shown by remember { derivedStateOf { offset.value < -1f } }
    LaunchedEffect(open, enabled) { offset.animateTo(if (open && enabled) -reach else 0f, spec) }
    Box(Modifier.fillMaxWidth().clip(form.panel)
        .semantics { if (enabled) customActions = listOf(CustomAccessibilityAction("Kill $name") { kill(); true }) }) {
        if (shown) Box(Modifier.matchParentSize().background(Danger), contentAlignment = Alignment.CenterEnd) {
            Column(Modifier.width(width).fillMaxHeight().clickable(role = Role.Button, onClick = kill),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icons.Close, null, Modifier.size(20.dp), tint = Color.White)
                Text("Kill", style = type.labelMedium, color = Color.White)
            }
        }
        Box(Modifier.layout { measurable, constraints ->
            // Give up room at the end rather than slide away, so the name stays readable.
            val room = (constraints.maxWidth + offset.value.roundToInt()).coerceAtLeast(0)
            val row = measurable.measure(constraints.copy(minWidth = room, maxWidth = room))
            layout(constraints.maxWidth, row.height) { row.place(0, 0) }
        }.background(colors.surface)
            .draggable(rememberDraggableState { delta ->
                scope.launch { offset.snapTo((offset.value + delta).coerceIn(-reach * 1.2f, 0f)) }
            }, Orientation.Horizontal, enabled, onDragStarted = { slide(true) }, onDragStopped = { speed ->
                val reveal = if (speed < -fling) true else if (speed > fling) false else offset.value < -reach / 2
                if (reveal && !open) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                setOpen(reveal)
                slide(false)
                scope.launch { offset.animateTo(if (reveal) -reach else 0f, spec) }
            })) { content() }
    }
}
