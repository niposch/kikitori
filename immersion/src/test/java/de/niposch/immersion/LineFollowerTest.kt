package de.niposch.immersion

import de.niposch.immersion.LineFollower.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineFollowerTest {
    private val cues = listOf(Cue(1000, 2000, "a"), Cue(2000, 3000, "b"), Cue(8000, 9000, "c"))
    private fun follower(set: LineFollower.() -> Unit) = LineFollower(cues).apply(set)

    /** Played from [from] to [to], asked every 40 ms: what it did and when */
    private fun LineFollower.play(from: Long, to: Long) = (from..to step 40).mapNotNull { ms -> step(ms).takeIf { it != Action.None }?.let { ms to it } }

    @Test fun `pauses once at each line's end, also when the next follows at once`() {
        assertEquals(listOf(Action.Pause(0), Action.Pause(1), Action.Pause(2)), follower { autoPause = true }.play(0, 10_000).map { it.second })
    }

    @Test fun `pauses before the next line starts`() {
        assertTrue(follower { autoPause = true }.play(0, 2500).single().first < 2000)
    }

    @Test fun `moving away from a line isn't its end`() {
        val follower = follower { autoPause = true }
        follower.step(1500)
        assertEquals(Action.None, follower.step(6000))
        follower.step(1500)
        assertEquals(Action.None, follower.step(100))
    }

    @Test fun `says a line again`() {
        val follower = follower { repeat = true }
        assertEquals(Action.Seek(1000), follower.play(1000, 1990).single().second)
        assertEquals(Action.Seek(1000), follower.play(1000, 1990).single().second)
    }

    @Test fun `skips to just before the next line, after the last one's tail`() {
        val (at, action) = follower { gaps = Gaps.SKIP }.play(2500, 7000).first()
        assertTrue(at >= 3400)
        assertEquals(Action.Seek(8000 - LineFollower.LEAD_MS), action)
    }

    @Test fun `hurries only between lines, and not after the last`() {
        val follower = follower { gaps = Gaps.FAST }
        follower.step(2500); assertFalse(follower.hurrying)
        follower.step(4000); assertTrue(follower.hurrying)
        follower.step(7000); assertTrue(follower.hurrying)
        follower.step(7700); assertFalse(follower.hurrying)
        follower.step(20_000); assertFalse(follower.hurrying)
    }
}
