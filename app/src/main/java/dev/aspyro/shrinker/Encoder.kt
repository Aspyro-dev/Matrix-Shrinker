@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.aspyro.shrinker

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class Progress(val label: String, val fraction: Float? = null, val attempt: Int = 0)

private suspend fun transcode(
    context: Context, clip: Clip, trim: Trim, p: Plan, output: File, progress: (Float?) -> Unit
) = withContext(Dispatchers.Main.immediate) {
    val media = MediaItem.Builder().setUri(Uri.fromFile(clip.file))
    if (trim.start != 0L || trim.end != clip.src.duration) {
        val cut = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(trim.start)
        if (trim.end < clip.src.duration) cut.setEndPositionMs(trim.end)
        media.setClippingConfiguration(cut.build())
    }
    val item = EditedMediaItem.Builder(media.build()).setRemoveAudio(p.audioRate == 0)
        .setEffects(Effects(emptyList(), listOf(
            FrameDropEffect.createDefaultFrameDropEffect(p.fps.toFloat()),
            Presentation.createForShortSide(p.edge)
        ))).build()
    val sequence = if (p.audioRate == 0) EditedMediaItemSequence.withVideoFrom(listOf(item))
        else EditedMediaItemSequence.withAudioAndVideoFrom(listOf(item))
    val composition = Composition.Builder(sequence)
        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
    val factory = DefaultEncoderFactory.Builder(context)
        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(p.videoRate).build())
    if (p.audioRate > 0) factory.setRequestedAudioEncoderSettings(
        AudioEncoderSettings.Builder().setBitrate(p.audioRate).build()
    )
    val completion = CompletableDeferred<Unit>()
    val transformer = Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .setEncoderFactory(factory.build())
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                completion.complete(Unit)
            }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                completion.completeExceptionally(exportException)
            }
        }).build()
    try {
        transformer.start(composition, output.absolutePath)
        val holder = ProgressHolder()
        while (!completion.isCompleted) {
            val state = transformer.getProgress(holder)
            progress(if (state == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress / 100f else null)
            delay(180)
        }
        completion.await()
    } finally {
        if (!completion.isCompleted) transformer.cancel()
    }
}

/** Only a finished, re-opened MP4 under both limits can reach the share action. */
suspend fun exportClip(
    context: Context, clip: Clip, trim: Trim, options: Options, limits: Budget, output: File,
    report: (Progress) -> Unit
): Clip {
    var p = plan(clip.src, trim, options, limits)
    var success = false
    try {
        for (attempt in 1..MAX_ATTEMPTS) {
            p.problem?.let { throw UserError(it) }
            if (p.copy) {
                report(Progress("Preparing original"))
                withContext(Dispatchers.IO) { clip.file.copyTo(output, overwrite = true) }
            } else {
                transcode(context, clip, trim, p, output) {
                    report(Progress(if (attempt == 1) "Shrinking video" else "Adjusting size", it, attempt))
                }
            }
            val measured = output.length()
            if (p.fits(measured)) {
                report(Progress("Checking output"))
                val result = withContext(Dispatchers.IO) { inspect(output) }
                if (!result.src.compatible || (!p.copy && result.src.hasAudio != (p.audioRate > 0)) ||
                    result.src.duration < trim.duration - maxOf(500, trim.duration / 50)) {
                    throw UserError("The encoded tracks didn’t pass verification. Try different export options.")
                }
                success = true
                return result
            }
            if (measured <= 0 || p.copy) throw UserError("Couldn’t write a complete file.")
            output.delete()
            val lowerRate = retryCeiling(p, measured, trim.duration)
            p = plan(clip.src, trim, options, limits, lowerRate)
        }
        throw UserError("The encoder exceeded the limit. Try a shorter clip or a lower resolution.")
    } finally {
        if (!success) output.delete()
    }
}
