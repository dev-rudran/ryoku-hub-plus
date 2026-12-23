package dev.ryoku.hub.ryotunes.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import dev.ryoku.hub.library.DesktopMedia
import dev.ryoku.hub.library.nowPlaying
import dev.ryoku.hub.link.LinkClient
import dev.ryoku.hub.link.LinkException
import kotlinx.coroutines.*
import org.json.JSONObject

/** A remote for RyoTunes on the paired computer. It asks the computer only when something prompts it. */
class RyoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = run(context, null)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        run(context, null)

    override fun onReceive(context: Context, intent: Intent) {
        val action = WidgetAction.entries.firstOrNull { it.action == intent.action }
        if (action != null) run(context, action) else super.onReceive(context, intent)
    }

    private fun run(context: Context, action: WidgetAction?) {
        val pending = goAsync()
        request(context, action).invokeOnCompletion { pending?.finish() }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, error -> Log.w("RyoTunes", "Widget refresh failed (${error.javaClass.simpleName})") })
        private var latest = WidgetState()
        private var cover: Pair<String, Bitmap?>? = null
        private var job: Job? = null

        internal fun refresh(context: Context) { request(context, null) }

        private fun request(context: Context, action: WidgetAction?): Job {
            val app = context.applicationContext
            // A tap always goes through; a plain refresh may be replaced by a newer one.
            if (action == null) job?.cancel()
            return scope.launch {
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, RyoWidget::class.java))
                if (ids.isEmpty()) return@launch
                withTimeoutOrNull(9_000) { update(app, manager, ids, action) }
            }.also { if (action == null) job = it }
        }

        private suspend fun update(app: Context, manager: AppWidgetManager, ids: IntArray, action: WidgetAction?) {
            val client = LinkClient(app)
            val peers = try { client.peers() } catch (_: LinkException) { emptyList() }
            val chosen = app.getSharedPreferences("hub", 0).getString("selected", null)
            val peer = peers.firstOrNull { it.id == chosen } ?: peers.firstOrNull()
            if (peer == null) {
                latest = WidgetState()
                return publish(app, manager, ids, null)
            }
            val state = try {
                if (action != null) {
                    client.onDesktop(peer) { json("music/control", JSONObject().put("action", action.control)) }
                    delay(700)
                }
                client.onDesktop(peer) { json("music/now") }.nowPlaying().widgetState(peer.name)
            } catch (_: LinkException) {
                latest.copy(computer = peer.name, playing = false, offline = true)
            }
            latest = state
            publish(app, manager, ids, cover?.takeIf { it.first == state.art }?.second)
            if (state.art.isEmpty() || state.offline || cover?.first == state.art) return
            val image = DesktopMedia(client, peer).artwork(state.art)?.asAndroidBitmap()
            cover = state.art to image
            if (image != null && latest == state) publish(app, manager, ids, image)
        }

        private fun publish(app: Context, manager: AppWidgetManager, ids: IntArray, art: Bitmap?) {
            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val category = options.getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY)
                val state = latest.forHost(category and AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD != 0)
                manager.updateAppWidget(id, widgetViews(app, options, state, art.takeIf { state.title.isNotEmpty() }))
            }
        }
    }
}
