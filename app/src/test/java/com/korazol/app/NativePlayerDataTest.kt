package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativePlayerDataTest {
    private val id="315530"
    private val ref=Player("Dango Ouattara","11","","F",athleteId=id)
    private fun facts()=JSONObject().put("athlete",JSONObject(mapOf(
        "id" to id,"type" to "soccer","displayName" to ref.name,"fullName" to ref.name,"age" to 24,
        "position" to JSONObject(mapOf("displayName" to "Forward")),"jersey" to "11",
        "displayDOB" to "2/11/2002","displayHeight" to "5' 10\"","displayWeight" to "157 lbs",
        "citizenship" to "Burkina Faso","team" to JSONObject(mapOf("id" to "337","displayName" to "Brentford"))
    )))
    private val clubs=listOf(NativeCareerClub("273","Lorient","2020-2023",false),NativeCareerClub("349","AFC Bournemouth","2022-2025",false),
        NativeCareerClub("337","Brentford","2025-CURRENT",false))
    private fun idRef(kind:String,id:String)=JSONObject(mapOf("\$ref" to "http://sports.core.api.espn.com/v2/sports/soccer/leagues/eng.1/seasons/2025/$kind/$id?lang=en"))
    private fun move(date:String,from:String,to:String,who:String=id)=JSONObject(mapOf("date" to date,"from" to idRef("teams",from),"to" to idRef("teams",to),
        "athlete" to idRef("athletes",who),"type" to "Undisclosed","displayAmount" to "Undisclosed"))
    @Test fun verifiedBioAndPhysicalDataTiedToIdentity() {
        val f=parsePlayerFacts(ref,id,facts())!!
        assertEquals(24,f.age)
        assertEquals("2002-02-11",f.birth)
        assertEquals(178,f.heightCm)
        assertEquals(71,f.weightKg)
        assertEquals("11",f.shirt)
        assertNull(parsePlayerFacts(ref.copy(name="Other player"),id,facts()))
        assertNull(parsePlayerFacts(ref,"123",facts()))
    }
    @Test fun latestTransferUsesEntityIdsNotCareerSeasonsAndRejectsOtherAthletes() {
        val doc=JSONObject().put("pageCount",1).put("items",JSONArray()
            .put(move("2023-01-20T08:00Z","273","349"))
            .put(move("2025-08-16T07:00Z","349","337"))
            .put(move("2026-08-16T07:00Z","349","337","1")))
        val now=nativeInstant("2026-12-19T16:00Z")!!.time
        val found=parseLatestPlayerTransfer(id,doc,clubs,parsePlayerFacts(ref,id,facts()),now)!!
        assertEquals("2025-08-16",found.date)
        assertEquals("AFC Bournemouth",found.from)
        assertEquals("Brentford",found.to)
        assertNull(parseLatestPlayerTransfer(id,doc,clubs.filter{it.id!="337"},null,now))
        assertNull(parseLatestPlayerTransfer(id,doc.put("pageCount",2),clubs,null,now))
    }
    @Test fun nationalityNeverGeneratesANationalTeam() {
        val history=JSONObject().put("teamHistory",JSONArray()
            .put(JSONObject("""{"id":"337","displayName":"Brentford","logo":"https://a.espncdn.com/i/teamlogos/soccer/500/337.png"}"""))
            .put(JSONObject("""{"id":"2845","displayName":"Burkina Faso","logo":"https://a.espncdn.com/i/teamlogos/countries/500/bka.png"}""")))
        val list=parsePlayerHistory(history)
        assertEquals(listOf("Burkina Faso"),list.filter{it.national}.map{it.name})
        assertTrue(parsePlayerHistory(JSONObject()).isEmpty())
    }
}
