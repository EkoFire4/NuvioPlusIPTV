package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.model.LiveChannel
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class SportsTablesTest {

    private fun entry(team: String, rank: Int, points: Int) =
        """{"team":{"displayName":"$team"},"stats":[
           {"name":"rank","displayValue":"$rank"},{"name":"points","displayValue":"$points"},{"name":"wins","displayValue":"3"}]}"""

    @Test
    fun tableIsReadInRankOrder() {
        val raw = """{"name":"League","children":[{"name":"Premier League","standings":{"entries":[
            ${entry("Second", 2, 20)},${entry("First", 1, 30)}]}}]}"""
        val table = parseTables(raw).single()
        assertEquals("Premier League", table.name)
        assertEquals(listOf("W", "PTS"), table.columns)
        assertEquals(listOf("First", "Second"), table.lines.map { it.team })
        assertEquals(listOf("3", "30"), table.lines.first().values)
    }

    private fun channel(name: String): LiveChannel = mockk<LiveChannel>().also { every { it.name } returns name }

    @Test
    fun networksAreFoundByNameBestPictureFirst() {
        val channels = listOf("UK: TNT Sports 1 SD", "UK: TNT Sports 10", "UK | TNT SPORTS 1 FHD").map { channel(it) }
        val found = networkChannels(listOf(SportsNetwork("United Kingdom", "TNT Sports 1")), channels)
        assertEquals(listOf("UK | TNT SPORTS 1 FHD", "UK: TNT Sports 1 SD"), found.getValue("TNT Sports 1").map { it.name })
    }
}
