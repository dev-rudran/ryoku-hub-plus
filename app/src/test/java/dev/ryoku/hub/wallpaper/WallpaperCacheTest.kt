package dev.ryoku.hub.wallpaper

import dev.ryoku.hub.ui.WallpaperItem
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WallpaperCacheTest {
    private val id = "a".repeat(32)

    @Test fun anUnchangedRevisionLeavesTheSavedListAlone() {
        val same = JSONObject("""{"revision":"r","current":"$id"}""").wallpaperList()
        assertNull(same.items)
        assertEquals("r", same.revision)
    }

    @Test fun onlyValidIdsBecomeFiles() {
        val list = JSONObject("""{"revision":"r","current":"","items":[
            {"id":"$id","name":"Rain","live":true},{"id":"../../x","name":"no","live":false}]}""").wallpaperList()
        assertEquals(listOf(WallpaperItem(id, "Rain", true)), list.items)
        assertThrows(IllegalArgumentException::class.java) { WallpaperCache(java.io.File("x")).read("../x") }
    }

    @Test fun onlyNewPicturesAreFetched() {
        val folder = java.nio.file.Files.createTempDirectory("walls").toFile()
        try {
            val cache = WallpaperCache(folder)
            val items = listOf(WallpaperItem(id, "One", false), WallpaperItem("b".repeat(32), "Two", true))
            assertEquals(2, cache.missing(items).size)
            cache.put(id, byteArrayOf(1, 2))
            assertEquals(listOf("b".repeat(32)), cache.missing(items))
            assertArrayEquals(byteArrayOf(1, 2), cache.read(id))
        } finally { folder.deleteRecursively() }
    }
}
