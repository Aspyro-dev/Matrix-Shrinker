package dev.aspyro.shrinker

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

const val MB = 1_000_000L
const val DAY = 86_400_000L
const val PERIOD = 28 * DAY
const val FILE_LIMIT = 10 * MB
const val DAILY_LIMIT = 100 * MB
const val PERIOD_LIMIT = 500 * MB
const val DEFAULT_TARGET = 7_500_000L
const val THUMBNAIL = 125_000L
const val MAX_ATTEMPTS = 4

/** One confirmed send has equal amounts. A manually entered account reading can differ. */
data class Usage(val at: Long, val daily: Long, val period: Long = daily, val reading: Boolean = false)

data class Budget(val dayUsed: Long, val periodUsed: Long, val nextChange: Long?) {
    val dailyLeft get() = (DAILY_LIMIT - dayUsed).coerceAtLeast(0)
    val periodLeft get() = (PERIOD_LIMIT - periodUsed).coerceAtLeast(0)
    val available get() = (min(dailyLeft, periodLeft) - THUMBNAIL).coerceAtLeast(0)
    fun cap(requested: Long) = minOf(requested, FILE_LIMIT - 1, available).coerceAtLeast(0)
}

fun budget(entries: List<Usage>, now: Long): Budget {
    var day = 0L
    var period = 0L
    var next: Long? = null
    fun expires(time: Long) { next = minOf(next ?: Long.MAX_VALUE, time) }
    for (event in entries) {
        if (event.at > now - PERIOD && event.period > 0) {
            period += event.period
            expires(event.at + PERIOD)
        }
        if (event.at > now - DAY && event.daily > 0) {
            day += event.daily
            expires(event.at + DAY)
        }
    }
    return Budget(day, period, next)
}

fun parseMb(raw: String): Long? {
    if (!Regex("""[0-9]{1,5}([.,][0-9]{0,3})?""").matches(raw)) return null
    return raw.replace(',', '.').toBigDecimal().movePointRight(6).longValueExact()
}

fun mb(bytes: Long, decimals: Int = 2): String =
    BigDecimal.valueOf(bytes, 6).setScale(decimals, RoundingMode.DOWN).stripTrailingZeros().toPlainString()

fun clock(ms: Long): String = String.format(Locale.ROOT, "%d:%02d", ms / 60_000, ms / 1000 % 60)

enum class Audio(val label: String) { AUTO("Auto"), SPEECH("Speech"), MUSIC("Music"), MUTE("Mute") }

data class Options(
    val target: Long = DEFAULT_TARGET,
    val audio: Audio = Audio.AUTO,
    val maxEdge: Int = 0,
    val fps: Int = 0
)

data class Source(
    val bytes: Long, val duration: Long, val width: Int, val height: Int,
    val hasAudio: Boolean, val compatible: Boolean
)

data class Trim(val start: Long, val end: Long) {
    val duration get() = end - start
}

data class Plan(
    val cap: Long, val videoRate: Int, val audioRate: Int, val edge: Int, val fps: Int,
    val copy: Boolean = false, val problem: String? = null
) {
    fun fits(bytes: Long) = problem == null && bytes in 1..cap && bytes < FILE_LIMIT
}

/** Budget in decimal bytes. Reserve room for container metadata and bitrate variation. */
fun plan(src: Source, range: Trim, opts: Options, limits: Budget, ceiling: Int = Int.MAX_VALUE): Plan {
    val cap = limits.cap(opts.target)
    fun blocked(message: String) = Plan(cap, 0, 0, 0, 0, problem = message)
    if (cap < 100_000) return blocked("Too little data left. Check your usage or wait for space to free up.")
    if (range.start < 0 || range.end > src.duration || range.duration <= 0 ||
        src.height <= 0 || src.width <= 0 || src.bytes <= 0) return blocked("Choose a readable video.")
    val short = min(src.width, src.height)
    if (src.compatible && src.bytes <= cap && opts.audio == Audio.AUTO &&
        opts.maxEdge == 0 && opts.fps == 0 && range.duration == src.duration) {
        return Plan(cap, 0, 0, short, 0, copy = true)
    }
    val totalRate = ((cap - 24_000L) * 7_360L / range.duration).coerceAtMost(12_000_000).toInt()
    val audio = if (!src.hasAudio) 0 else when (opts.audio) {
        Audio.MUTE -> 0
        Audio.MUSIC -> 128_000
        Audio.SPEECH -> 48_000
        Audio.AUTO -> when {
            totalRate < 400_000 -> 48_000
            totalRate < 850_000 -> 64_000
            totalRate < 1_600_000 -> 96_000
            else -> 128_000
        }
    }
    val video = min(totalRate - audio, ceiling)
    if (video < 95_000) return blocked("Trim the clip, mute the audio or increase the size limit.")
    val autoEdge = when {
        video >= 3_900_000 -> 1080
        video >= 1_450_000 -> 720
        video >= 820_000 -> 540
        video >= 460_000 -> 432
        video >= 195_000 -> 360
        else -> 240
    }
    // Preserve portrait and landscape aspect ratios, including unusually wide videos.
    val maxShort = (1920.0 * short / maxOf(src.width, src.height)).toInt()
    val edge = minOf(short, maxShort, opts.maxEdge.takeIf { it > 0 } ?: autoEdge) / 2 * 2
    if (edge < 64) return blocked("This video is too narrow to encode.")
    val fps = opts.fps.takeIf { it > 0 } ?: when {
        video < 200_000 -> 15
        video < 600_000 -> 24
        else -> 30
    }
    val useful = (edge.toDouble() * edge * 6.5 * (fps / 30.0)).roundToInt().coerceAtLeast(240_000)
    return Plan(cap, min(video, useful), audio, edge, fps)
}

/** The measured output includes both tracks. Reduce the video track by the excess and a margin. */
fun retryCeiling(previous: Plan, bytes: Long, durationMs: Long): Int {
    val excessBitsPerSecond = (bytes - previous.cap * 0.90) * 8000 / durationMs
    return min(previous.videoRate * 0.82, previous.videoRate - excessBitsPerSecond).toInt().coerceAtLeast(0)
}
