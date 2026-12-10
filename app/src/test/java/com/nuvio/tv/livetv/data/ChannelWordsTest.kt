package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.data.ChannelNameCleaner.clean
import com.nuvio.tv.livetv.data.ChannelNameCleaner.cleanId
import com.nuvio.tv.livetv.data.ChannelNameCleaner.sameWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelWordsTest {

    @Test fun wordOrderAndPluralDontMatter() {
        assertTrue(sameWords(clean("UK: Sky Sports Main Event"), cleanId("Main.Event.Sky.Sport.uk")))
        assertTrue(sameWords(clean("BBC News"), clean("News BBC")))
        assertEquals(clean("Sports TNT 1").tokens, clean("TNT Sport 1").tokens)
    }

    @Test fun differentChannelsStayApart() {
        assertFalse(sameWords(clean("Sky Sports 1"), clean("Sky Sports 2")))
        assertFalse(sameWords(clean("ITV2 +1"), clean("ITV2")))
        assertFalse(sameWords(clean("ITV2"), clean("ITV2 +1")))
        assertFalse(sameWords(clean("Eurosport"), clean("Eurosport")))
    }

    @Test fun countriesMustStillAgree() {
        assertFalse(sameWords(clean("DE | Sky Sport 1"), cleanId("Sport.Sky.1.uk")))
        assertTrue(sameWords(clean("DE | Sky Sport 1"), cleanId("Sport.Sky.1.de")))
        assertFalse(sameWords(clean("Sky Sport 1"), cleanId("Sport.Sky.1.de")))
    }
}
