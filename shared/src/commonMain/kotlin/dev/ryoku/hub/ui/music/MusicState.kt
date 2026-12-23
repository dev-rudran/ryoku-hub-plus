package dev.ryoku.hub.ui

import androidx.compose.ui.graphics.ImageBitmap

enum class Shelf { Liked, Downloads, Playlists }

data class MusicItem(
    val id: String, val title: String, val artist: String, val art: String,
    val durationMs: Long, val playlist: Boolean, val count: Int,
    /** Set for songs RyoTunes can queue or download by itself. */
    val youtubeId: String = "",
    /** Position in the computer's queue, only for rows shown in Up next. */
    val queueIndex: Int = -1, val queueCurrent: Boolean = false
) {
    val found get() = !playlist && youtubeId.isNotEmpty() && id == youtubeId
}

data class NowPlaying(
    val id: String, val title: String, val artist: String, val art: String, val playing: Boolean,
    val positionMs: Long, val durationMs: Long, val volume: Int? = null
) {
    fun matches(item: MusicItem) = when {
        item.playlist -> false
        item.queueIndex >= 0 -> item.queueCurrent
        id.isNotEmpty() && !item.found -> id == item.id
        else -> title == item.title && artist == item.artist
    }
}

internal fun List<MusicItem>.indexOfNow(now: NowPlaying?) =
    if (now == null) -1 else indexOfFirst(now::matches)

interface MusicMedia {
    suspend fun artwork(id: String): ImageBitmap?
    suspend fun levels(): FloatArray
}

data class SongDownload(val status: String, val progress: Int) {
    val active get() = status == "queued" || status == "downloading"
    val label get() = when (status) {
        "queued" -> "Waiting to download"
        "downloading" -> "Downloading · $progress%"
        "completed" -> "Downloaded on computer"
        "failed" -> "Download failed"
        else -> ""
    }
}

data class MusicState(
    val media: MusicMedia? = null,
    val shelf: Shelf = Shelf.Liked,
    val playlist: MusicItem? = null,
    val search: String? = null,
    val queue: Boolean = false,
    val items: List<MusicItem> = emptyList(),
    val more: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val now: NowPlaying? = null,
    val playerError: String? = null,
    val pending: MusicEvent? = null,
    val controlError: String? = null,
    val message: String? = null,
    val downloads: Map<String, SongDownload> = emptyMap()
) {
    /** Search results, a playlist and Up next sit on top of the shelves. */
    val nested get() = playlist != null || search != null || queue
}

internal fun MusicState.shouldLoadMoreForFollow(follow: Boolean, current: Int) =
    follow && current < 0 && now != null && more && !loading && error == null && search == null

enum class SongAction { Next, Queue, Download }

sealed interface MusicEvent {
    data class Browse(val shelf: Shelf) : MusicEvent
    data class Search(val query: String) : MusicEvent
    data class Shared(val link: String) : MusicEvent
    data object UpNext : MusicEvent
    data class Choose(val item: MusicItem) : MusicEvent
    data class Act(val item: MusicItem, val action: SongAction) : MusicEvent
    data class Volume(val percent: Int) : MusicEvent
    data class Seek(val positionMs: Long) : MusicEvent
    data object Previous : MusicEvent
    data object Toggle : MusicEvent
    data object Next : MusicEvent
    data object Back : MusicEvent
    data object Refresh : MusicEvent
    data object More : MusicEvent
    data object DismissError : MusicEvent
}
