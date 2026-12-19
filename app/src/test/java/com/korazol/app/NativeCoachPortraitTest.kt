package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCoachPortraitTest {
    @Test fun knownCoachesUseExactBundledLicensedPortraits() {
        val barca=teamDashboardFacts(NativeTeamRef("Barcelona","","esp.1"),"83")
        val madrid=teamDashboardFacts(NativeTeamRef("Real Madrid","","esp.1"),"86")
        assertNotNull(barca)
        assertNotNull(madrid)
        val flick=verifiedCoachPortrait(barca)!!
        val jose=verifiedCoachPortrait(madrid)!!
        assertEquals("file:///android_asset/coach-portraits/hansi-flick.webp",flick.uri)
        assertEquals("CC BY-SA 4.0",flick.license)
        assertEquals("jose-mourinho.webp",jose.asset)
        assertEquals("Zafer",jose.author)
        assertNull(verifiedCoachPortrait(null))
        assertNull(verifiedCoachPortrait(barca!!.copy(coachEn="Flick")))
        assertNull(verifiedCoachPortrait(barca.copy(coachEn="Someone Else")))
        assertNull(verifiedCoachPortrait(teamDashboardFacts(NativeTeamRef("Barcelona","","esp.1"),"86")))
    }
}
