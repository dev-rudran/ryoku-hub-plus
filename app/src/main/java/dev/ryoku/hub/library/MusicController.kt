package dev.ryoku.hub.library

import dev.ryoku.hub.link.LinkClient
import dev.ryoku.hub.link.LinkException
import dev.ryoku.hub.link.Peer
import dev.ryoku.hub.link.json
import dev.ryoku.hub.link.onHelper
import dev.ryoku.hub.ui.*
import android.net.Uri
import kotlinx.coroutines.*
import org.json.JSONObject

internal class MusicController(
    private val scope: CoroutineScope,
    private val client: LinkClient,
    private val emit: (MusicState) -> Unit
) {
    private var state = MusicState()
        set(value) {
            field = value
            emit(value)
        }
    private var owner: Peer? = null
    private var player: Job? = null
    private var library: Job? = null
    private var control: Job? = null
    private var downloads: Job? = null
    private var token = ""
    private var shared: String? = null
    private var cover = "" to ""

    private var limited = false

    fun update(peer: Peer?, active: Boolean, enabled: Boolean, locked: Boolean) {
        val listen = peer != null && active && enabled
        if (limited == locked && owner == peer && listen == (state.media != null) && (enabled || state.playlist == null)) return
        player?.cancel()
        library?.cancel()
        control?.cancel()
        downloads?.cancel()
        (state.media as? DesktopMedia)?.close()
        val previous = if (peer == owner && enabled && limited == locked) state else MusicState()
        limited = locked
        owner = peer
        state = MusicState(shelf = previous.shelf, playlist = previous.playlist, search = previous.search,
            queue = previous.queue, downloads = previous.downloads)
        if (!listen) return
        state = state.copy(media = DesktopMedia(client, peer))
        val link = shared
        shared = null
        if (link != null) showShared(peer, link) else load(peer)
        watch(peer)
        followDownloads(peer)
    }

    fun dispatch(event: MusicEvent) {
        if (event is MusicEvent.Shared && state.media == null) {
            shared = event.link
            return
        }
        val peer = owner ?: return
        if (state.media == null) return
        when (event) {
            is MusicEvent.Browse -> if (!limited || event.shelf != Shelf.Downloads)
                load(peer, event.shelf, null, search = null, queue = false)
            is MusicEvent.Choose -> if (event.item.playlist) load(peer, Shelf.Playlists, event.item, search = null, queue = false)
                else send(peer, event)
            is MusicEvent.Search -> if (event.query.isNotBlank()) load(peer, playlist = null, search = event.query)
            is MusicEvent.Shared -> showShared(peer, event.link)
            MusicEvent.UpNext -> load(peer, playlist = null, search = null, queue = true)
            is MusicEvent.Act -> act(peer, event)
            MusicEvent.Back -> load(peer, playlist = null, search = null, queue = false)
            MusicEvent.Refresh -> {
                load(peer)
                watch(peer)
            }
            MusicEvent.More -> if (!state.loading && state.more) load(peer, append = true)
            MusicEvent.DismissError -> state = state.copy(controlError = null, message = null)
            else -> send(peer, event)
        }
    }

    private fun load(
        peer: Peer, shelf: Shelf = state.shelf, playlist: MusicItem? = state.playlist, append: Boolean = false,
        search: String? = state.search, queue: Boolean = state.queue && playlist == null && search == null
    ) {
        library?.cancel()
        val retained = if (append) state.items else emptyList()
        state = state.copy(shelf = shelf, playlist = playlist, search = search, queue = queue, items = retained, loading = true,
            error = null, more = append)
        library = scope.launch {
            try {
                val (items, more) = if (queue) client.onHelper(peer) { json("music/queue").songs() } to false
                else if (search != null) client.onHelper(peer) {
                    val key = if (append) "more=" + Uri.encode(token) else "q=" + Uri.encode(search)
                    val response = json("music/search?$key")
                    token = response.optString("more")
                    response.songs() to token.isNotEmpty()
                } else client.onDesktop(peer) {
                    val response = json(musicPath(shelf, playlist?.id, retained.size))
                    response.library() to response.optBoolean("more")
                }
                ensureActive()
                if (owner != peer) return@launch
                state = state.copy(items = retained + items, loading = false, more = more && items.isNotEmpty())
            } catch (error: LinkException) {
                ensureActive()
                if (owner != peer) return@launch
                state = state.copy(loading = false, error = error.message, more = append && error.code != 409)
            }
        }
    }

    private fun act(peer: Peer, event: MusicEvent.Act) {
        val item = event.item
        if (item.youtubeId.isEmpty() || state.pending != null) return
        state = state.copy(pending = event, controlError = null, message = null)
        control = scope.launch {
            try {
                client.onHelper(peer) { json("music", item.request(event.action.name.lowercase())) }
                if (owner != peer) return@launch
                state = state.copy(pending = null, message = when (event.action) {
                    SongAction.Next -> "${item.title} plays next"
                    SongAction.Queue -> "Added ${item.title} to the queue"
                    SongAction.Download -> "Downloading ${item.title} on ${peer.name}"
                })
                if (event.action == SongAction.Download) followDownloads(peer)
            } catch (error: LinkException) {
                ensureActive()
                if (owner == peer) state = state.copy(pending = null, controlError = error.message)
            }
        }
    }

    /** Checks once, then keeps up only while the computer is still downloading. */
    private fun followDownloads(peer: Peer) {
        downloads?.cancel()
        downloads = scope.launch {
            do {
                val jobs = try { client.onHelper(peer) { json("music/downloads").songDownloads() } }
                    catch (_: LinkException) { return@launch }
                if (owner != peer) return@launch
                state = state.copy(downloads = jobs)
                delay(2000)
            } while (jobs.values.any { it.active })
        }
    }

    private fun showShared(peer: Peer, link: String) {
        val id = sharedVideo(link) ?: return load(peer)
        library?.cancel()
        val song = MusicItem(id, "Shared song", "", "https://i.ytimg.com/vi/$id/hqdefault.jpg", 0, false, -1, id)
        state = state.copy(playlist = null, queue = false, search = link, items = listOf(song), more = false,
            loading = false, error = null)
        library = scope.launch {
            val (title, artist) = sharedTitle(id) ?: return@launch
            if (owner == peer && state.search == link) state = state.copy(items = listOf(song.copy(title = title, artist = artist)))
        }
    }

    private fun watch(peer: Peer) {
        player?.cancel()
        player = scope.launch {
            while (isActive) {
                try {
                    val current = client.onDesktop(peer) { json("music/now").nowPlaying() }?.let { withCover(peer, it) }
                    ensureActive()
                    if (owner != peer) return@launch
                    val recovered = state.playerError != null && state.error != null && state.items.isEmpty()
                    val moved = state.queue && state.now != null && current?.id != state.now?.id
                    if (current != state.now || state.playerError != null)
                        state = state.copy(now = current, playerError = null)
                    if (recovered || moved) load(peer)
                } catch (error: LinkException) {
                    ensureActive()
                    if (owner != peer) return@launch
                    if (error.message != state.playerError) state = state.copy(now = null, playerError = error.message)
                }
                delay(if (state.now?.playing == true) 1000L else 2500L)
            }
        }
    }

    /** RyoTunes' queue knows the cover even when the computer hasn't saved it yet. Asked once per song. */
    private suspend fun withCover(peer: Peer, now: NowPlaying): NowPlaying {
        if (now.art.isNotEmpty()) return now
        val song = "${peer.id}/${now.title}/${now.artist}"
        if (cover.first != song) cover = song to try {
            client.onHelper(peer) { json("music/queue").songs() }
                .firstOrNull { it.queueCurrent && it.title == now.title }?.art.orEmpty()
        } catch (_: LinkException) { "" }
        return now.copy(art = cover.second)
    }

    private fun send(peer: Peer, event: MusicEvent) {
        if (state.pending != null) return
        state = state.copy(pending = event, controlError = null)
        control = scope.launch {
            try {
                val item = (event as? MusicEvent.Choose)?.item
                if (item == null || !item.found && item.queueIndex < 0) client.onDesktop(peer) { playback(event) }
                else client.onHelper(peer) {
                    json("music", if (item.queueIndex >= 0) JSONObject().put("action", "jump").put("index", item.queueIndex)
                        else item.request("play"))
                }
                ensureActive()
                if (owner != peer) return@launch
                val updated = when (event) {
                    is MusicEvent.Seek -> state.now?.copy(positionMs = event.positionMs)
                    is MusicEvent.Volume -> state.now?.copy(volume = event.percent)
                    else -> state.now
                }
                state = state.copy(pending = null, now = updated)
                watch(peer)
                if (state.queue && event !is MusicEvent.Seek && event != MusicEvent.Toggle) load(peer)
            } catch (error: LinkException) {
                ensureActive()
                if (owner != peer) return@launch
                state = state.copy(pending = null, controlError = error.message)
            }
        }
    }
}

private suspend fun sharedTitle(id: String): Pair<String, String>? = runInterruptible(Dispatchers.IO) {
    try {
        val page = Uri.encode("https://www.youtube.com/watch?v=$id")
        val connection = java.net.URL("https://www.youtube.com/oembed?format=json&url=$page").openConnection()
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        val data = connection.getInputStream().use { it.json(65536) }
        data.getString("title") to data.optString("author_name").removeSuffix(" - Topic")
    } catch (_: java.io.IOException) { null } catch (_: org.json.JSONException) { null }
}
