package sg.com.tertiarycourses.lahlahpost

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The image that goes with a post. */
sealed interface Picture {
    data object None : Picture
    data object Working : Picture
    data class Done(val media: StoredMedia, val preview: Bitmap?, val cropped: Boolean = false) : Picture
    data class Failed(val message: String) : Picture
}

/** A post in words for Facebook, LinkedIn and Instagram, while it is being made. */
class SocialComposer(private val model: AppModel, private val scope: CoroutineScope) {
    var draft by mutableStateOf(SocialDraft())
    var brief by mutableStateOf("")
    var image by mutableStateOf(ImageChoice.NONE); private set
    var describe by mutableStateOf("")
    /** False when this server can't make images; null until it has said. */
    var canMakeImages by mutableStateOf<Boolean?>(null); private set
    // One picture per source, so switching between them loses nothing.
    private var made by mutableStateOf<Picture>(Picture.None)
    private var own by mutableStateOf<Picture>(Picture.None)
    val picture get() = when (image) { ImageChoice.NONE -> Picture.None; ImageChoice.AI -> made; ImageChoice.OWN -> own }
    /** The boxes with the posts are open. */
    var editing by mutableStateOf(false)
    var writing by mutableStateOf(false); private set
    var writeError by mutableStateOf<String?>(null); private set
    var note by mutableStateOf<String?>(null); private set
    private var writer: Job? = null
    private var maker: Job? = null
    private var taker: Job? = null

    val problem get() = draft.problem(image, picture)

    fun use(ready: Set<Network>, fresh: Set<Network>, changed: Boolean) {
        val mine = Mode.SOCIAL.networks.toSet()
        // A channel that was just connected is almost certainly wanted.
        draft = draft.copy(networks = if (changed) ready intersect mine else (draft.networks intersect ready) + (fresh intersect mine))
    }

    fun choose(c: ImageChoice) {
        image = c
        if (c == ImageChoice.AI && canMakeImages == null) scope.launch { model.attempt { canMakeImages = model.api.imagesReady() } }
    }

    fun write() {
        if (writing || brief.isBlank()) return
        writing = true
        writeError = null
        writer = scope.launch {
            writeError = model.attempt {
                val w = model.api.writeSocial(brief.trim())
                // All three come back, so a channel turned on later already has its post.
                draft = draft.copy(posts = Mode.SOCIAL.networks.mapNotNull { n -> w.copy[n.id]?.let { n to it.caption } }.toMap())
                note = w.note
                editing = true
                if (image == ImageChoice.AI && canMakeImages != false && made !is Picture.Done && made !is Picture.Working) {
                    if (describe.isBlank()) describe = w.imagePrompt
                    makeImage()
                }
            }
            writing = false
        }
    }

    fun makeImage() {
        val prompt = describe.trim()
        if (prompt.isEmpty()) return
        maker?.cancel()
        made = Picture.Working
        maker = scope.launch {
            var done: Picture? = null
            val problem = model.attempt {
                val i = model.api.makeImage(prompt)
                val bytes = model.api.file(i.url)
                val preview = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    ?: throw ApiException("The image couldn't be shown. Make another.")
                done = Picture.Done(i.media, preview)
            }
            made = done ?: Picture.Failed(problem ?: return@launch)
        }
    }

    fun take(uri: Uri) {
        taker?.cancel()
        own = Picture.Working
        taker = scope.launch {
            val photo = PickedPhoto.read(model.getApplication(), uri)
            if (photo == null) { own = Picture.Failed("That image couldn't be opened. Try another one."); return@launch }
            var done: Picture? = null
            val problem = model.attempt { done = Picture.Done(model.api.uploadPhoto("photo.jpg", photo.jpeg), photo.preview, photo.cropped) }
            own = done ?: Picture.Failed(problem ?: return@launch)
        }
    }

    fun send() {
        val p = model.profile ?: return
        if (problem != null) return
        val media = (picture as? Picture.Done)?.media
        model.deliver { AppModel.Delivery(draft.fields(p.id, media), draft.timing, draft.chosen) }
    }

    fun startAnother() {
        val networks = draft.networks
        clear()
        draft = SocialDraft(networks)
    }

    fun clear() {
        listOf(writer, maker, taker).forEach { it?.cancel() }
        draft = SocialDraft()
        brief = ""
        image = ImageChoice.NONE
        describe = ""
        made = Picture.None
        own = Picture.None
        editing = false
        writing = false
        writeError = null
        note = null
    }
}

/** The largest centred part of a photo Instagram accepts, and the size to draw it at. Same rule as the website's photo-fit.ts. */
data class PhotoFit(val x: Int, val y: Int, val width: Int, val height: Int, val outWidth: Int, val outHeight: Int, val cropped: Boolean) {
    companion object {
        private const val TALLEST = 4.0 / 5
        private const val WIDEST = 1.91
        private const val MAX_WIDTH = 1440 // Instagram's widest; anything larger is thrown away

        fun of(width: Int, height: Int): PhotoFit {
            val ratio = width.toDouble() / height
            val w = if (ratio > WIDEST) floor(height * WIDEST).toInt() else width
            val h = if (ratio < TALLEST) floor(width / TALLEST).toInt() else height
            val scale = min(1.0, MAX_WIDTH.toDouble() / w)
            return PhotoFit((width - w) / 2, (height - h) / 2, w, h, (w * scale).roundToInt(), (h * scale).roundToInt(), w != width || h != height)
        }
    }
}

class PickedPhoto(val jpeg: ByteArray, val preview: Bitmap, val cropped: Boolean) {
    companion object {
        /** Null when the file can't be opened. */
        suspend fun read(context: Context, uri: Uri): PickedPhoto? = withContext(Dispatchers.IO) {
            runCatching {
                val photo = decode(context, uri)
                val f = PhotoFit.of(photo.width, photo.height)
                val out = Bitmap.createBitmap(f.outWidth, f.outHeight, Bitmap.Config.ARGB_8888)
                Canvas(out).run {
                    drawColor(Color.WHITE) // JPEG has no transparency
                    drawBitmap(photo, Rect(f.x, f.y, f.x + f.width, f.y + f.height), Rect(0, 0, f.outWidth, f.outHeight), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                PickedPhoto(ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray(), out, f.cropped)
            }.getOrNull()
        }

        /** The photo the right way up, and no larger than it needs to be. */
        private fun decode(context: Context, uri: Uri): Bitmap {
            if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize(sample(info.size.width, info.size.height))
            }
            fun open() = context.contentResolver.openInputStream(uri)!!
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, size) }
            val b = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample(size.outWidth, size.outHeight) }) }!!
            val turn = when (open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> return b
            }
            return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn) }, true)
        }

        /** Halve a huge photo while loading it, but keep at least 1440 points on the short side. */
        private fun sample(w: Int, h: Int): Int {
            var s = 1
            while (min(w, h) / (s * 2) >= 1440 || max(w, h) / s > 8192) s *= 2
            return s
        }
    }
}
