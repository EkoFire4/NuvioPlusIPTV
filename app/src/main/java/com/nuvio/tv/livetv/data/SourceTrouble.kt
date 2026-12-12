package com.nuvio.tv.livetv.data

/**
 * Which channels struggled lately, so a backup that kept stalling isn't picked first again, and
 * when a stream that keeps stalling should give way to a backup. Pure functions over a small log
 * of "channelKey|epochMs" lines (kept on this device only).
 */
internal object SourceTrouble {
    const val WINDOW_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_LINES = 200

    /** Mid-stream stalls: this many inside [STALL_WINDOW_MS] and the channel switches to a backup. */
    const val STALLS_TO_SWITCH = 2
    const val STALL_WINDOW_MS = 180_000L

    fun add(log: List<String>, key: String, now: Long): List<String> =
        (log + "$key|$now").takeLast(MAX_LINES)

    /** Trouble count per channel key over the last week. */
    fun counts(log: List<String>, now: Long): Map<String, Int> {
        val out = HashMap<String, Int>()
        log.forEach { line ->
            val i = line.lastIndexOf('|')
            if (i <= 0) return@forEach
            val at = line.substring(i + 1).toLongOrNull() ?: return@forEach
            if (now - at in 0..WINDOW_MS) {
                val key = line.substring(0, i)
                out[key] = (out[key] ?: 0) + 1
            }
        }
        return out
    }

    private val HEAVY = Regex("""(?<![a-z0-9])(4k|uhd|2160p?|8k)(?![a-z0-9])""")

    /** A 4K / UHD variant: the heaviest feed, the first to give way on a small box. */
    fun heavyName(name: String): Boolean = HEAVY.containsMatchIn(name.lowercase())

    /** Sort key for backups: when the channel that failed is 4K, lighter variants go first. */
    fun stepDownRank(failedName: String, candidateName: String): Int =
        if (heavyName(failedName) && heavyName(candidateName)) 1 else 0

    /** [stalls]: clock times (ms) of this channel's stalls so far. */
    fun shouldSwitch(stalls: List<Long>, now: Long): Boolean =
        stalls.count { now - it in 0..STALL_WINDOW_MS } >= STALLS_TO_SWITCH
}
