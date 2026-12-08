package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.data.ChannelNameCleaner.clean
import com.nuvio.tv.livetv.data.ChannelNameCleaner.cleanId
import com.nuvio.tv.livetv.data.ChannelNameCleaner.same
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelNameCleanerTest {

    @Test
    fun providerDecorationsAreRemoved() {
        listOf("UK| TNT SPORTS 1 ᴴᴰ ★", "|UK| TNT Sports 1 FHD", "[UK] TNT Sports 1 (Backup)", "VIP | UK - TNT SPORTS 1 4K", "UK TNT Sports 1 50fps")
            .forEach { assertEquals(it, "tntsports1", clean(it).key); assertEquals(it, "uk", clean(it).country) }
    }

    @Test
    fun ordinaryNamesKeepTheirFirstWord() {
        assertEquals("tntsports1", clean("TNT Sports 1").key)
        assertNull(clean("TNT Sports 1").country)
        assertNull(clean("It Crowd").country)
    }

    @Test
    fun countriesMustAgree() {
        assertTrue(same(clean("DE - SKY SPORT 1 FHD"), cleanId("Sky.Sport.1.de")))
        assertFalse(same(clean("DE - SKY SPORT 1"), cleanId("Sky.Sports.1.uk")))
        assertFalse(same(clean("Sky Sport 1"), cleanId("Sky.Sport.1.de")))
        assertFalse(same(clean("Sky Sport 1"), cleanId("Sky.Sports.1.uk")))
    }

    @Test
    fun sportAndSportsMatchWithinOneCountry() {
        assertTrue(same(clean("UK: TNT Sport 1"), cleanId("TNT.Sports.1.uk")))
    }

    @Test
    fun differentChannelNumbersStayApart() {
        assertFalse(same(clean("UK: TNT Sports 1"), cleanId("TNT.Sports.2.uk")))
    }

    @Test
    fun guideFileNamesGiveACountry() {
        assertEquals("de", ChannelNameCleaner.countryOfGuide("https://example.invalid/epg_ripper_DE1.xml.gz"))
    }
}
