package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCoachDirectoryTest {
    private val now=1797710400000L

    @Test fun mapsVerifiedPremierRowsWithoutGuessingFromClubText() {
        val html="""<table>
            <tr><td>Manager / Head Coach</td><td>Club</td><td>Start date</td></tr>
            <tr><th><a href="/en/managers/1">Andoni Iraola</a></th><td>Liverpool</td><td>4 Jun 2026</td></tr>
            <tr><th>Enzo Maresca</th><td>Man City</td><td>29 Jun 2026</td></tr>
            <tr><th>Other Person</th><td>Arsenal</td><td>30 Jan 2027</td></tr>
            </table>"""
        val rows=parsePremierCoaches(html,now)
        assertEquals(setOf("liverpool","mancity"),rows.keys)
        assertEquals("2026-06-04",rows.getValue("liverpool").appointment)
        assertEquals("Andoni Iraola",rows.getValue("liverpool").english)
        assertEquals("mancity",premierCoachClub(NativeTeamRef("Manchester City","","eng.1")))
        assertNull(premierCoachClub(NativeTeamRef("Real Madrid","","esp.1")))
        assertEquals("iraola.webp",coachPortraitForName(rows.getValue("liverpool").english)?.asset)
        assertNull(coachPortraitForName("Unknown Coach"))
    }

    @Test fun saudiNameDedupeAndMatchingClubPageAreRequired() {
        val src="""<title>Al Nassr | Saudi Pro League</title><span class="label">Coach</span><span translate="no">Angelos Postecoglou</span>"""
        val a=parseSaudiCoach(src,"al-nassr")
        assertNotNull(a)
        assertEquals("",a!!.appointment)
        assertEquals("postecoglou.webp",coachPortraitForName(a.english)?.asset)
        assertNull(parseSaudiCoach(src,"al-hilal"))
        assertNull(parseSaudiCoach(src+"<span>Coach</span><span>Another Person</span>","al-nassr"))
    }
}
