package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeLineupPortraitsTest {
    private val good="https://a.espncdn.com/i/headshots/soccer/players/full/213248.png"
    private val dumfries=NativeSquadPlayer("213248","Denzel Dumfries","2","Defender","D",good)

    @Test fun arabicDisplayDoesNotChangeProviderIdentity() {
        assertEquals("إيرلينغ هالاند",NativeLanguage.AR.player("Erling Braut Haaland"))
        assertEquals("إيرلينغ هالاند",NativeLanguage.AR.player("Erling Haaland"))
        assertEquals("روبن دياز",NativeLanguage.AR.player("Rúben Dias"))
        assertEquals("ريان شرقي",NativeLanguage.AR.player("Rayan Cherki"))
        assertEquals("محمد صلاح",NativeLanguage.AR.player("محمد صلاح"))
        assertEquals("محمد صلاح",NativeLanguage.AR.player("Mohamed Salah"))
        assertEquals("Enzo Fernández",NativeLanguage.EN.player("Enzo Fernández"))
        assertTrue(NativeLanguage.AR.player("Maximiliano Araujo").none{it in 'A'..'Z'||it in 'a'..'z'})
    }

    @Test fun exactHeadshotPathMustHaveExpectedIdentityAndOrigin() {
        assertEquals(good,nativePortraitUrl(good,"213248"))
        for(bad in listOf(good.replace("213248","2244"),good.replace("a.espncdn.com","a.espncdn.com.example.org"),
            good.replace("https","http"),good+"?anything",good.replace("headshots","teamlogos"),
            good.replace("a.espncdn.com","abc@a.espncdn.com"))) assertEquals("",nativePortraitUrl(bad,"213248"))
    }

    @Test fun lineupAndPortraitStayAssociatedThroughTeamSwitchAndMissingData() {
        val unknown=Player("Denzel Dumfries","2","","RB",5)
        val resolved=enrichLineupPortrait(unknown,listOf(dumfries))
        assertEquals(unknown.copy(athleteId="213248",portrait=good),resolved)
        assertEquals(unknown,enrichLineupPortrait(unknown,listOf(dumfries.copy(shirt="12"))))
        assertEquals(unknown,enrichLineupPortrait(unknown,listOf(dumfries,dumfries.copy(id="9999"))))
        assertEquals(unknown,enrichLineupPortrait(unknown,listOf(dumfries.copy(name="Another Player"))))
        assertEquals(unknown,enrichLineupPortrait(unknown,emptyList()))
        val knownButWrong=unknown.copy(athleteId="9999")
        assertEquals(knownButWrong,enrichLineupPortrait(knownButWrong,listOf(dumfries)))
        assertEquals(resolved,enrichLineupPortrait(resolved,listOf(dumfries.copy(photo=""))))
    }
}
