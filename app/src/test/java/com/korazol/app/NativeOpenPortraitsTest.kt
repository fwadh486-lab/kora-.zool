package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeOpenPortraitsTest {
    private val team=NativeTeamRef("Brentford","https://a.espncdn.com/i/teamlogos/soccer/500/337.png","eng.1")
    private val roster=listOf(
        Player("Caoimhín Kelleher","1","","G",athleteId="275599"),
        Player("Sepp van den Berg","4","","D",athleteId="270507"),
        Player("Kristoffer Ajer","20","","D",athleteId="206173"),
        Player("Keane Lewis-Potter","23","","D",athleteId="284490"),
        Player("Michael Kayode","33","","D",athleteId="356640"),
        Player("Mikkel Damsgaard","24","","M",athleteId="308932"),
        Player("Vitaly Janelt","27","","M",athleteId="225564"),
        Player("Mamadou Sangaré","18","","M",athleteId="228547"),
        Player("Igor Thiago","9","","F",athleteId="301894"),
        Player("Jaidon Anthony","19","","F",athleteId="307657"),
        Player("Dango Ouattara","11","","F",athleteId="315530")
    )

    @Test fun allFixturePlayersUseUniqueOfflinePortraits() {
        val images=roster.map { nativeOpenPortrait(it,team) }
        assertEquals(11,images.filterNotNull().distinctBy { it.uri }.size)
        assertTrue(images.filterNotNull().all { it.uri.startsWith("file:///android_asset/open-portraits/") })
        assertEquals("CC BY-SA 4.0",images[5]?.license)
    }

    @Test fun exactFixtureAndRosterIdentityResolveSameAsset() {
        val player=roster.last()
        val fromMatch=nativeOpenPortrait(player,team)
        val fromAnotherFeed=nativeOpenPortrait(player.copy(athleteId=""),team)
        val withProfileShirt=nativeOpenPortrait(player.copy(number=""),team)
        assertNotNull(fromMatch)
        assertEquals(fromMatch,fromAnotherFeed)
        assertEquals(fromMatch,withProfileShirt)
        assertNull(nativeOpenPortrait(player.copy(athleteId="",number="19"),team))
        assertNull(nativeOpenPortrait(player.copy(athleteId="275599"),team))
        assertNull(nativeOpenPortrait(player,team.copy(name="Newcastle United")))
        assertNull(nativeOpenPortrait(player,team.copy(crest="https://a.espncdn.com/i/teamlogos/soccer/500/361.png")))
    }
    @Test fun saudiFinalPortraitsUseVerifiedIdentityAndCurrentImageDate() {
        val nassr=NativeTeamRef("Al Nassr","","ksa.super_cup")
        val ahli=NativeTeamRef("Al Ahli SC","","ksa.super_cup")
        val ronaldo=Player("Cristiano Ronaldo","7","","F")
        val felix=Player("João Félix","79","","F")
        val mendy=Player("Édouard Mendy","16","","G")
        assertEquals("22774",nativeOpenPortrait(ronaldo,nassr)?.playerId)
        assertEquals("276350",nativeOpenPortrait(felix,nassr)?.playerId)
        assertEquals("238362",nativeOpenPortrait(mendy,ahli)?.playerId)
        assertEquals("2026-06-16",nativeOpenPortrait(mendy,ahli)?.taken)
        assertNull(nativeOpenPortrait(ronaldo,ahli))
        assertNull(nativeOpenPortrait(mendy,ahli.copy(league="egy.1")))
        assertNull(nativeOpenPortrait(ronaldo.copy(athleteId="276350"),nassr))
    }
}
