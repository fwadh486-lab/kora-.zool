package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeHomeFollowScopeTest {
    private fun match(id:String, league:String, home:String, away:String,
        phase:String="upcoming", day:String="20261220") =
        Match(id,league,league,home,away,"","",day,"","",phase)

    private val dutch=match("nl","ned.1","Ajax Amsterdam","PSV")
    private val saudi=match("sa","ksa.1","Al Nassr","Al Hilal", "live")
    private val madrid=match("eu","uefa.champions","Arsenal","Real Madrid")
    private val archive=match("past","ksa.1","Al Ittihad","Al Ahli","finished","20261219")
    private val cup=match("cup","eng.fa","Liverpool","Newcastle")
    private val source=listOf(dutch,saudi,madrid,archive,cup)

    @Test fun homeMatchesLeagueOrTeamWithoutUnrelatedCompetition() {
        val shown=nativeMatchesInFollowScope(source,setOf("ريال مدريد"),setOf("ksa.1"))
        assertEquals(listOf(saudi,madrid,archive),shown)
        assertFalse(dutch in shown)
        assertEquals(source.size,5) // The full feed stays intact for the explicit All switch.
    }

    @Test fun emptySelectionsNeverLeakThroughAndLocalCoverageNeedNotBePushCoverage() {
        assertTrue(nativeMatchesInFollowScope(source,emptySet(),emptySet()).isEmpty())
        assertEquals(listOf(cup),nativeMatchesInFollowScope(source,emptySet(),setOf("eng.fa")))
        assertEquals(listOf(dutch),nativeMatchesInFollowScope(source,setOf("ajax amsterdam"),emptySet()))
        assertTrue(nativeMatchesInFollowScope(source,setOf("ajax"),emptySet()).none { it.id=="sa" })
    }

    @Test fun timelineUsesTheSameScopeForArchivedLiveAndUpcoming() {
        val filtered=nativeMatchesInFollowScope(source,setOf("Real Madrid"),setOf("ksa.1"))
        val plan=buildHomeTimeline(filtered,"20261220",{it.date},{it.id})
        assertEquals(1,plan.archivedMatches)
        assertEquals(2,plan.currentMatches)
        assertEquals(setOf("sa","eu","past"),plan.rows.filterIsInstance<BoardRow.MatchRow>().map{it.match.id}.toSet())
    }
}
