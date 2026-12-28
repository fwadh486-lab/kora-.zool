package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeMultiWatchTest {
    private val now=1_798_467_000_000L
    private val m=Match("ss:one","الدوري الإسباني","esp.1","Real Madrid","Barcelona","","",
        "2026-12-28T16:00:00Z","2H","2 - 1","live","sportscore","real-madrid-vs-barcelona",
        sourceProgress=SourceMatchProgress("live","2H","74′","2 - 1",now))
    @Test fun separatesTeamsAndPreservesCorrectHomeAway(){
        val v=watchPresentation(m,false,now)
        assertEquals(ScoreSides("2","1"),v.score)
        assertEquals("74′",v.state)
        val reverse=m.copy(home=m.away,away=m.home,score="1 - 4",
            sourceProgress=m.sourceProgress!!.copy(score="1 - 4",observedAt=now+1))
        assertFalse(watchSame(m,reverse))
        assertEquals(m,watchMerge(m,reverse,now+1))
    }
    @Test fun staleAndHiddenNeverLeakScoreOrMinute(){
        val stale=watchPresentation(m,false,now+MATCH_CLOCK_FRESH_MS+1)
        assertFalse(stale.fresh);assertNull(stale.score);assertEquals("في انتظار تحديث موثوق",stale.state)
        val hidden=watchPresentation(m,true,now)
        assertNull(hidden.score);assertEquals("مباشر",hidden.state)
    }
    @Test fun safeUpcomingCountdownAndNoInventedKickoff(){
        val start=nativeInstant(m.date)!!.time
        val pre=m.copy(phase="upcoming",status="NS",score="",sourceProgress=null)
        val waiting=watchPresentation(pre,false,start+1000L)
        assertNull(waiting.time);assertNull(waiting.score)
        val upcoming=watchPresentation(pre,false,start-60_000L)
        assertEquals("00:01:00",upcoming.time)
        assertNull(upcoming.score)
    }
    @Test fun rejectWrongSourceAndKeepConfirmedFinal(){
        val fresh=m.copy(sourceProgress=m.sourceProgress!!.copy(score="3 - 1",observedAt=now+20))
        assertEquals(ScoreSides("3","1"),watchPresentation(watchMerge(m,fresh,now+20),false,now+20).score)
        assertFalse(watchSame(m,m.copy(provider="espn")))
        val final=fresh.copy(phase="finished",sourceProgress=fresh.sourceProgress!!.copy(phase="finished",state="FT",clock=null,observedAt=now+30))
        val merged=watchMerge(final,m,now+40)
        assertEquals("finished",merged.phase)
        assertEquals(ScoreSides("3","1"),watchPresentation(merged,false,now+900_000L).score)
    }
}
