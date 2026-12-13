package dev.aspyro.shrinker

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class Clip(val file: File, val name: String, val src: Source, val poster: Bitmap?)
class UserError(message: String) : IOException(message)

fun inspect(file: File, name: String = file.name, atMs: Long = 0): Clip {
    val extractor = MediaExtractor()
    val tracks = try {
        extractor.setDataSource(file.path)
        List(extractor.trackCount) { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }
    } finally {
        extractor.release()
    }
    val videos = tracks.filter { it.startsWith("video/") }
    val audio = tracks.filter { it.startsWith("audio/") }
    if (videos.isEmpty()) throw UserError("No video track found. Choose another clip.")
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(file.path)
        fun field(id: Int) = reader.extractMetadata(id)
        val duration = field(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val w = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotate = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) in listOf("90", "270")
        val mp4 = field(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) == "video/mp4"
        if (duration <= 0 || w <= 0 || h <= 0) throw UserError("This video has no readable duration or size.")
        val src = Source(
            file.length(), duration, if (rotate) h else w, if (rotate) w else h, audio.isNotEmpty(),
            mp4 && videos == listOf("video/avc") && audio.size <= 1 && audio.all { it == "audio/mp4a-latm" }
        )
        val poster = runCatching {
            reader.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 800, 800)
        }.getOrNull()
        return Clip(file, name, src, poster)
    } finally {
        reader.release()
    }
}

// Stage once in private storage. This handles non-seekable share streams and makes retries repeatable.
suspend fun importClip(context: Context, uri: Uri, destination: File): Clip {
    if (uri.scheme != "content" || uri.authority == context.packageName + ".files") {
        throw UserError("Open a video from your gallery or the file picker.")
    }
    val resolver = context.contentResolver
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.take(120) else null
        }
    }.getOrNull() ?: "Video"
    val space = destination.parentFile!!.usableSpace - 40 * MB
    val stream = resolver.openInputStream(uri) ?: throw UserError("The video is unavailable. Try another file.")
    stream.use { input ->
        destination.outputStream().use { output ->
            val block = ByteArray(256 * 1024)
            var copied = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(block)
                if (count < 0) break
                copied += count
                if (copied > space) throw UserError("Free up storage for a temporary copy of this video.")
                output.write(block, 0, count)
            }
        }
    }
    return inspect(destination, name)
}

fun saveToMovies(context: Context, file: File) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Matrix Shrinker")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw UserError("Couldn’t create a file in Movies.")
    try {
        val stream = resolver.openOutputStream(uri) ?: throw IOException("No output stream")
        stream.use { out -> file.inputStream().use { input -> check(input.copyTo(out) == file.length()) } }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}
