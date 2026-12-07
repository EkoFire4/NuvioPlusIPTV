package com.nuvio.tv.livetv.sports.probe

/** Historical evidence, independent of current availability and event matching. */
internal data class SportsReliability(
    val successes: Double = 0.0,
    val failures: Double = 0.0,
    val lastCheckedAtMs: Long = 0L
) {
    fun observe(result: SportsProbeResult): SportsReliability {
        val at = result.checkedAtMs
        if (at <= lastCheckedAtMs) return this
        if (result.status != SportsProbeStatus.WORKING &&
            result.status != SportsProbeStatus.UNAVAILABLE) return this
        val decay = decayAt(at)
        val success = result.status == SportsProbeStatus.WORKING
        val weight = if (success && result.playbackVerified) 2.0 else 1.0
        return SportsReliability(
            (successes * decay + if (success) weight else 0.0).coerceAtMost(30.0),
            (failures * decay + if (!success) weight else 0.0).coerceAtMost(30.0),
            at
        )
    }

    /** Neutral prior prevents a single observation from dominating ranking. */
    fun score(nowMs: Long): Double {
        val decay = decayAt(nowMs)
        return (2.0 + successes * decay) / (4.0 + (successes + failures) * decay)
    }

    private fun decayAt(nowMs: Long): Double {
        val age = (nowMs - lastCheckedAtMs).coerceAtLeast(0L)
        return Math.pow(0.5, age.toDouble() / (7.0 * 24 * 60 * 60 * 1000))
    }
}
