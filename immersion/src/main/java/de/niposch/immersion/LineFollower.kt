package de.niposch.immersion

/** What playback should do between lines nobody speaks in. */
enum class Gaps { PLAY, FAST, SKIP }

/**
 * Decides, from where the video is, when to pause at a line's end, say it again, or hurry through
 * the time between lines. Knows nothing of the player: [step] is asked often while it plays.
 */
class LineFollower(private val cues: List<Cue>) {
    sealed interface Action {
        object None : Action
        /** Line [index] has been said: stop there */
        data class Pause(val index: Int) : Action
        data class Seek(val ms: Long) : Action
    }

    var autoPause = false
    var repeat = false
    var gaps = Gaps.PLAY

    /** Whether the video should be playing fast now */
    var hurrying = false
        private set

    private var inside = -1 // the line being said, whose end is still to come

    /** The video was moved, or a mode switched: whatever line it's in now counts from here */
    fun reset() {
        inside = -1
        hurrying = false
    }

    /** [ms]: where the video is, in the lines' time */
    fun step(ms: Long): Action {
        val line = inside
        if (line >= 0) {
            val cue = cues[line]
            if (ms >= cue.endMs - EARLY_MS && ms < cue.endMs + LATE_MS) {
                inside = -1
                if (repeat) return Action.Seek(cue.startMs)
                if (autoPause) return Action.Pause(line)
            } else if (ms < cue.startMs || ms >= cue.endMs) {
                inside = -1 // moved away, not played to its end
            }
        }
        val now = cues.binarySearch { if (it.endMs <= ms) -1 else if (it.startMs > ms) 1 else 0 }
        if (now >= 0) {
            hurrying = false
            // Not one that's as good as over: its end was just acted on
            if (ms < cues[now].endMs - EARLY_MS) inside = now
            return Action.None
        }
        val next = cues.getOrNull(-now - 1)
        val previousEnd = cues.getOrNull(-now - 2)?.endMs ?: Long.MIN_VALUE / 2
        // Nothing left to say: the rest of the video as it is
        if (next == null || gaps == Gaps.PLAY) {
            hurrying = false
            return Action.None
        }
        val worthIt = next.startMs - LEAD_MS - ms > (if (hurrying) 0 else MIN_GAP_MS) && ms - previousEnd >= TAIL_MS
        hurrying = worthIt && gaps == Gaps.FAST
        return if (worthIt && gaps == Gaps.SKIP) Action.Seek(next.startMs - LEAD_MS) else Action.None
    }

    companion object {
        /** Asked only so often, so a line's end is acted on this much before it, not in the next line */
        const val EARLY_MS = 70L
        private const val LATE_MS = 600L
        const val LEAD_MS = 400L
        private const val TAIL_MS = 400L
        private const val MIN_GAP_MS = 1500L
    }
}
