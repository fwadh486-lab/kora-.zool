package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeScoreWidgetTest {
    private val m=Match("ss:one","La Liga","esp.1","Real Madrid","Barcelona",
        "https://a.espncdn.com/i/teamlogos/soccer/500/86.png",
        "https://a.espncdn.com/i/teamlogos/soccer/500/83.png",
        "2026-12-28T16:00:00Z","2H","9 - 9","live","sportscore","real-madrid-vs-barcelona")
    private val now=nativeInstant(m.date)!!.time+74*60_000L
    private val live=SourceMatchProgress("live","2H","74′","2 - 1",now-1000L)

    @Test fun exactFixtureIdentityIncludesDateSidesAndProvider(){
        assertTrue(sameWidgetFixture(m,m.copy(score="2 - 1")))
        assertFalse(sameWidgetFixture(m,m.copy(away="Valencia")))
        assertFalse(sameWidgetFixture(m,m.copy(home=m.away,away=m.home)))
        assertFalse(sameWidgetFixture(m,m.copy(provider="espn")))
        assertFalse(sameWidgetFixture(m,m.copy(date="2026-12-29T16:00:00Z")))
    }
    @Test fun verifiedScoreFollowsCorrectTeamEvenInArabic(){
        val ar=scoreWidgetCopy(m,live,NativeLanguage.AR,false,now)
        assertEquals("برشلونة",ar.leftName)
        assertEquals("ريال مدريد",ar.rightName)
        assertEquals(m.awayLogo,ar.leftLogo)
        assertEquals(m.homeLogo,ar.rightLogo)
        assertEquals("1 : 2",ar.centre)
        assertTrue(ar.status.contains("74"))
        assertNotNull(ar.verifiedAt)
        val en=scoreWidgetCopy(m,live,NativeLanguage.EN,false,now)
        assertEquals("Real Madrid",en.leftName)
        assertEquals("Barcelona",en.rightName)
        assertEquals("2 : 1",en.centre)
        assertTrue(en.status.contains("74"))
    }
    @Test fun unverifiedBoardStaleAndHiddenNeverLeakScoreOrMinute(){
        val hidden=scoreWidgetCopy(m,live,NativeLanguage.AR,true,now)
        assertEquals("—",hidden.centre)
        assertFalse(hidden.status.contains("74"))
        assertFalse(hidden.live)
        val stale=scoreWidgetCopy(m,live,NativeLanguage.EN,false,now+MATCH_CLOCK_FRESH_MS+1)
        assertEquals("—",stale.centre)
        assertFalse(stale.status.contains("74"))
        assertEquals("Data not up to date",stale.status)
        val boardOnly=scoreWidgetCopy(m,null,NativeLanguage.EN,false,now)
        assertEquals("—",boardOnly.centre)
        val corrupt=scoreWidgetCopy(m,live.copy(score="2000 - 12"),NativeLanguage.EN,false,now)
        assertEquals("—",corrupt.centre)
        val future=scoreWidgetCopy(m,live.copy(observedAt=now+61_000),NativeLanguage.EN,false,now)
        assertEquals("—",future.centre)
    }
    @Test fun futureKickoffIsSnapshotAndNeverInventsLiveStart(){
        val upcoming=m.copy(phase="upcoming",status="NS")
        val kickoff=nativeInstant(m.date)!!.time
        val sample=SourceMatchProgress("upcoming","NS",null,null,kickoff-20*60_000)
        val pre=scoreWidgetCopy(upcoming,sample,NativeLanguage.EN,false,kickoff-20*60_000)
        assertEquals("20 min as of update",pre.status)
        assertNotNull(pre.verifiedAt)
        assertNotEquals("—",pre.centre)
        val after=scoreWidgetCopy(upcoming,sample,NativeLanguage.EN,false,kickoff+1000)
        assertEquals("—",after.centre)
        assertEquals("Awaiting kickoff confirmation",after.status)
        assertFalse(after.live)
    }
    @Test fun finalCannotRegressAndHiddenFinalDoesNotExposeResult(){
        val finished=live.copy(phase="finished",state="FT",clock="90′",score="3 - 1",observedAt=now)
        val later=live.copy(observedAt=now+1000)
        assertEquals(finished,widgetProgress(m,finished,later,now+1000))
        assertEquals(live,widgetProgress(m,live,live.copy(observedAt=now-2000,score="0 - 0"),now))
        val result=scoreWidgetCopy(m,finished,NativeLanguage.EN,false,now+MATCH_CLOCK_FRESH_MS+1)
        assertEquals("3 : 1",result.centre)
        assertEquals("Full-time",result.status)
        val hidden=scoreWidgetCopy(m,finished,NativeLanguage.EN,true,now+MATCH_CLOCK_FRESH_MS+1)
        assertEquals("—",hidden.centre)
        assertEquals("Score hidden",hidden.status)
    }
}
