package com.nuvio.tv.livetv.sports.probe

import org.junit.Assert.*
import org.junit.Test

class SportsReliabilityTest {
    private val now = 1700000000000L
    private fun result(status: SportsProbeStatus, at: Long = now, verified: Boolean = false) =
        SportsProbeResult(status = status, checkedAtMs = at, playbackVerified = verified)

    @Test fun neutralPrior() {
        assertEquals(0.5, SportsReliability().score(now), 0.0001)
    }

    @Test fun successAndFailure() {
        assertTrue(SportsReliability().observe(result(SportsProbeStatus.WORKING)).score(now) > 0.5)
        assertTrue(SportsReliability().observe(result(SportsProbeStatus.UNAVAILABLE)).score(now) < 0.5)
    }

    @Test fun verifiedPlaybackHasGreaterWeight() {
        val ordinary = SportsReliability().observe(result(SportsProbeStatus.WORKING))
        val verified = SportsReliability().observe(result(SportsProbeStatus.WORKING, verified = true))
        assertTrue(verified.score(now) > ordinary.score(now))
    }

    @Test fun inconclusiveChecksIgnored() {
        val initial = SportsReliability()
        SportsProbeStatus.values().filter { it != SportsProbeStatus.WORKING && it != SportsProbeStatus.UNAVAILABLE }
            .forEach { assertEquals(initial, initial.observe(result(it))) }
    }

    @Test fun duplicateAndOlderChecksIgnored() {
        val observation = result(SportsProbeStatus.WORKING)
        val history = SportsReliability().observe(observation)
        assertEquals(history, history.observe(observation))
        assertEquals(history, history.observe(result(SportsProbeStatus.UNAVAILABLE, now - 1)))
    }

    @Test fun oldEvidenceDecaysTowardNeutral() {
        val history = SportsReliability().observe(result(SportsProbeStatus.WORKING))
        assertTrue(history.score(now + 7L * 86400000) < history.score(now))
        assertTrue(history.score(now + 7L * 86400000) > 0.5)
    }

    @Test fun repeatedFailuresAreBounded() {
        var history = SportsReliability()
        repeat(100) { history = history.observe(result(SportsProbeStatus.UNAVAILABLE, now + it)) }
        assertTrue(history.failures <= 30.0)
        assertTrue(history.score(now + 100) < 0.5)
    }
}
