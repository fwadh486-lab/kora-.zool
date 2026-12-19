package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCompetitionHubTest {
    private fun match(id:String,code:String,name:String,home:String,away:String,phase:String) =
        Match(id,name,code,home,away,"","","20261220","","",phase)

    @Test fun eachBandRetainsExactCompetitionCodeEvenWhenLabelsCoincide() {
        val fixtures=listOf(match("1","eng.1","League","Leeds","Fulham","finished"),
            match("2","esp.1","League","Sevilla","Valencia","live"),
            match("3","eng.1","League","Chelsea","Arsenal","upcoming"))
        val rows=buildHomeTimeline(fixtures,"20261220",{it.date},{it.id}).rows.filterIsInstance<BoardRow.LeagueRow>()
        assertEquals(listOf("eng.1","esp.1","eng.1"),rows.map{it.code})
        assertEquals(3,rows.map{it.key}.distinct().size)
        assertEquals("eng.1",competitionRouteCode(rows.first().code,setOf("eng.1","esp.1")))
        assertNull(competitionRouteCode("League",setOf("eng.1","esp.1")))
    }

    @Test fun teamDirectoryUsesOfficialRowsOrOnlyItsOwnFixtureTeams() {
        val fixtures=listOf(match("1","eng.1","League","Leeds","Fulham","finished"),
            match("2","esp.1","Other","Sevilla","Valencia","live"),
            match("3","eng.1","League","FULHAM","Chelsea","upcoming"))
        assertEquals(listOf("Leeds","Fulham","Chelsea"),competitionHubTeams("eng.1",emptyList(),fixtures).map{it.name})
        val official=listOf(NativeTeamRef("Liverpool","logo","eng.1"),NativeTeamRef("Sevilla","other","esp.1"))
        assertEquals(listOf("Liverpool"),competitionHubTeams("eng.1",official,fixtures).map{it.name})
        assertTrue(competitionHubTeams("ned.1",official,fixtures).isEmpty())
    }
}
