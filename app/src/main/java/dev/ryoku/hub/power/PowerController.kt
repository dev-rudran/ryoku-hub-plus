package dev.ryoku.hub.power

import android.os.SystemClock
import androidx.compose.runtime.*
import dev.ryoku.hub.link.*
import dev.ryoku.hub.ui.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal class PowerController(private val scope: CoroutineScope, private val client: LinkClient) : PowerControl {
    override var state by mutableStateOf(PowerState())
        private set
    private var owner: Peer? = null
    private var watch: Job? = null
    /** When the computer turns off, on this phone's running clock. */
    private var end: Long? = null

    fun update(peer: Peer?, active: Boolean) {
        val next = peer.takeIf { active }
        if (owner == next) return
        watch?.cancel()
        owner = next
        end = null
        state = PowerState()
        if (next != null) follow(next)
    }

    private fun follow(peer: Peer) {
        watch?.cancel()
        watch = scope.launch {
            var tick = 0
            while (isActive) {
                // Count down here and only check now and then, in case it was cancelled on the computer.
                if (tick++ % 20 == 0 && state.message == null) try {
                    take(client.onHelper(peer) { json("power") })
                    state = state.copy(ready = true, error = null)
                } catch (error: LinkException) {
                    ensureActive()
                    state = state.copy(ready = false, error = error.message)
                }
                state = state.copy(left = left())
                delay(1000)
            }
        }
    }

    private fun take(reply: JSONObject) {
        val seconds = reply.optInt("left", -1)
        end = if (seconds < 0) null else SystemClock.elapsedRealtime() + seconds * 1000L
        state = state.copy(left = left())
    }

    private fun left() = end?.let { ((it - SystemClock.elapsedRealtime() + 500) / 1000).toInt() }?.takeIf { it > 0 }

    private fun send(body: JSONObject, done: (Peer) -> String?) {
        val peer = owner ?: return
        if (state.busy) return
        state = state.copy(busy = true, error = null)
        scope.launch {
            try {
                val reply = client.onHelper(peer) { json("power", body) }
                if (owner != peer) return@launch
                take(reply)
                state = state.copy(busy = false, message = done(peer))
            } catch (error: LinkException) {
                if (owner == peer) state = state.copy(busy = false, error = error.message)
                return@launch
            }
            val shown = state.message ?: return@launch
            delay(12_000)
            if (owner == peer && state.message == shown) state = state.copy(message = null)
        }
    }

    override fun run(action: PowerAction) = send(JSONObject().put("action", action.key)) { "${it.name} ${action.doing}" }
    override fun startTimer(minutes: Int) = send(JSONObject().put("action", "timer").put("minutes", minutes)) { null }
    override fun cancelTimer() = send(JSONObject().put("action", "cancel")) { null }
    override fun clockIn(seconds: Int): String =
        LocalTime.now().plusSeconds(seconds.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))
}
