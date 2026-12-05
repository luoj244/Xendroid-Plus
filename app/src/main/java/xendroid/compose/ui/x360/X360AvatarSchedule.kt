package xendroid.compose.ui.x360

import kotlin.random.Random

/*
 * What a standing avatar does and when, as the console's avatars do it: the greeting once, then the
 * standing-around loop, and every few rounds of that loop a gesture out of the file's own animations (a look
 * round, a stretch, a yawn, a check of its bling), after which it settles back to standing. Pure arithmetic over
 * clip lengths, so it is tested without a model or a screen; AvatarPlayer poses the figure from what it says.
 */

/**
 * Which clip plays at what time. [durations] is each clip's length in seconds; [hello] the greeting (-1 for none)
 * and [idle] the standing loop (-1 when the file has no animations); [gestures] what it may do now and then, each
 * one clip or several played one straight after another (a nap, then waking with a start). [random] picks the
 * gestures and how long it stands between them.
 */
internal class AvatarSchedule(
    private val durations: FloatArray,
    private val hello: Int,
    private val idle: Int,
    private val gestures: List<IntArray>,
    private val random: Random = Random.Default,
) {
    /** The clip playing now; -1 when the file has none. */
    var clip: Int = if (hello >= 0) hello else idle
        private set

    private var started = Double.NaN
    /** What is still to play of the gesture under way, after the clip playing now. */
    private val pending = ArrayDeque<Int>()
    /** Gestures not yet done in this round of them, so every one comes up before any comes up again. */
    private val bag = ArrayList<IntArray>()
    private var last: IntArray? = null
    private var settled = false
    /** How many rounds of the standing loop to finish before the next gesture (set when it starts standing). */
    private var loops = if (clip == idle) rollLoops() else 0

    private fun length(i: Int) = durations.getOrElse(i) { 0f }

    /** Seconds into the clip playing now at [now]: the standing loop goes round, the others hold their last frame. */
    fun time(now: Double): Float {
        if (started.isNaN()) return 0f
        val t = (now - started).toFloat().coerceAtLeast(0f)
        val d = length(clip)
        return if (clip == idle) (if (d > 0f) t % d else 0f) else t.coerceAtMost(d)
    }

    /**
     * Moves on to the next clip when the one playing has run its course at [now]: the greeting or a gesture ends,
     * or the standing loop has gone round enough times for a gesture. True when [clip] changed, so the figure
     * should blend from the pose it was in. At most one change a call, however long it has been.
     */
    fun advance(now: Double): Boolean {
        if (clip < 0) return false
        if (started.isNaN()) {
            started = now
            return false
        }
        val elapsed = now - started
        val d = length(clip)
        val next = when {
            clip == idle -> if (gestures.isNotEmpty() && d > 0f && elapsed >= d * loops) startGesture() else -1
            elapsed >= d -> pending.removeFirstOrNull() ?: settle()
            else -> -1
        }
        if (next < 0) return false
        clip = next
        started = now
        return true
    }

    /** Back to standing, for a few rounds of it. */
    private fun settle(): Int {
        loops = rollLoops()
        return idle
    }

    /** The first stretch of standing is short, so there is something to see soon after the greeting; later ones are longer. */
    private fun rollLoops(): Int {
        if (!settled) {
            settled = true
            return 1 + random.nextInt(2)
        }
        return 2 + random.nextInt(3)
    }

    private fun startGesture(): Int {
        if (bag.isEmpty()) {
            bag.addAll(gestures)
            bag.shuffle(random)
            // The one that has just been done does not open the next round.
            if (bag.size > 1 && bag.last() === last) java.util.Collections.swap(bag, bag.lastIndex, random.nextInt(bag.lastIndex))
        }
        val gesture = bag.removeAt(bag.lastIndex)
        last = gesture
        pending.clear()
        for (i in 1 until gesture.size) pending.addLast(gesture[i])
        return gesture[0]
    }
}

/** Which of a file's animations are gestures to do while standing around, found by name (the console's own). */
internal object AvatarGestures {
    private val SINGLES = listOf("look around", "stretch", "yawn", "bling check", "whats that down there", "ahhh")

    /** A name without its punctuation, in lower case: "*Yawn*" is "yawn". */
    fun keyOf(name: String): String = name.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.trim()

    /**
     * The gestures among the clips called [names] (with their [durations]): each one clip, or the nap and the
     * waking after it together. [skip] are clips used for something else (the greeting, the standing loop).
     * Empty when the file has none of them, and the avatar then just stands.
     */
    fun of(names: List<String>, durations: FloatArray, skip: Set<Int>): List<IntArray> {
        fun usable(i: Int) = i !in skip && durations.getOrElse(i) { 0f } > 0f
        fun find(match: (String) -> Boolean) = names.indices.firstOrNull { usable(it) && match(names[it]) }
        val out = ArrayList<IntArray>()
        for (key in SINGLES) find { keyOf(it) == key }?.let { out += intArrayOf(it) }
        // A sigh with no words: its name is only dots, which is not the same as the standing loop's "Just... standing around".
        find { it.trim() == "..." }?.let { out += intArrayOf(it) }
        val sleep = find { keyOf(it).startsWith("zzz") }
        val wake = find { keyOf(it) == "whuh" }
        if (sleep != null && wake != null) out += intArrayOf(sleep, wake)
        return out
    }
}
