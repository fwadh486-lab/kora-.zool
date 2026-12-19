package com.korazol.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativeTeamDashboardTest {
    private val club=NativeTeamRef("Barcelona","https://a.espncdn.com/i/teamlogos/soccer/500/83.png","esp.1")
    private fun team(id:String,name:String,rank:Int,forGoals:Int,against:Int) =
        """{"team":{"id":"$id","displayName":"$name"},"stats":[{"name":"rank","value":$rank},{"name":"gamesPlayed","value":18},{"name":"pointsFor","value":$forGoals},{"name":"pointsAgainst","value":$against}]}"""
    @Test fun onlyCorrectCompetitionGroupAndNoInventedPoints() {
        val a=team("83","Barcelona",1,71,18)
        val b=team("86","Real Madrid",2,44,14)
        val c=team("34","Other",1,9,4)
        val doc=JSONObject("""{"children":[{"standings":{"entries":[$b,$a]}},{"standings":{"entries":[$c]}}]}""")
        val table=parseTeamSeasonBoard(doc,club,"83")
        assertEquals(listOf("Barcelona","Real Madrid"),table.map{it.ref.name})
        assertEquals(71,table.first().gf ?: -1)
        assertNull(table.first().points)
        assertTrue(parseTeamSeasonBoard(doc,club,"86").isEmpty())
    }

    @Test fun leadersAreMatchedToExactSquadAndClub() {
        val member=NativeSquadPlayer("234","Example Player","11","Forward","F","")
        fun row(who:String,team:String,score:Int) =
            """{"value":$score,"athlete":{"${'$'}ref":"http://sports.core.api.espn.com/v2/sports/soccer/leagues/esp.1/seasons/2026/athletes/$who"},"team":{"${'$'}ref":"http://sports.core.api.espn.com/v2/sports/soccer/leagues/esp.1/seasons/2026/teams/$team"}}"""
        val doc=JSONObject("""{"categories":[{"name":"goalsLeaders","leaders":[${row("234","86",40)},${row("999","83",28)},${row("234","83",12)}]}]}""")
        assertEquals(listOf(TeamLeader(member,12)),verifiedTeamLeaders(doc,listOf(member),"esp.1",2026,"83","goalsLeaders"))
    }

    @Test fun publicTransferTableBindsDirectionRejectsOtherClubsAndFutureDates() {
        fun row(date:String,name:String,to:String,from:String)=
            "<tr><td>$date</td><td></td><td></td><td><a>$name</a></td><td>$to</td><td>$from</td><td>Transfer</td></tr>"
        val html=listOf(row("01/09/2026","Player A","FC Barcelona","Arsenal"),
            row("03/09/2026","Player B","Getafe CF","FC Barcelona"),
            row("03/09/2026","Unrelated","Real Madrid","Bayern"),
            row("01/01/2027","Future","FC Barcelona","Arsenal")).joinToString("")
        val moves=parseLeagueTeamMoves(html,club,"2026-12-19")
        assertEquals(listOf("Player B","Player A"),moves.map{it.player})
        assertEquals(listOf(false,true),moves.map{it.incoming})
    }
}
