package dev.ryoku.hub.system

import androidx.compose.runtime.*
import dev.ryoku.hub.link.*
import dev.ryoku.hub.ui.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal class SystemController(private val scope: CoroutineScope, private val client: LinkClient) : SystemMonitor {
    override var state by mutableStateOf(SystemState())
        private set
    private var owner: Peer? = null
    private var watch: Job? = null

    /** Reads only while the page is on screen. The computer measures nothing otherwise. */
    fun update(peer: Peer?, active: Boolean) {
        val next = peer.takeIf { active }
        if (owner == next) return
        watch?.cancel()
        owner = next
        state = SystemState()
        if (next != null) follow(next)
    }

    private fun follow(peer: Peer) {
        watch?.cancel()
        watch = scope.launch {
            while (isActive) {
                try {
                    val load = client.onHelper(peer) { json("system") }.systemLoad()
                    ensureActive()
                    state = state.copy(load = load, error = null, samples = (state.samples + load.sample()).takeLast(SAMPLES))
                } catch (error: LinkException) {
                    ensureActive()
                    state = state.copy(error = error.message)
                } catch (_: org.json.JSONException) {
                    state = state.copy(error = "Update the Hub+ helper on this computer.")
                }
                delay(if (state.error == null) 1500 else 4000)
            }
        }
    }

    override fun end(target: EndTarget, force: Boolean) {
        val peer = owner ?: return
        if (state.ending != null) return
        state = state.copy(ending = target, survivor = null, message = "Closing ${target.name}…")
        scope.launch {
            val result = try {
                val left = client.onHelper(peer) { json("system/end", target.request(force)) }.getJSONArray("left")
                if (owner != peer) return@launch
                val rest = List(left.length()) { left.getJSONArray(it).let { row -> row.getInt(0) to row.getLong(1) } }
                when {
                    rest.isEmpty() -> state.copy(message = "${target.name} closed")
                    force -> state.copy(message = "${target.name} couldn’t be stopped")
                    else -> state.copy(message = null, survivor = target.copy(processes = rest))
                }
            } catch (error: LinkException) {
                state.copy(message = error.message)
            }
            if (owner != peer) return@launch
            state = result.copy(ending = null)
            follow(peer)
            val shown = state.message ?: return@launch
            delay(4000)
            if (state.message == shown) state = state.copy(message = null)
        }
    }

    override fun dismiss() { state = state.copy(survivor = null) }
}

internal fun EndTarget.request(force: Boolean): JSONObject = JSONObject().put("force", force)
    .put("processes", JSONArray().also { rows -> processes.forEach { (pid, start) -> rows.put(JSONArray().put(pid).put(start)) } })

private fun SystemLoad.sample() = SystemSample(cpu, memory, gpu?.usage ?: 0f, (down + up).toFloat())

private fun JSONObject.decimal(name: String) = if (isNull(name)) null else getDouble(name).toFloat()

internal fun JSONObject.systemLoad(): SystemLoad {
    val memory = getJSONObject("memory")
    val network = getJSONObject("network")
    val disk = getJSONObject("disk")
    val cores = getJSONArray("cores")
    val rows = getJSONArray("groups")
    return SystemLoad(
        getString("host"), getString("os"), getString("kernel"), getString("processor"),
        getDouble("cpu").toFloat(), List(cores.length()) { cores.getDouble(it).toFloat() }, decimal("temperature"),
        memory.getLong("used"), memory.getLong("total"), memory.getLong("swapUsed"), memory.getLong("swapTotal"),
        network.getLong("down"), network.getLong("up"), disk.getLong("read"), disk.getLong("write"),
        optJSONObject("gpu")?.let {
            SystemGpu(it.getString("name"), it.optBoolean("asleep"), it.decimal("usage"), it.decimal("temperature"),
                it.optLong("used"), it.optLong("total"))
        },
        optInt("battery", -1), getLong("uptime"), getInt("threads"), getInt("count"),
        List(rows.length()) { rows.getJSONObject(it).group() })
}

private fun JSONObject.group(): SystemGroup {
    val rows = getJSONArray("members")
    return SystemGroup(getString("key"), getString("name"), when (getString("kind")) {
        "apps" -> SystemKind.Apps
        "system" -> SystemKind.System
        else -> SystemKind.Background
    }, getDouble("cpu").toFloat(), getLong("memory"), getInt("count"), getString("guard"), List(rows.length()) {
        val row = rows.getJSONObject(it)
        SystemProcess(row.getInt("pid"), row.getLong("start"), row.getString("name"), row.getDouble("cpu").toFloat(),
            row.getLong("memory"), row.getString("guard"))
    })
}
