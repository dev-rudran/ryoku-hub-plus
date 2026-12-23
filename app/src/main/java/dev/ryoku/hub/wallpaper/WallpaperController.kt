package dev.ryoku.hub.wallpaper

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.ryoku.hub.link.*
import dev.ryoku.hub.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal class WallpaperController(
    private val app: Context, private val scope: CoroutineScope, private val client: LinkClient,
    private val peer: () -> Peer?, private val applied: () -> Unit
) : Wallpapers {
    override var shelf by mutableStateOf(WallpaperShelf())
        private set
    private var owner: String? = null
    private var sync: Job? = null
    private var ready by mutableIntStateOf(0)
    private val decoded = LruCache<String, ImageBitmap>(96)

    private fun cache(id: String) = WallpaperCache(File(app.noBackupFilesDir, "wallpapers/$id"))

    override fun open() {
        val target = peer() ?: return
        if (owner != target.id) {
            sync?.cancel()
            owner = target.id
            shelf = WallpaperShelf()
        }
        if (sync?.isActive == true) return
        sync = scope.launch {
            val store = cache(target.id)
            shelf = shelf.copy(syncing = true, error = null)
            try {
                val saved = withContext(Dispatchers.IO) { store.load() }
                if (saved != null && shelf.items.isEmpty())
                    shelf = shelf.copy(items = saved.items.orEmpty(), current = saved.current)
                // The computer leaves the list out when this revision is already saved here.
                val latest = client.onHelper(target) { json("wallpapers?have=${saved?.revision.orEmpty()}").wallpaperList() }
                val items = latest.items ?: saved?.items.orEmpty()
                withContext(Dispatchers.IO) { store.save(latest.copy(items = items)) }
                shelf = shelf.copy(items = items, current = latest.current)
                val missing = withContext(Dispatchers.IO) { store.missing(items) }
                for (batch in missing.chunked(24)) {
                    val images = client.onHelper(target) {
                        json("wallpapers/thumbs?ids=${batch.joinToString(",")}").getJSONObject("items")
                    }
                    withContext(Dispatchers.IO) {
                        for (id in images.keys()) store.put(id, Base64.decode(images.getString(id), Base64.DEFAULT))
                    }
                    ready++
                }
            } catch (error: IOException) {
                ensureActive()
                shelf = shelf.copy(error = (error as? LinkException)?.message ?: "Couldn’t save wallpapers on this phone.")
            } finally {
                if (isActive) shelf = shelf.copy(syncing = false)
            }
        }
    }

    override fun choose(item: WallpaperItem) {
        val target = peer() ?: return
        if (shelf.applying != null || target.id != owner) return
        shelf = shelf.copy(applying = item.id, error = null)
        scope.launch {
            try {
                client.onHelper(target) { json("wallpapers", JSONObject().put("id", item.id)) }
                if (owner == target.id) shelf = shelf.copy(current = item.id)
                applied()
            } catch (error: LinkException) {
                if (owner == target.id) shelf = shelf.copy(error = error.message)
            } finally {
                shelf = shelf.copy(applying = null)
            }
        }
    }

    override suspend fun thumbnail(item: WallpaperItem): ImageBitmap? {
        val store = cache(owner ?: return null)
        while (true) {
            decoded.get(item.id)?.let { return it }
            val seen = ready
            val image = withContext(Dispatchers.IO) {
                store.read(item.id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }
            if (image != null) return image.also { decoded.put(item.id, it) }
            // Wait for the batch that brings this picture.
            snapshotFlow { ready }.first { it != seen }
        }
    }
}
