package com.nuvio.tv.livetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceTroubleTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun twoStallsInThreeMinutesSwitch() {
        assertFalse(SourceTrouble.shouldSwitch(listOf(1_000L), 1_000L))
        assertTrue(SourceTrouble.shouldSwitch(listOf(1_000L, 100_000L), 100_000L))
        assertFalse(SourceTrouble.shouldSwitch(listOf(1_000L, 400_000L), 400_000L))
    }

    @Test fun countsOnlyTheLastWeekAndKeepsPipesInKeys() {
        val now = 10 * day
        val log = listOf("a|b|${now - day}", "a|b|${now - 8 * day}", "c|${now - 1000}", "broken", "x|notanumber")
        val c = SourceTrouble.counts(log, now)
        assertEquals(1, c["a|b"])
        assertEquals(1, c["c"])
        assertEquals(2, c.size)
    }

    @Test fun logIsCapped() {
        var log = emptyList<String>()
        repeat(500) { log = SourceTrouble.add(log, "k$it", it.toLong()) }
        assertEquals(200, log.size)
        assertEquals("k499|499", log.last())
    }

    @Test fun fourKNamesAreHeavy() {
        assertTrue(SourceTrouble.heavyName("IE| PREMIER SPORTS 1 4K"))
        assertTrue(SourceTrouble.heavyName("UK| SKY SPORTS UHD"))
        assertFalse(SourceTrouble.heavyName("UK| SKY SPORTS 1 HD"))
        assertFalse(SourceTrouble.heavyName("UK| 4KIDS HD"))
    }

    @Test fun lighterVariantsComeFirstWhenA4kChannelFailed() {
        assertEquals(1, SourceTrouble.stepDownRank("IE| PREMIER SPORTS 1 4K", "UK| PREMIER SPORTS 1 4K"))
        assertEquals(0, SourceTrouble.stepDownRank("IE| PREMIER SPORTS 1 4K", "IE| PREMIER SPORTS 1 HD"))
        assertEquals(0, SourceTrouble.stepDownRank("IE| PREMIER SPORTS 1 HD", "UK| PREMIER SPORTS 1 4K"))
    }
}
