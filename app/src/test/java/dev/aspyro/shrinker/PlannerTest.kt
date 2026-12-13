package dev.aspyro.shrinker

import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
    private val now = 100 * DAY
    private val source = Source(26 * MB, 204_000L, 1080, 1920, true, true)
    private val range = Trim(0, source.duration)
    private val empty = budget(emptyList(), now)

    @Test fun rollingWindowsExpireAtExactInstants() {
        val history = listOf(Usage(now - DAY, 4 * MB), Usage(now - PERIOD, 10 * MB), Usage(now - DAY + 1, MB))
        val current = budget(history, now)
        assertEquals(MB, current.dayUsed)
        assertEquals(5 * MB, current.periodUsed)
        assertEquals(now + 1, current.nextChange)
        assertEquals(0L, budget(history, now + 1).dayUsed)
        assertEquals(empty, budget(history, now + PERIOD))
    }

    @Test fun accountTotalsAreNotAddedTogether() {
        val current = budget(listOf(Usage(now, 99 * MB, 498 * MB, true)), now)
        assertEquals(MB, current.dailyLeft)
        assertEquals(2 * MB, current.periodLeft)
        assertEquals(MB - THUMBNAIL, current.cap(DEFAULT_TARGET))
    }

    @Test fun fourWeekCapWinsEvenWithAnEmptyDay() {
        val current = budget(listOf(Usage(now - 2 * DAY, 499 * MB)), now)
        assertEquals(DAILY_LIMIT, current.dailyLeft)
        assertEquals(875_000L, current.cap(DEFAULT_TARGET))
    }

    @Test fun overdrawnBudgetBlocksAllShares() {
        val current = budget(listOf(Usage(now, 101 * MB, 503 * MB)), now)
        val p = plan(source, range, Options(), current)
        assertEquals(0L, p.cap)
        assertNotNull(p.problem)
        assertFalse(p.fits(1))
    }

    @Test fun durationDrivesResolutionAndRate() {
        val p = plan(source, range, Options(), empty)
        assertEquals(360, p.edge)
        assertEquals(48_000, p.audioRate)
        assertEquals(24, p.fps)
        val short = plan(source, Trim(10_000, 20_000), Options(), empty)
        assertEquals(1080, short.edge)
        assertTrue(short.videoRate > p.videoRate)
    }

    @Test fun byteCountIsStrictEvenAtBoundary() {
        val p = plan(source, range, Options(target = FILE_LIMIT * 10), empty)
        assertTrue(p.fits(FILE_LIMIT - 1))
        assertFalse(p.fits(FILE_LIMIT))
        assertFalse(p.fits(0L))
        assertFalse(p.fits(-1L))
    }

    @Test fun retryAlwaysLowersTheVideoBudget() {
        val p = plan(source, range, Options(), empty)
        val lower = retryCeiling(p, 8_100_000, range.duration)
        val retry = plan(source, range, Options(), empty, lower)
        assertTrue(retry.videoRate in 95_000 until p.videoRate)
        assertEquals(p.cap, retry.cap)
        assertTrue(retryCeiling(p, 11_000_000, range.duration) < lower)
    }

    @Test fun originalRequiresUneditedCompatibleVideo() {
        val small = source.copy(bytes = MB, duration = 10_000)
        val all = Trim(0, small.duration)
        assertTrue(plan(small, all, Options(), empty).copy)
        assertFalse(plan(small.copy(compatible = false), all, Options(), empty).copy)
        assertFalse(plan(small, Trim(250, small.duration), Options(), empty).copy)
        assertFalse(plan(small, all, Options(audio = Audio.MUTE), empty).copy)
        assertFalse(plan(small, all, Options(maxEdge = 360), empty).copy)
        assertFalse(plan(small, all, Options(fps = 15), empty).copy)
    }

    @Test fun impossibleClipsAndInvalidRangesAreExplained() {
        val long = source.copy(duration = 4_000_000L)
        assertNotNull(plan(long, Trim(0, long.duration), Options(), empty).problem)
        assertNotNull(plan(source, Trim(1000, 0), Options(), empty).problem)
        assertNotNull(plan(source, Trim(0, source.duration + 1), Options(), empty).problem)
        assertNull(plan(long, Trim(0, 15_000), Options(), empty).problem)
    }

    @Test fun doesNotUpscaleOrInventAudio() {
        val tiny = source.copy(width = 241, height = 326, hasAudio = false)
        val p = plan(tiny, Trim(0, 5000), Options(maxEdge = 1080, audio = Audio.MUSIC), empty)
        assertEquals(240, p.edge)
        assertEquals(0, p.audioRate)
        val mute = plan(source, range, Options(audio = Audio.MUTE), empty)
        assertEquals(0, mute.audioRate)
        assertTrue(mute.videoRate > plan(source, range, Options(), empty).videoRate)
    }

    @Test fun decimalMegabytesAndCommaInput() {
        assertEquals(7_500_000L, parseMb("7,5"))
        assertEquals(9_875_000L, parseMb("9.875"))
        assertEquals("7.5", mb(7_500_000))
        for (invalid in listOf("-1", "", "1e2", "7.50001", "NaN", "1,2.3")) assertNull(parseMb(invalid))
    }

    @Test fun plannedStreamsStayUnderAllCaps() {
        for (seconds in 1..620 step 7) for (a in Audio.entries) for (size in 1..9) {
            val src = source.copy(duration = seconds * 1000L)
            val p = plan(src, Trim(0, src.duration), Options(size * MB, a), empty)
            if (p.problem == null) {
                val expected = (p.audioRate + p.videoRate).toLong() * seconds / 8
                assertTrue(expected < p.cap)
                assertTrue(p.edge in 64..1080)
            }
        }
    }
}
