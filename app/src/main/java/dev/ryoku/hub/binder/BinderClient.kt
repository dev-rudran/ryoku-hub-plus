package dev.ryoku.hub.binder

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.ryoku.hub.link.*
import dev.ryoku.hub.ui.BinderEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle

internal const val cardLimit = 16 * 1024 * 1024
internal data class CardImage(val bytes: ByteArray, val image: ImageBitmap)
internal data class CardMotion(val bytes: ByteArray, val drawable: AnimatedImageDrawable)

internal fun JSONObject.entry(): BinderEntry {
    val id = getString("id")
    if (!id.matches(Regex("[a-f0-9]{16}"))) throw LinkException("Invalid Binder entry.")
    val date = try {
        Instant.parse(getString("added")).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    } catch (_: DateTimeParseException) {
        throw LinkException("Invalid date on this card.")
    }
    return BinderEntry(id,optString("name").take(64).ifBlank { "Ryoku" },date,optBoolean("verified"))
}

internal fun InputStream.cardBytes(check: () -> Unit = {}): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(32768)
    while (true) {
        check()
        val n = read(buf)
        if (n < 0) break
        if (out.size() + n > cardLimit) throw LinkException("Choose an image under 16 MB.")
        out.write(buf,0,n)
    }
    if (out.size() == 0) throw LinkException("The picture is empty.")
    return out.toByteArray()
}

internal fun picture(bytes: ByteArray, maxEdge: Int): ImageBitmap {
    val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val (w,h) = info.size.run { width to height }
        if (w.toLong()*h > 64_000_000) throw LinkException("Choose a smaller image.")
        if (maxOf(w,h) > maxEdge) {
            val scale = maxEdge.toFloat()/maxOf(w,h)
            decoder.setTargetSize((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
        }
    }.asImageBitmap()
}

internal fun cameraCard(input: Bitmap): CardImage {
    val edge = maxOf(input.width,input.height)
    val bmp = if (edge <= 2400) input else Bitmap.createScaledBitmap(input,
        input.width*2400/edge,input.height*2400/edge,true)
    val out = ByteArrayOutputStream()
    if (!bmp.compress(Bitmap.CompressFormat.JPEG,98,out) || out.size() > cardLimit)
        throw LinkException("Couldn’t prepare that picture.")
    return CardImage(out.toByteArray(),bmp.asImageBitmap())
}

internal class BinderClient(private val link: LinkClient, private val peer: Peer, private val cache: CardCache) {
    private val render = Semaphore(1)
    private val previews = LruCache<String,ImageBitmap>(24)
    private var revisions: CardRevisions? = null
    fun clearPreviews() = previews.evictAll()

    suspend fun checkRevisions() {
        revisions = try {
            link.onHelper(peer) {
                val data = json("card")
                val cards = data.getJSONObject("cards")
                CardRevisions(data.getString("own"),cards.keys().asSequence().associateWith { cards.getString(it) })
            }
        } catch (_: LinkException) { null }
    }

    suspend fun list(): List<BinderEntry> = link.onDesktop(peer) {
        request("binder","GET",{ c,_ -> c.readTimeout = 45000 }) { input,_ ->
            val cards = input.json().getJSONArray("cards")
            List(cards.length()) { cards.getJSONObject(it).entry() }
        }
    }.also { cards -> withContext(Dispatchers.IO) { cache.keep(cards.mapTo(hashSetOf()) { it.id }) } }

    suspend fun collect(bytes: ByteArray): BinderEntry = link.onDesktop(peer) {
        request("binder","POST",write = { c,check ->
            c.readTimeout = 65000
            c.doOutput = true
            c.setRequestProperty("Content-Type","application/octet-stream")
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { check(); it.write(bytes) }
        }) { input, _ -> input.json().entry() }
    }.also {
        previews.remove(it.id)
        checkRevisions()
    }

    private suspend fun Bridge.download(path: String): ByteArray = request("binder/$path","GET",
        { c,_ -> c.readTimeout = 105000 }) { input,check -> input.cardBytes(check) }

    /** Reads the phone's copy unless the card changed on the computer or [force] asks for a new one. */
    private suspend fun fetch(id: String, moving: Boolean = false, force: Boolean = false): ByteArray {
        val name = if (moving) id + "gif" else id
        val revision = revisions?.of(id)
        if (!force) {
            val saved = withContext(Dispatchers.IO) { cache.read(name) }
            if (saved.current(revision)) return saved!!.bytes
        }
        return link.onDesktop(peer) { download(if (moving) "$id?format=gif" else id) }
            .also { withContext(Dispatchers.IO) { cache.write(name,revision.orEmpty(),it) } }
    }

    private suspend fun decode(data: ByteArray) = withContext(Dispatchers.Default) { CardImage(data,picture(data,2048)) }

    suspend fun savedOwn(): CardImage? = withContext(Dispatchers.IO) { cache.read("own") }?.let {
        try { decode(it.bytes) } catch (_: java.io.IOException) { null }
    }

    suspend fun ownChanged(): Boolean {
        val saved = withContext(Dispatchers.IO) { cache.read("own") }
        return !saved.current(revisions?.own)
    }

    suspend fun still(id: String = "own", force: Boolean = false) = render.withPermit { decode(fetch(id,force = force)) }

    suspend fun preview(id: String): ImageBitmap = previews.get(id) ?: render.withPermit {
        previews.get(id) ?: fetch(id).let { data -> withContext(Dispatchers.Default) { picture(data,540) } }
            .also { previews.put(id,it) }
    }

    suspend fun animation(force: Boolean = false) = render.withPermit {
        val raw = fetch("own",moving = true,force = force)
        withContext(Dispatchers.Default) {
            val animation = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(raw))) { _,info,_ ->
                if (info.size.width > 2048 || info.size.height > 2880) throw LinkException("This animation is too large.")
            } as? AnimatedImageDrawable ?: throw LinkException("Couldn’t play this animation.")
            CardMotion(raw,animation)
        }
    }
}
