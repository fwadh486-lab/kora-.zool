package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCatchUpTest {
    private val match=Match("ss:fixture","Test","en","Home","Away","","","2026-12-20T18:00:00Z","2H","2 - 0","live","sportscore","home-away")
    private val g1=Moment("worker:1","23'","هدف","",true,eventScore=ScoreSides("1","0"))
    private val g2=Moment("worker:2","62'","هدف","Player Two",true,eventScore=ScoreSides("2","0"))
    private val cancelled=Moment("var:1","70'","هدف ملغى","Player Away",false)
    @Test fun exactFixtureIdentityIncludesProviderCompetitionAndKickoff(){
        val key=catchUpFixtureKey(match)
        assertNotNull(key)
        assertNotEquals(key,catchUpFixtureKey(match.copy(date="2026-12-21T18:00:00Z")))
        assertNotEquals(key,catchUpFixtureKey(match.copy(code="es")))
        assertNotEquals(key,catchUpFixtureKey(match.copy(id="ss:another")))
        assertNotEquals(key,catchUpFixtureKey(match.copy(provider="espn")))
    }
    @Test fun lateOlderEventsAreNotSwallowedAndExtraGoalCopyDoesNotDuplicate(){
        val prior=seenCatchUpVisit(null,catchUpEvents(match,listOf(g2)),"67′",10L)
        val refreshed=g2.copy(id="worker:5",minute="63'",person="Updated")
        val rows=catchUpEvents(match,listOf(g1,refreshed,cancelled))
        assertEquals(setOf(g1,cancelled),catchUpDifference(prior,rows).map{it.moment}.toSet())
        val partial=seenCatchUpVisit(prior,emptyList(),null,20L)
        assertEquals(prior.seen,partial.seen)
        assertEquals("67′",partial.minute)
        assertTrue(catchUpDifference(null,rows).isEmpty())
    }
    @Test fun excludesGenericVarAndUnverifiedGoalsButCountsDistinctSameMinuteSubs(){
        val s=Moment("sub1","70'","تبديل","A",true)
        val rows=catchUpEvents(match,listOf(g1,g2.copy(eventScore=null),cancelled,
            Moment("varstill","71'","مراجعة VAR","",true),s,s.copy(id="sub2",person="B")))
        assertEquals(4,rows.size)
        assertEquals(2,rows.count{it.moment.type=="تبديل"})
        assertTrue(rows.none{it.moment.type=="مراجعة VAR"})
        assertEquals(1,rows.count{it.moment.type=="هدف"})
    }
}

