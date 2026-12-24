package dev.ryoku.hub.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

const val SAMPLES = 40

@Composable
internal fun SystemPage(s: HubState, a: Actions) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val system = a.system.state
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header("RyoManager", a::back)
        val load = system.load
        when {
            s.desktop == null -> ConnectionHint(s, a)
            !s.desktop.controls -> Panel { Item(icons.Lock, "Controls paused",
                "On the computer, open Super + K → Phone and turn on Desktop controls.") }
            load == null && system.error != null -> Panel { Item(icons.ErrorOutline, "Can’t read this computer", system.error) }
            load == null -> Row(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator()
            }
            else -> {
                Sections(listOf("Overview", "Processes"), tab) { tab = it }
                if (system.error != null) Text(system.error, style = type.bodyMedium, color = Sun)
                if (tab == 0) Overview(load, system.samples) { tab = 1 }
                else Processes(load, a.system)
            }
        }
    }
    system.survivor?.let { target ->
        AlertDialog(a.system::dismiss, title = { Text("${target.name} is still running") },
            text = { Text("It didn’t close when asked. Force it to stop? Anything unsaved in it will be lost.") },
            shape = form.shape(form.dialog),
            dismissButton = { TextButton(a.system::dismiss) { Text("Leave it") } },
            confirmButton = { KillButton("Force stop") { a.system.end(target, force = true) } })
    }
}

@Composable
internal fun KillButton(label: String, onClick: () -> Unit) =
    Button(onClick, shape = form.action, colors = ButtonDefaults.buttonColors(Danger, Color.White)) { Text(label) }

internal val Danger = Color(0xffc9302c)

@Composable
private fun Overview(load: SystemLoad, samples: List<SystemSample>, all: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val gap = Arrangement.spacedBy(10.dp)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = gap) {
            Gauge("Processor", icons.Memory, share(load.cpu), load.temperature?.let { "${it.toInt()} °C" } ?: "${load.cores.size} threads",
                samples.map { it.cpu }, 100f)
            Gauge("Memory", icons.Storage, share(load.memory), "${size(load.memoryUsed)} / ${size(load.memoryTotal)}",
                samples.map { it.memory }, 100f)
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = gap) {
            val gpu = load.gpu
            if (gpu != null) Gauge("Graphics", icons.DeveloperBoard,
                if (gpu.asleep) "Asleep" else gpu.usage?.let(::share) ?: "—",
                if (gpu.asleep) "Saving power" else listOfNotNull(gpu.name, gpu.temperature?.let { "${it.toInt()} °C" }).joinToString(" · "),
                samples.map { it.gpu }, 100f)
            else Gauge("Storage", icons.Album, rate(load.read + load.write), "Read and write", emptyList(), 1f)
            val peak = samples.maxOfOrNull { it.network } ?: 0f
            Gauge("Network", icons.Lan, rate(load.down + load.up), "↓ ${rate(load.down)}  ↑ ${rate(load.up)}",
                samples.map { it.network }, peak.coerceAtLeast(20_000f))
        }
        Section("Threads")
        Panel { Cores(load.cores) }
        Section("Highest CPU usage")
        Panel {
            for (group in load.groups.take(5)) Row(Modifier.fillMaxWidth().clickable(onClick = all)
                .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(group.name, Modifier.weight(1f), style = type.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(size(group.memory), style = type.bodyMedium, color = colors.onSurfaceVariant)
                Bar(group.cpu / 100f, Modifier.width(48.dp))
                Text(share(group.cpu), Modifier.width(46.dp), style = type.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        Section(load.host)
        Panel(Modifier) {
            Column(Modifier.padding(vertical = 8.dp)) {
                Fact("System", load.os)
                Fact("Kernel", load.kernel)
                Fact("Processor", load.processor)
                Fact("Uptime", uptime(load.uptime))
                Fact("Processes", "${load.count} · ${load.threads} threads")
                if (load.swapTotal > 0) Fact("Swap", "${size(load.swapUsed)} / ${size(load.swapTotal)}")
                Fact("Storage", "${rate(load.read)} read · ${rate(load.write)} write")
                load.gpu?.takeIf { !it.asleep && it.total > 0 }?.let { Fact("Graphics memory", "${size(it.used)} / ${size(it.total)}") }
                if (load.battery >= 0) Fact("Battery", "${load.battery}%")
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, style = type.bodyMedium, color = colors.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = type.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun RowScope.Gauge(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, reading: String,
                           detail: String, values: List<Float>, ceiling: Float) {
    Panel(Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(icon, null, Modifier.size(16.dp), tint = colors.primary)
                Text(label, style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
            }
            Text(reading, style = type.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Trace(values, ceiling)
            Text(detail, style = type.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Trace(values: List<Float>, ceiling: Float) {
    val line = colors.primary
    val grid = colors.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        for (i in 0..2) drawLine(grid.copy(.5f), Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1f)
        if (values.size < 2) return@Canvas
        // The newest reading sits at the right edge and older ones move left.
        val step = size.width / (SAMPLES - 1)
        val first = size.width - step * (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, value ->
            val y = size.height * (1f - (value / ceiling).coerceIn(0f, 1f))
            if (i == 0) path.moveTo(first, y) else path.lineTo(first + step * i, y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(first, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(line.copy(.34f), line.copy(.04f))))
        drawPath(path, line, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
private fun Cores(values: List<Float>) {
    val tint = colors.primary
    val rest = colors.surfaceVariant
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { contentDescription = "Load on ${values.size} threads" },
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (value in values) {
            val level by animateFloatAsState((value / 100f).coerceIn(0f, 1f), tween(form.duration, easing = form.curve))
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(form.shape(3))) {
                drawRect(rest)
                drawRect(tint, Offset(0f, size.height * (1f - level)), Size(size.width, size.height * level))
            }
        }
    }
}

@Composable
internal fun Bar(value: Float, modifier: Modifier) {
    val tint = colors.primary
    val rest = colors.outlineVariant
    val level by animateFloatAsState(value.coerceIn(0f, 1f), tween(form.duration, easing = form.curve))
    Canvas(modifier.height(3.dp)) {
        drawRect(rest)
        drawRect(tint, size = Size(size.width * level, size.height))
    }
}
