package dev.ryoku.hub.wallpaper

import android.util.AtomicFile
import dev.ryoku.hub.ui.WallpaperItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal val wallpaperId = Regex("[a-f0-9]{32}")

internal data class WallpaperList(val revision: String, val current: String, val items: List<WallpaperItem>?)

internal fun JSONObject.wallpaperList(): WallpaperList {
    val rows = optJSONArray("items")
    return WallpaperList(getString("revision"), optString("current"), rows?.let { list ->
        List(list.length()) { i ->
            val row = list.getJSONObject(i)
            WallpaperItem(row.getString("id"), row.optString("name"), row.optBoolean("live"))
        }.filter { wallpaperId.matches(it.id) }
    })
}

/** One computer's list and thumbnails. An id covers the picture, so a file never goes stale. */
internal class WallpaperCache(private val folder: File) {
    private val index = AtomicFile(File(folder, "index.json"))

    fun load(): WallpaperList? = try {
        JSONObject(index.readFully().decodeToString()).wallpaperList()
    } catch (_: IOException) { null } catch (_: org.json.JSONException) { null }

    fun save(list: WallpaperList) {
        val items = list.items.orEmpty()
        folder.mkdirs()
        val rows = JSONArray()
        items.forEach { rows.put(JSONObject().put("id", it.id).put("name", it.name).put("live", it.live)) }
        val data = JSONObject().put("revision", list.revision).put("current", list.current).put("items", rows)
        val out = index.startWrite()
        try {
            out.write(data.toString().toByteArray())
            index.finishWrite(out)
        } catch (error: IOException) {
            index.failWrite(out)
            throw error
        }
        val keep = items.mapTo(hashSetOf()) { it.id }
        folder.listFiles()?.filter { it.extension == "webp" && it.nameWithoutExtension !in keep }?.forEach { it.delete() }
    }

    fun missing(items: List<WallpaperItem>) = items.map { it.id }.filterNot { file(it).isFile }

    fun put(id: String, image: ByteArray) {
        if (!wallpaperId.matches(id)) return
        folder.mkdirs()
        val part = File(folder, "$id.part")
        part.writeBytes(image)
        if (!part.renameTo(file(id))) part.delete()
    }

    fun read(id: String): ByteArray? = file(id).takeIf { it.isFile }?.readBytes()

    private fun file(id: String): File {
        require(wallpaperId.matches(id))
        return File(folder, "$id.webp")
    }
}
