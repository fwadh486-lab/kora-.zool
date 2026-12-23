package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativeWebFeedTest {
    private val day="2026-12-19"
    private val now=checkNotNull(nativeInstant("${day}T16:25:00Z")).time
    private val kickoff="${day}T15:30:00+00:00"
    private val leagues=mapOf("sud.1" to "الدوري السوداني")
    private fun row()=JSONObject(mapOf("id" to "ss:test1","slug" to "blue-v-red","home" to "Blue Club",
        "away" to "Red Club","date" to kickoff,"league" to "sd","phase" to "live","live" to true,
        "status" to "2H","minute" to 61,"homeScore" to 2,"awayScore" to 0,"score" to "2 - 0"))
    private fun feed()=JSONObject(mapOf("date" to day,"updated" to "${day}T16:24:00Z","stale" to false,"partial" to false))
        .put("matches",JSONArray().put(row()))
    @Test fun freshSudanMatchAndCorrectScoreSides() {
        val b=checkNotNull(parseNativeWebBoard(feed(),day,now,leagues))
        val m=b.rows.single()
        assertTrue(b.fresh)
        assertEquals("sud.1",m.code)
        assertEquals("live",m.phase)
        assertEquals(ScoreSides("2","0"),scoreSides(m.score))
        assertEquals("blue-v-red",m.sourceSlug)
        assertEquals(61,m.minute)
    }
    @Test fun saudiSuperCupIsSeparateFromRoshnAndHasMatchDetails() {
        val cup = row().put("league","sasc").put("home","Al Nassr").put("away","Al Kholood")
        val data = feed().put("matches",JSONArray().put(cup))
        val m = checkNotNull(parseNativeWebBoard(data,day,now,boardLeagues)).rows.single()
        assertEquals("ksa.super_cup",m.code)
        assertEquals("كأس السوبر السعودي",m.league)
        assertEquals("live",m.phase)
        assertNotNull(parseNativeWebDetails(m,cup))
        assertEquals(listOf("sa","sasc"),competitionPushCodes(setOf("ksa.1","ksa.super_cup")))
    }
    @Test fun staleOrCachedLiveDataIsNotPresentedAsLive() {
        assertTrue(parseNativeWebBoard(feed(),day,now+600_000,leagues)!!.rows.isEmpty())
        assertTrue(parseNativeWebBoard(feed().put("stale",true),day,now,leagues)!!.rows.isEmpty())
        assertTrue(parseNativeWebBoard(feed(),day,now,leagues,false)!!.rows.isEmpty())
        assertNull(parseNativeWebBoard(feed(),"2026-12-20",now,leagues))
        val past=row().put("phase","upcoming").put("status","NS").put("live",false)
        assertTrue(parseNativeWebBoard(feed().put("matches",JSONArray().put(past)),day,now,leagues)!!.rows.isEmpty())
    }
    @Test fun exactDetailsDontAcceptAnOppositeSideAnInventedGoalOrAWrongFixture() {
        val m=checkNotNull(parseNativeWebBoard(feed(),day,now,leagues)).rows.single()
        fun goal(team:String,side:String,score:String,minute:Int)=JSONObject(mapOf("type" to "Goal","team" to team,"side" to side,
            "score" to score,"minute" to minute,"player" to "Sample Player"))
        val events=JSONArray().put(goal(m.home,"away","0 - 1",9)).put(goal(m.home,"home","1 - 0",11))
            .put(goal(m.away,"away","2 - 0",15)).put(goal(m.home,"home","2 - 0",18)).put(goal(m.home,"home","3 - 0",21))
        val d=row().put("events",events)
        val verified=checkNotNull(parseNativeWebDetails(m,d))
        assertEquals(listOf("11'","18'"),verified.moments.map{it.minute})
        assertTrue(verified.moments.all{it.home})
        assertNull(parseNativeWebDetails(m,JSONObject(d.toString()).put("id","ss:other1")))
        assertNull(parseNativeWebDetails(m,JSONObject(d.toString()).put("home",m.away).put("away",m.home)))
        assertNull(parseNativeWebDetails(m,JSONObject(d.toString()).put("date","${day}T15:32:00Z")))
    }
    @Test fun verifiedDetailsKeepAssistAndExactLineupPortraitOnly() {
        val m=checkNotNull(parseNativeWebBoard(feed(),day,now,leagues)).rows.single()
        val event=JSONObject(mapOf("type" to "Goal","team" to m.home,"side" to "home","minute" to 11,"score" to "1 - 0","player" to "Scorer","assist" to "Creator"))
        val url="https://img.thesports.com/football/player/exact.png"
        val xi=JSONArray()
        repeat(11){ n->xi.put(JSONObject(mapOf("name" to "Player $n","number" to n+1,"photo" to if(n==0) url else "https://img.thesports.com/football/team/wrong.png"))) }
        val data=row().put("events",JSONArray().put(event)).put("verifiedLineups",JSONArray().put(JSONObject(mapOf("side" to "home","team" to m.home,"players" to xi))))
        val detail=checkNotNull(parseNativeWebDetails(m,data))
        assertEquals("Creator",detail.moments.single().assist)
        assertEquals(url,detail.homeXI.first().portrait)
        assertTrue(detail.homeXI.drop(1).all{it.portrait.isBlank()})
        assertEquals("",verifiedWorkerPortrait("https://img.thesports.com.example.com/football/player/exact.png"))
        assertEquals("",verifiedWorkerPortrait("https://img.thesports.com/football/player/exact.png?unsafe=1"))
        assertEquals("ksa.1",rosterLeague("ksa.super_cup"))
    }
}
