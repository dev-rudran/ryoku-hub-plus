package dev.ryoku.hub.binder

import android.util.AtomicFile
import java.io.File
import java.io.IOException

internal class SavedCard(val revision: String, val bytes: ByteArray)

/** Pictures the computer already drew. The first line holds the revision they were drawn from. */
internal class CardCache(private val folder: File) {
    private val safe = Regex("[a-z0-9]{1,32}")

    private fun file(name: String): AtomicFile {
        require(safe.matches(name))
        return AtomicFile(File(folder, "$name.card"))
    }

    fun read(name: String): SavedCard? = try {
        val data = file(name).readFully()
        val end = data.indexOf('\n'.code.toByte())
        if (end !in 0..64 || end == data.lastIndex) null
        else SavedCard(data.decodeToString(0, end), data.copyOfRange(end + 1, data.size))
    } catch (_: IOException) { null }

    fun write(name: String, revision: String, bytes: ByteArray) {
        require(revision.length <= 64 && '\n' !in revision)
        folder.mkdirs()
        val target = file(name)
        val out = try { target.startWrite() } catch (_: IOException) { return }
        try {
            out.write("$revision\n".toByteArray())
            out.write(bytes)
            target.finishWrite(out)
        } catch (_: IOException) { target.failWrite(out) }
    }

    fun keep(ids: Set<String>) {
        folder.listFiles()?.forEach {
            val name = it.name.substringBefore('.')
            if (!name.startsWith("own") && name !in ids) it.delete()
        }
    }
}

internal class CardRevisions(val own: String, val cards: Map<String, String>) {
    fun of(id: String) = if (id == "own") own else cards[id]
}

/** Without a revision the saved picture stands until it is refreshed by hand. */
internal fun SavedCard?.current(revision: String?) = this != null && (revision == null || revision == this.revision)
