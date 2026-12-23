package dev.ryoku.hub.library

import dev.ryoku.hub.link.Bridge
import dev.ryoku.hub.ui.*
import org.json.JSONObject

internal val musicId = Regex("[A-Za-z0-9_-]{1,192}")
internal val videoId = Regex("[A-Za-z0-9_-]{11}")
private val coverHosts = setOf("yt3.googleusercontent.com", "yt3.ggpht.com", "lh3.googleusercontent.com", "i.ytimg.com")

internal fun coverLink(address: String): String? = address.takeIf {
    val uri = runCatching { java.net.URI(it) }.getOrNull()
    it.length <= 2048 && uri?.scheme == "https" && uri.host in coverHosts && uri.port == -1 && uri.userInfo == null
}

/** Rows from the Hub+ helper carry YouTube ids, so any of them can be played, queued or downloaded. */
internal fun JSONObject.songs(): List<MusicItem> {
    val rows = optJSONArray("items") ?: return emptyList()
    return List(rows.length()) { rows.getJSONObject(it) }.map { row ->
        val id = row.optString("id")
        MusicItem(id, row.optString("title").ifBlank { "Untitled track" }, row.optString("artist"),
            coverLink(row.optString("art")).orEmpty(), row.optLong("durationMs").coerceAtLeast(0), false, -1,
            id.takeIf(videoId::matches).orEmpty(), row.optInt("index", -1), row.optBoolean("current"))
    }
}

internal fun JSONObject.songDownloads(): Map<String, SongDownload> {
    val rows = optJSONArray("items") ?: return emptyMap()
    return List(rows.length()) { rows.getJSONObject(it) }.filter { videoId.matches(it.optString("id")) }.asReversed()
        .associate { it.getString("id") to SongDownload(it.optString("status"), it.optInt("progress").coerceIn(0, 100)) }
}

internal fun MusicItem.request(action: String): JSONObject = JSONObject().put("action", action).put("id", youtubeId)
    .put("title", title).put("artist", artist).put("art", coverLink(art).orEmpty()).put("durationMs", durationMs)

internal fun sharedVideo(text: String): String? {
    if (text.length > 2048) return null
    val uri = runCatching { java.net.URI(text.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    if (uri.scheme != "https" || uri.userInfo != null) return null
    val path = uri.path.orEmpty().trim('/')
    val id = when (host) {
        "youtu.be" -> path
        "youtube.com", "m.youtube.com", "music.youtube.com" -> if (path == "watch")
            uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
            else path.takeIf { it.startsWith("shorts/") }?.removePrefix("shorts/")
        else -> null
    }
    return id?.takeIf(videoId::matches)
}

internal fun musicPath(shelf: Shelf, playlist: String?, offset: Int): String {
    require(offset >= 0)
    if (playlist == null) return "music/${shelf.name.lowercase()}?offset=$offset"
    require(shelf == Shelf.Playlists && musicId.matches(playlist))
    return "music/playlist?offset=$offset&id=$playlist"
}

private fun videoCover(id: String) = if (id.isEmpty()) "" else "https://i.ytimg.com/vi/$id/mqdefault.jpg"

internal fun JSONObject.library(): List<MusicItem> {
    val rows = optJSONArray("items") ?: return emptyList()
    return List(rows.length()) { i ->
        val row = rows.getJSONObject(i)
        val kind = row.getString("kind")
        require(kind == "playlist" || kind == "track")
        val playlist = kind == "playlist"
        val video = row.optString("youtubeId").takeIf { !playlist && videoId.matches(it) }.orEmpty()
        MusicItem(
            row.getString("id").also { require(musicId.matches(it)) },
            row.optString("title").ifBlank { if (playlist) "Untitled playlist" else "Untitled track" },
            // The computer only sends covers RyoTunes already keeps there.
            row.optString("artist"), row.coverId().ifEmpty { videoCover(video) }, row.optLong("durationMs").coerceAtLeast(0),
            playlist, row.optInt("count", -1),
            video
        )
    }
}

private fun JSONObject.coverId() = optString("art").takeIf(musicId::matches).orEmpty()

internal fun JSONObject.nowPlaying(): NowPlaying? {
    val title = optString("title").takeIf { it.isNotBlank() } ?: return null
    val duration = optLong("durationMs").coerceAtLeast(0)
    return NowPlaying(optString("id"), title, optString("artist"), coverId(), optBoolean("playing"),
        optLong("positionMs").coerceIn(0, duration.takeIf { it > 0 } ?: Long.MAX_VALUE), duration,
        volume = (opt("volume") as? Number)?.toDouble()?.takeIf { it in 0.0..100.0 && it % 1.0 == 0.0 }?.toInt())
}

internal fun JSONObject.bands(): FloatArray {
    val values = optJSONArray("levels") ?: return floatArrayOf()
    return FloatArray(values.length().coerceAtMost(128)) { i ->
        values.optDouble(i, 0.0).takeIf(Double::isFinite)?.coerceIn(0.0, 1.0)?.toFloat() ?: 0f
    }
}

internal suspend fun Bridge.playback(event: MusicEvent) {
    val body = JSONObject()
    val action = when (event) {
        is MusicEvent.Choose -> {
            require(!event.item.playlist && musicId.matches(event.item.id))
            json("music/play", body.put("id", event.item.id))
            return
        }
        MusicEvent.Previous -> "previous"
        MusicEvent.Next -> "next"
        MusicEvent.Toggle -> "playPause"
        is MusicEvent.Volume -> {
            require(event.percent in 0..100)
            body.put("value",event.percent)
            "volume"
        }
        is MusicEvent.Seek -> {
            body.put("value", event.positionMs.coerceAtLeast(0))
            "seek"
        }
        else -> error("Not a player action")
    }
    json("music/control", body.put("action", action))
}
