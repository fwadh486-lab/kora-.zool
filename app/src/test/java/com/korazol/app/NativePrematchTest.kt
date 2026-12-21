package com.korazol.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NativePrematchTest {
    private fun match(id:String,date:String,phase:String,home:String,away:String,score:String="") =
        Match(id,"Premier League","eng.1",home,away,"","",date,"",score,phase)

    @Test fun usesPastCompletedMatchesAndKeepsHomeAwayIdentity() {
        val now=nativeInstant("2026-12-20T10:00:00Z")!!.time
        val preview=match("next","2026-12-21T20:00:00Z","upcoming","Chelsea","Aston Villa")
        val reverse=match("meeting","2026-12-18T20:00:00Z","finished","Aston Villa","Chelsea","1:2")
        val irrelevant=match("other","2026-12-19T20:00:00Z","finished","Liverpool","Arsenal","2:1")
        val earlier=match("older","2026-12-17T20:00:00Z","finished","Chelsea","Arsenal","1:1")
        val future=match("future","2026-12-20T20:00:00Z","finished","Chelsea","Aston Villa","7:0")
        val live=match("live","2026-12-19T20:00:00Z","live","Chelsea","Aston Villa","7:0")
        val actual=prematchHistory(preview,listOf(irrelevant,reverse,preview,earlier,reverse,future,live),now)
        assertEquals(listOf(TeamOutcome.WIN,TeamOutcome.DRAW),actual.home)
        assertEquals(listOf(TeamOutcome.LOSS),actual.away)
        assertEquals(listOf("meeting"),actual.meetings.map{it.id})
    }
}
