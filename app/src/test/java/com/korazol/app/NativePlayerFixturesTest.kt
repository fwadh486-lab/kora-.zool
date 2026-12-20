package com.korazol.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NativePlayerFixturesTest {
    private val team=NativeTeamRef("Arsenal","https://a.espncdn.com/i/teamlogos/soccer/500/359.png","eng.1")
    private fun match(id:String,date:String,phase:String="upcoming",home:String="Arsenal",away:String="Liverpool",
        crest:String=team.crest,code:String=team.league)=
        Match(id,"English League",code,home,away,crest,"",date,"","",phase)

    @Test fun usesOnlyVerifiedFutureClubFixturesSortedAndDeduped() {
        val now=nativeInstant("2026-12-20T00:00:00Z")!!.time
        val early=match("early","2026-12-21T20:00:00Z")
        val late=match("late","2026-12-31T20:00:00Z")
        val away=match("away","2026-12-23T20:00:00Z",home="Chelsea",away="Arsenal",crest="").copy(awayLogo=team.crest)
        val fixtures=listOf(late,early,early,away,match("old","2026-12-18T20:00:00Z"),
            match("live","2026-12-22T20:00:00Z",phase="live"),match("no-date","unknown"),
            match("wrong-id","2026-12-21T00:00:00Z",crest=team.crest.replace("359","360")),
            match("wrong-team","2026-12-21T00:00:00Z",home="Chelsea"))
        assertEquals(listOf("early","away","late"),upcomingPlayerClubFixtures(team,fixtures,now).map{it.id})
    }
}
