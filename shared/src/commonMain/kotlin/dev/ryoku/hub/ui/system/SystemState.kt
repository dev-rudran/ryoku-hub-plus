package dev.ryoku.hub.ui

enum class SystemKind(val label: String) { Apps("Apps"), Background("Background"), System("System") }

data class SystemProcess(
    val pid: Int, val start: Long, val name: String, val cpu: Float, val memory: Long,
    /** Why this can't be ended from the phone, or empty. */
    val guard: String
)

data class SystemGroup(
    val key: String, val name: String, val kind: SystemKind, val cpu: Float, val memory: Long,
    val count: Int, val guard: String, val members: List<SystemProcess>
)

data class SystemGpu(val name: String, val asleep: Boolean, val usage: Float?, val temperature: Float?,
                     val used: Long, val total: Long)

data class SystemLoad(
    val host: String, val os: String, val kernel: String, val processor: String,
    val cpu: Float, val cores: List<Float>, val temperature: Float?,
    val memoryUsed: Long, val memoryTotal: Long, val swapUsed: Long, val swapTotal: Long,
    val down: Long, val up: Long, val read: Long, val write: Long,
    val gpu: SystemGpu?, val battery: Int, val uptime: Long, val threads: Int, val count: Int,
    val groups: List<SystemGroup>
) {
    val memory get() = if (memoryTotal > 0) 100f * memoryUsed / memoryTotal else 0f
}

data class SystemSample(val cpu: Float, val memory: Float, val gpu: Float, val network: Float)

/** Exactly the processes that were on screen, so a recycled PID is never hit. */
data class EndTarget(val name: String, val processes: List<Pair<Int, Long>>)

data class SystemState(
    val load: SystemLoad? = null, val samples: List<SystemSample> = emptyList(), val error: String? = null,
    val ending: EndTarget? = null, val survivor: EndTarget? = null, val message: String? = null
)

interface SystemMonitor {
    val state: SystemState
    fun end(target: EndTarget, force: Boolean = false)
    fun dismiss()
}

internal enum class SystemSort(val label: String) { Cpu("CPU"), Memory("Memory") }

internal fun SystemGroup.target() = EndTarget(name, members.map { it.pid to it.start })
internal fun SystemProcess.target() = EndTarget(name, listOf(pid to start))

internal fun List<SystemGroup>.matching(query: String): List<SystemGroup> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return this
    return mapNotNull { group ->
        if (group.name.contains(wanted, true)) group
        else group.members.filter { it.name.contains(wanted, true) || it.pid.toString() == wanted }
            .takeIf { it.isNotEmpty() }?.let { group.copy(members = it) }
    }
}

/** While [held] is set, rows keep those places so nothing slides under a finger. New rows go last. */
internal fun List<SystemGroup>.arranged(sort: SystemSort, held: List<String>?): List<SystemGroup> {
    val sorted = when (sort) {
        SystemSort.Cpu -> sortedWith(compareByDescending<SystemGroup> { it.cpu }.thenByDescending { it.memory })
        SystemSort.Memory -> sortedByDescending { it.memory }
    }
    if (held == null) return sorted
    val place = held.withIndex().associate { it.value to it.index }
    return sorted.sortedBy { place[it.key] ?: Int.MAX_VALUE }
}

internal fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> tenths(bytes / (1L shl 30).toFloat()) + " GB"
    bytes >= 1L shl 20 -> "${bytes shr 20} MB"
    else -> "${bytes shr 10} KB"
}

internal fun rate(bytes: Long) = size(bytes) + "/s"
internal fun share(value: Float) = if (value < 10f) tenths(value) + "%" else "${value.toInt()}%"

private fun tenths(value: Float): String {
    val scaled = kotlin.math.round(value * 10).toInt()
    return "${scaled / 10}.${scaled % 10}"
}

internal fun uptime(seconds: Long): String {
    val days = seconds / 86400
    val hours = seconds / 3600 % 24
    val minutes = seconds / 60 % 60
    return when { days > 0 -> "${days}d ${hours}h"; hours > 0 -> "${hours}h ${minutes}m"; else -> "${minutes}m" }
}
