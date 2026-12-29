package com.kmerhosting.shared.auth

/**
 * Wait between two emails of the same kind: longer each time, forgotten after a day. Kept on the phone,
 * so leaving the screen does not shorten it.
 */
class Cooldown(private val prefs: Prefs, private val clock: Clock, private val name: String) {
    private class Saved(val count: Int, val until: Long, val first: Long)

    private fun saved(): Saved {
        val parts = prefs.get(name)?.split(':')?.mapNotNull { it.toLongOrNull() }.orEmpty()
        val now = clock.now()
        // A phone whose date moved back must not wait for days.
        val usable = parts.size == 3 && now - parts[2] in 0 until DAY && parts[1] - now <= STEPS.last() * 1000L
        return if (usable) Saved(parts[0].toInt(), parts[1], parts[2]) else Saved(0, 0, now)
    }

    /** Seconds before another email may be asked for. */
    fun left(): Int = ((saved().until - clock.now() + 999) / 1000).coerceAtLeast(0).toInt()

    /** An email was sent. */
    fun start() {
        val before = saved()
        val wait = STEPS[before.count.coerceAtMost(STEPS.lastIndex)]
        prefs.set(name, "${before.count + 1}:${clock.now() + wait * 1000L}:${before.first}")
    }

    companion object {
        private val STEPS = listOf(60, 120, 300, 900, 1800, 3600)
        private const val DAY = 86_400_000L

        const val CONFIRMATION = "wait_confirmation"
        const val RECOVERY = "wait_recovery"

        /** "0:42", "15:00". */
        fun clock(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }
}
