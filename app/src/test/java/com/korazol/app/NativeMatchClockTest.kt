package com.korazol.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativeMatchClockTest {
    private val now=1_800_000_000_000L
    private val fixture=Match("001","League","eng.1","Home","Away","","","2026-12-19T20:30Z","STATUS_SCHEDULED","","upcoming")
    private fun espn(state:String,type:String,clock:String)=JSONObject()
        .put("displayClock",clock)
        .put("type",JSONObject().put("state",state).put("name",type).put("completed",state=="post"))
    private fun sport(state:String,minute:Int)=JSONObject().put("phase","live").put("status",state)
        .put("minute",minute).put("homeScore",2).put("awayScore",1)

    @Test fun countdownShowsUpcomingAndStopsExactlyAtKickoff() {
        assertEquals("12:38:01",matchStartsIn(now+45_481_000,now))
        assertEquals("00:00:01",matchStartsIn(now+5,now))
        assertNull(matchStartsIn(now,now))
        assertNull(matchStartsIn(now-1,now))
        assertEquals("upcoming",withVerifiedProgress(fixture,null,now).phase)
        assertNull(verifiedLiveClock(fixture,now))
    }

    @Test fun retainsProviderPrecisionAndDoesNotInventSeconds() {
        assertEquals("45+3′",officialClock("45'+3'"))
        assertEquals("90+6′",officialClock("90+6′"))
        assertEquals("72:09",officialClock("72:09"))
        assertNull(officialClock("17:90"))
        assertNull(officialClock("starts in 15:30"))
        val p=sportScoreMatchProgress(sport("2H",63),now,now-59_000)!!
        assertEquals("63′",verifiedLiveClock(withVerifiedProgress(fixture,p,now),now))
        val exact=espnMatchProgress(espn("in","STATUS_SECOND_HALF","72:09"),"3","1",now)!!
        assertEquals("72:09",verifiedLiveClock(withVerifiedProgress(fixture,exact,now),now))
        assertEquals("3 - 1",withVerifiedProgress(fixture,exact,now).score)
    }

    @Test fun halftimeStopsClockAndFinishedNeverReopensFromOldFeed() {
        val ht=espnMatchProgress(espn("in","STATUS_HALFTIME","45:00"),"1","0",now)!!
        val halftime=withVerifiedProgress(fixture,ht,now)
        assertEquals("بين الشوطين",clockPauseLabel(halftime.status))
        assertNull(verifiedLiveClock(halftime,now))
        val final=espnMatchProgress(espn("post","STATUS_FULL_TIME","90:00"),"1","4",now)!!
        val done=withVerifiedProgress(halftime,final,now)
        assertEquals("finished",withVerifiedProgress(done,ht,now).phase)
        assertNull(verifiedLiveClock(done,now))
        assertEquals("1 - 4",done.score)
    }

    @Test fun staleClockDoesNotKeepCountingAndPostponedDoesNotGoLive() {
        val old=sportScoreMatchProgress(sport("2H",63),now,now)!!
        assertNull(verifiedLiveClock(withVerifiedProgress(fixture,old,now),now+MATCH_CLOCK_FRESH_MS+1))
        assertNull(sportScoreMatchProgress(sport("2H",63),now,now-MATCH_CLOCK_FRESH_MS-1))
        val postponed=espnMatchProgress(espn("pre","STATUS_POSTPONED","12:00"),"","",now)!!
        assertEquals("تأجلت",clockPauseLabel(postponed.state))
        assertEquals("other",withVerifiedProgress(fixture,postponed,now).phase)
    }

    @Test fun fresherBoardWinsAndMissingFinalScoreDoesNotBorrowLiveScore() {
        val new=espnMatchProgress(espn("in","STATUS_SECOND_HALF","62:20"),"1","2",now)!!
        val live=withVerifiedProgress(fixture,new,now)
        val older=espnMatchProgress(espn("in","STATUS_HALFTIME","45:00"),"1","0",now-100_000)!!
        assertEquals("62:20",verifiedLiveClock(withVerifiedProgress(live,older,now),now))
        val final=espnMatchProgress(espn("post","STATUS_FULL_TIME","90:00"),"","",now)!!
        assertEquals("",withVerifiedProgress(live,final,now).score)
    }
}
