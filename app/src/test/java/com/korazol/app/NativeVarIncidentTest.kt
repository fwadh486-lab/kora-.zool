package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativeVarIncidentTest {
    private val match=Match("401879198","الدوري الإنجليزي","eng.1","Nottingham Forest","Everton","","",
        "2026-12-20T14:00Z","STATUS_FIRST_HALF","0 - 0","live")
    private fun item(type:String,text:String,team:String="Nottingham Forest"):JSONObject {
        val p=JSONObject().put("type",JSONObject().put("type",type)).put("text",text)
            .put("clock",JSONObject().put("displayValue","18'")).put("period",JSONObject().put("number",1))
            .put("team",JSONObject().put("displayName",team))
        return JSONObject().put("play",p).put("text",text)
    }
    @Test fun overturnedForestGoalKeepsTheMinuteAndNamedScorerButNoScore() {
        val e=item("deleted-after-review","GOAL OVERTURNED BY VAR: Dan Ndoye (Nottingham Forest) scores but the goal is ruled out after a VAR review.")
        val decision=item("var---referee-decision-cancelled","VAR Decision: No Goal Nottingham Forest 0-0 Everton.")
        val rows=espnVarMoments(match,JSONObject().put("commentary",JSONArray().put(e).put(decision)))
        assertEquals(1,rows.size)
        val row=rows.single()
        assertEquals("18′",row.minute);assertTrue(row.home);assertEquals("Dan Ndoye",row.person)
        assertEquals("هدف ملغى",row.type);assertNull(row.eventScore)
        assertEquals(listOf(ArchiveTimelineEntry.Event(row)),archiveTimeline(rows,false,false))
        assertNull(commentatorGoal(match,row,NativeLanguage.AR))
    }
    @Test fun ambiguousVarDoesNotInventAScoreChange() {
        assertNull(workerVarType("VAR"))
        assertEquals("هدف ملغى",workerVarType("Goal disallowed"))
        assertEquals("مراجعة VAR",workerVarType("VAR review"))
        val e=item("start-delay","Delay in match (Nottingham Forest). VAR checking.")
        val x=espnVarMoments(match,JSONObject().put("commentary",JSONArray().put(e)))
        assertEquals("مراجعة VAR",x.single().type)
        val alien=item("deleted-after-review","GOAL OVERTURNED BY VAR: A Person (Everton) scores.")
        assertTrue(espnVarMoments(match,JSONObject().put("commentary",JSONArray().put(alien))).isEmpty())
    }
}
