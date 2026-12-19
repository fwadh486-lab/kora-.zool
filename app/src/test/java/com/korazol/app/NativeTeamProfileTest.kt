package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeTeamProfileTest {
    private val home=NativeTeamRef("Real Madrid","https://example.test/real.png","esp.1")
    private val away=NativeTeamRef("Barcelona","https://example.test/barca.png","esp.1")
    private val match=Match("x","La Liga","esp.1",home.name,away.name,home.crest,away.crest,
        "2026-12-18T12:00Z","FT","4 - 1","finished")
    @Test fun asymmetricTeamFormAlwaysUsesCorrectSide() {
        assertEquals(TeamForm(1,1,0,0,4,1),teamForm(home,listOf(match,match.copy(phase="live"))))
        assertEquals(TeamForm(1,0,0,1,1,4),teamForm(away,listOf(match)))
        assertEquals(TeamForm(0,0,0,0,0,0),teamForm(away,listOf(match.copy(score="—"))))
    }
    @Test fun conflictingCrestAndNameDoNotBorrowAnotherTeamResults() {
        assertFalse(isNativeTeam(home,"Real Madrid","https://example.test/other.png","esp.1"))
        assertFalse(isNativeTeam(home,"Real Madrid","","ksa.1"))
        assertTrue(isNativeTeam(home,"Real Madrid",home.crest,"uefa.champions"))
        assertNull(matchedTeamSide(home,match.copy(away=home.name,awayLogo=home.crest)))
    }
}
