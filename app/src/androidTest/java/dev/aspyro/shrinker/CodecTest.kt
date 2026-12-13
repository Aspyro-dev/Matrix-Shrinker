package dev.aspyro.shrinker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real MediaCodec, OpenGL, MP4 muxer and metadata readback. Run on a device or emulator. */
@RunWith(AndroidJUnit4::class)
class CodecTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun exercise(mute: Boolean) = runBlocking {
        val input = File(context.cacheDir, "input.mp4")
        val output = File(context.cacheDir, "export.mp4")
        try {
            instrumentation.context.assets.open("pattern.mp4").use { stream ->
                input.outputStream().use { stream.copyTo(it) }
            }
            val clip = inspect(input)
            assertTrue(clip.src.hasAudio)
            assertTrue(clip.src.bytes > 125_000)
            val cut = if (mute) Trim(500, 3000) else Trim(0, clip.src.duration)
            val options = Options(target = 125_000, audio = if (mute) Audio.MUTE else Audio.SPEECH, fps = 15)
            val result = withTimeout(90_000) {
                exportClip(context, clip, cut, options, budget(emptyList(), 0), output) {}
            }
            assertTrue(result.src.bytes in 1..options.target)
            assertTrue(result.src.compatible)
            assertEquals(!mute, result.src.hasAudio)
            assertTrue(result.src.duration in (cut.duration - 350)..(cut.duration + 350))
            assertTrue(result.src.width > result.src.height)
        } finally {
            input.delete()
            output.delete()
        }
    }

    @Test fun encodeWithAudio() = exercise(false)
    @Test fun trimAndMute() = exercise(true)
}
