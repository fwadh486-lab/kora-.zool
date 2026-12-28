package com.korazol.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NinetyMatchPresentationTest {
    @Test fun providerMarksAreBoundToExactLeagueAndSecureUrl() {
        val json=JSONObject("""{"leagues":[{"slug":"eng.1","logos":[{"href":"https://a.espncdn.com/i/leaguelogos/soccer/500/23.png","rel":["full","default"]}]},{"slug":"esp.1","logos":[{"href":"https://bad.invalid/logo.png","rel":["default"]}]}]}""")
        assertEquals("https://a.espncdn.com/i/leaguelogos/soccer/500/23.png",verifiedLeagueLogo(json,"eng.1"))
        assertEquals("",verifiedLeagueLogo(json,"esp.1"))
        assertEquals("",verifiedLeagueLogo(json,"rwa.1"))
    }
    @Test fun pairingKeepsProviderSideAndNeverInventsMissingNumbers() {
        val rows=pairMatchStats(listOf(MatchStat(false,"Possession","40%"),MatchStat(true,"Possession","60%"),
            MatchStat(false,"Shots","7"),MatchStat(true,"Shots","3"),MatchStat(true,"Shots","4")))
        assertEquals(SideBySideStat("Possession","60%","40%"),rows.first())
        assertEquals(.6f,statPortion(rows.first())!!,.0001f)
        assertNull(rows.last().home);assertEquals("7",rows.last().away);assertNull(statPortion(rows.last()))
        assertNull(statPortion(SideBySideStat("Unknown","0","0")))
    }
    @Test fun persistedTextSizesDefaultAndRoundTrip() {
        assertEquals(NinetyTextSize.STANDARD,NinetyTextSize.restored(null))
        NinetyTextSize.entries.forEach {assertEquals(it,NinetyTextSize.restored(it.key))}
        assertTrue(NinetyTextSize.EXTRA_LARGE.factor>NinetyTextSize.LARGE.factor)
    }
}
