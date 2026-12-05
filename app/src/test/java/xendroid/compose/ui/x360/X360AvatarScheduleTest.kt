package xendroid.compose.ui.x360

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class X360AvatarScheduleTest {
    /** The names of the clips in an avatar exported from 360sona, in the order of the file. */
    private val names = listOf(
        "Hello there!", "Applause", "Hooray!", "Just... standing around", "What's that down there?", "Ahhh...",
        "Grrrrrrrr!", "Hahaha!", "*Tear*", "*Yawn*", "Whuh?", "Shocked", "Zzzzzzzzzz", "Bling check", "Stretch",
        "Look around", "...", "Yes!", "Enter stage left", "Exit stage right", "Awww yeah!", "BAM!", "Check me out!", "Boing!", "Zing!",
    )
    private val lengths = FloatArray(names.size) { 3f + (it % 5) }
    private val hello = 0
    private val idle = 3

    private fun gestures() = AvatarGestures.of(names, lengths, setOf(hello, idle))

    /** Runs a schedule at 60 steps a second for [seconds] and returns each clip it switched to, with the time it did. */
    private fun run(schedule: AvatarSchedule, seconds: Int): List<Pair<Int, Double>> {
        val out = ArrayList<Pair<Int, Double>>()
        out += schedule.clip to 0.0
        var now = 0.0
        while (now < seconds) {
            if (schedule.advance(now)) out += schedule.clip to now
            now += 1.0 / 60.0
        }
        return out
    }

    private fun schedule(seed: Int, gestures: List<IntArray> = gestures()) =
        AvatarSchedule(lengths, hello, idle, gestures, Random(seed))

    @Test
    fun gesturesAreTheIdleOnesByNameAndNotTheGreetingTheStandingLoopOrTheCheering() {
        val picked = gestures().map { g -> g.map { names[it] } }
        assertEquals(
            listOf("Look around", "Stretch", "*Yawn*", "Bling check", "What's that down there?", "Ahhh...", "...", "Zzzzzzzzzz"),
            picked.map { it.first() },
        )
        assertEquals(listOf("Zzzzzzzzzz", "Whuh?"), picked.last())
        assertTrue(picked.dropLast(1).all { it.size == 1 })
        val all = picked.flatten()
        for (not in listOf("Hello there!", "Just... standing around", "Applause", "Hooray!", "Yes!", "Enter stage left", "Zing!")) {
            assertFalse(not, not in all)
        }
    }

    @Test
    fun theStandingLoopsNameIsNotMistakenForTheSighOfDots() {
        val list = AvatarGestures.of(listOf("Just... standing around", "Look around"), floatArrayOf(4f, 4f), emptySet())
        assertEquals(listOf(1), list.map { it[0] })
    }

    @Test
    fun aNapNeedsItsWakingAndIsLeftOutWithoutIt() {
        val without = AvatarGestures.of(listOf("Zzzzzzzzzz", "Stretch"), floatArrayOf(3f, 3f), emptySet())
        assertEquals(listOf(listOf(1)), without.map { it.toList() })
    }

    @Test
    fun aClipWithNoLengthIsNotAGesture() {
        assertTrue(AvatarGestures.of(listOf("Stretch"), floatArrayOf(0f), emptySet()).isEmpty())
    }

    @Test
    fun aFileWithNoneOfThemGivesNoGestures() {
        assertTrue(AvatarGestures.of(listOf("Walk", "Run", "Idle"), floatArrayOf(1f, 1f, 1f), emptySet()).isEmpty())
    }

    @Test
    fun itGreetsFirstThenStands() {
        val s = schedule(1)
        assertEquals(hello, s.clip)
        assertFalse(s.advance(10.0))
        assertEquals(hello, s.clip)
        assertFalse(s.advance(10.0 + lengths[hello] - 0.01))
        assertTrue(s.advance(10.0 + lengths[hello]))
        assertEquals(idle, s.clip)
    }

    @Test
    fun theGreetingHoldsItsLastFrameAndTheStandingLoopGoesRound() {
        val s = schedule(1)
        s.advance(0.0)
        assertEquals(1.5f, s.time(1.5), 1e-4f)
        assertEquals(lengths[hello], s.time(lengths[hello] + 0.3), 1e-4f)
        s.advance(lengths[hello].toDouble())
        val d = lengths[idle]
        assertEquals(0.5f, s.time(lengths[hello] + d + 0.5), 1e-3f)
    }

    @Test
    fun itStandsAFewRoundsThenDoesAGestureAndComesBack() {
        for (seed in 1..20) {
            val seen = run(schedule(seed), 900)
            assertEquals(hello, seen[0].first)
            assertEquals(idle, seen[1].first)
            // From the greeting on it is standing, a gesture, standing, a gesture...
            var standingSince = seen[1].second
            for (i in 2 until seen.size - 1) {
                val (clip, at) = seen[i]
                if (clip == idle) {
                    standingSince = at
                } else if (seen[i - 1].first == idle) {
                    val rounds = (at - standingSince) / lengths[idle]
                    val first = i == 2
                    assertTrue("seed $seed: $rounds rounds before the gesture at $at", rounds >= (if (first) 1 else 2) - 0.05)
                    assertTrue("seed $seed: $rounds rounds before the gesture at $at", rounds <= (if (first) 2 else 4) + 0.05)
                    // It starts at the end of a round, not partway through one.
                    assertEquals(Math.rint(rounds), rounds, 0.05)
                }
            }
        }
    }

    @Test
    fun theFirstGestureComesSoonAfterTheGreeting() {
        for (seed in 1..40) {
            val seen = run(schedule(seed), 60)
            val firstGesture = seen.first { it.first != hello && it.first != idle }
            assertTrue("seed $seed: first gesture at ${firstGesture.second}", firstGesture.second <= lengths[hello] + 2 * lengths[idle] + 0.1)
        }
    }

    @Test
    fun noGestureComesUpTwiceRunningAndEveryOneComesUpBeforeAnyAgain() {
        val all = gestures()
        for (seed in 1..30) {
            val started = run(schedule(seed), 4000).map { it.first }
                .filter { c -> all.any { it[0] == c } }
            assertTrue(started.size >= all.size * 3)
            for (i in 1 until started.size) assertTrue("seed $seed repeated ${started[i]}", started[i] != started[i - 1])
            for (round in started.chunked(all.size).filter { it.size == all.size }) {
                assertEquals("seed $seed: $round", all.size, round.toSet().size)
            }
        }
    }

    @Test
    fun aNapGoesStraightOnToTheWaking() {
        val sleep = names.indexOf("Zzzzzzzzzz")
        val wake = names.indexOf("Whuh?")
        var naps = 0
        for (seed in 1..10) {
            val seen = run(schedule(seed), 3000).map { it.first }
            for (i in seen.indices) {
                if (seen[i] == sleep) {
                    naps++
                    assertEquals("seed $seed", wake, seen[i + 1])
                    assertEquals("seed $seed", idle, seen[i + 2])
                }
                if (seen[i] == wake) assertEquals("seed $seed: woke without sleeping", sleep, seen[i - 1])
            }
        }
        assertTrue(naps > 10)
    }

    @Test
    fun aGestureRunsItsFullLengthBeforeTheNextClip() {
        for (seed in 1..10) {
            val seen = run(schedule(seed), 600)
            for (i in 1 until seen.size - 1) {
                val (clip, at) = seen[i]
                if (clip == idle) continue
                assertTrue("seed $seed: clip $clip lasted ${seen[i + 1].second - at}", seen[i + 1].second - at >= lengths[clip] - 0.02)
            }
        }
    }

    @Test
    fun withNoGesturesItStandsForever() {
        val seen = run(schedule(3, emptyList()), 600)
        assertEquals(listOf(hello, idle), seen.map { it.first })
    }

    @Test
    fun withNoGreetingItStartsStanding() {
        val s = AvatarSchedule(lengths, -1, idle, gestures(), Random(5))
        assertEquals(idle, s.clip)
    }

    @Test
    fun withNoAnimationsThereIsNothingToPlay() {
        val s = AvatarSchedule(FloatArray(0), -1, -1, emptyList(), Random(5))
        assertEquals(-1, s.clip)
        assertFalse(s.advance(1.0))
        assertFalse(s.advance(100.0))
    }

    @Test
    fun aLongPauseChangesOnlyOneClipNotAWholeSequence() {
        val s = schedule(2)
        s.advance(0.0)
        assertTrue(s.advance(1000.0))
        assertEquals(idle, s.clip)
        assertFalse(s.advance(1000.0))
        assertTrue(s.advance(2000.0))
        assertTrue(s.clip != idle)
    }
}
