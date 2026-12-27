package sg.com.tertiarycourses.lahlahpost

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PickedVideo(val uri: Uri, val name: String, val size: Long, val seconds: Double?, val thumbnail: Bitmap?) {
    companion object {
        const val MAX_BYTES = 1024L * 1024 * 1024

        /** Null when the file can't be opened. */
        suspend fun read(context: Context, uri: Uri): PickedVideo? = withContext(Dispatchers.IO) {
            runCatching {
                val r = context.contentResolver
                var name = uri.lastPathSegment ?: "video.mp4"
                var size = r.openAssetFileDescriptor(uri, "r")!!.use { it.length }
                r.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { i -> c.getString(i)?.let { name = it } }
                        if (size < 0) c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                    }
                }
                var seconds: Double? = null
                var thumbnail: Bitmap? = null
                // Some codecs can't be read here but still upload fine.
                runCatching {
                    val m = MediaMetadataRetriever()
                    try {
                        m.setDataSource(context, uri)
                        seconds = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull()?.div(1000)
                        val at = (minOf(1.0, (seconds ?: 0.0) / 2) * 1_000_000).toLong()
                        thumbnail = m.getFrameAtTime(at)?.let { b ->
                            val k = 600f / maxOf(b.width, b.height)
                            if (k < 1) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
                        }
                    } finally { m.release() }
                }
                // The server recognises videos by their extension.
                if ('.' !in name) name += if (r.getType(uri) == "video/quicktime") ".mov" else ".mp4"
                PickedVideo(uri, name, size, seconds, thumbnail)
            }.getOrNull()
        }
    }
}
