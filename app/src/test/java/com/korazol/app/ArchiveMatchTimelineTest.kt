package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ArchiveMatchTimelineTest {
    private fun event(id:String,minute:String,type:String,home:Boolean,period:Int,eventScore:ScoreSides?=null)=
        Moment(id,minute,type,id,home,period=period,eventScore=eventScore)

    @Test fun liveAndHalftimeNeverUseTheFullTimeLabel() {
        assertEquals(MatchTimelineStage.LIVE,matchTimelineStage("live","STATUS_SECOND_HALF"))
        assertEquals(MatchTimelineStage.HALFTIME,matchTimelineStage("live","STATUS_HALFTIME"))
        assertEquals(MatchTimelineStage.HALFTIME,matchTimelineStage("live","HT"))
        assertEquals(MatchTimelineStage.FINISHED,matchTimelineStage("finished","FT"))
        assertEquals(MatchTimelineStage.UPCOMING,matchTimelineStage("upcoming","STATUS_SCHEDULED"))
        assertFalse(matchTimelineStage("cached","").showScore)
        assertFalse(matchTimelineStage("upcoming","").hasStarted)
    }

    @Test fun highlightsDoNotBuryTheGoalsUnderSubstitutions() {
        val e=listOf(event("rapha1","1'","هدف",true,1),event("rapha2","5'","هدف",true,1),
            event("red","38'","بطاقة حمراء",true,1),event("sub","45'","تبديل",false,2),
            event("cancelo","51'","هدف",true,2),event("yellow","67'","بطاقة صفراء",false,2))
        fun labels(all:Boolean)=archiveTimeline(e,all,true).map {
            when(it){ ArchiveTimelineEntry.HalfTime -> "half"; is ArchiveTimelineEntry.Event -> it.moment.id }
        }
        assertEquals(listOf("cancelo","half","red","rapha2","rapha1"),labels(false))
        assertEquals(listOf("yellow","cancelo","sub","half","red","rapha2","rapha1"),labels(true))
        assertTrue((archiveTimeline(e,true,false).first() as ArchiveTimelineEntry.Event).moment.home.not())
    }

    @Test fun stoppageTimeAndHalftimeSubstitutionsStayInTheCorrectPeriod() {
        val added=event("added","45'+8'","هدف",false,1)
        val sub=event("sub","45'","تبديل",false,2)
        assertEquals("45+8′",formattedArchiveMinute(added.minute))
        assertEquals(listOf(ArchiveTimelineEntry.Event(sub),ArchiveTimelineEntry.HalfTime,ArchiveTimelineEntry.Event(added)),
            archiveTimeline(listOf(added,sub),true,true))
        assertEquals("—",formattedArchiveMinute("unknown"))
    }

    @Test fun halftimeAndEventScoresNeverGuessMissingOrConflictingScores() {
        fun team(total:Int,vararg segments:Int)=JSONObject().put("score",total)
            .put("linescores",JSONArray().apply{segments.forEach{put(JSONObject().put("displayValue",it))}})
        assertEquals(ScoreSides("2","0"),verifiedArchiveHalfScore(team(3,2,1),team(0,0,0)))
        assertNull(verifiedArchiveHalfScore(team(3,2,0),team(0,0,0)))
        assertNull(verifiedArchiveHalfScore(team(3,2,0,1),team(0,0,0,0)))
        val valid=event("goal","51'","هدف",true,2,ScoreSides("3","0"))
        assertEquals(ScoreSides("3","0"),archiveGoalScore(valid,ScoreSides("3","0")))
        assertNull(archiveGoalScore(valid.copy(eventScore=null),ScoreSides("3","0")))
        assertNull(archiveGoalScore(valid,ScoreSides("0","3")))
    }
}
