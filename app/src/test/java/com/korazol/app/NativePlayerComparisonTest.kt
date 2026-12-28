package com.korazol.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NativePlayerComparisonTest {
    private val base="http://sports.core.api.espn.com/v2/sports/soccer/leagues/uefa.champions"
    private val refKey="\$ref"
    private val scope=NativeCompareScope("uefa.champions",2026,"1","2026-27 UEFA Champions League","League Phase")
    private val now=nativeInstant("2026-12-28T12:00Z")!!.time
    private fun leagueDoc()=JSONObject("""{
      "$refKey":"$base?lang=en",
      "season":{"$refKey":"$base/seasons/2026?lang=en","year":2026,
      "displayName":"2026-27 UEFA Champions League","startDate":"2026-07-01T04:00Z","endDate":"2027-07-01T03:59Z",
      "type":{"$refKey":"$base/seasons/2026/types/1?lang=en","name":"League Phase","id":"1"}}
    }""")
    private fun statsDoc(id:String="231388")=JSONObject("""{
      "$refKey":"$base/seasons/2026/types/1/athletes/$id/statistics/0",
      "season":{"$refKey":"$base/seasons/2026"},
      "athlete":{"$refKey":"$base/seasons/2026/athletes/$id"},
      "seasonType":{"$refKey":"$base/seasons/2026/types/1"},
      "splits":{"id":"0","type":"total","categories":[
      {"name":"general","stats":[{"name":"appearances","value":6,"displayValue":"6"},
      {"name":"minutes","value":537,"displayValue":"537"}]},
      {"name":"offensive","stats":[{"name":"totalGoals","value":8,"displayValue":"8"},
      {"name":"goalAssists","value":0,"displayValue":"0"},
      {"name":"shotsOnTarget","value":19,"displayValue":"19"}]}
    ]}}""")
    @Test fun exactLeagueSeasonPhaseAndCurrentDateAreRequired(){
        assertEquals(scope,parseNativeCompareScope("uefa.champions",leagueDoc(),now))
        assertNull(parseNativeCompareScope("eng.1",leagueDoc(),now))
        assertNull(parseNativeCompareScope("uefa.champions",leagueDoc(),nativeInstant("2027-07-02T00:00Z")!!.time))
        val wrong=leagueDoc()
        wrong.getJSONObject("season").getJSONObject("type").put(refKey,"$base/seasons/2026/types/2")
        assertNull(parseNativeCompareScope("uefa.champions",wrong,now))
    }
    @Test fun exactPlayerAndScopeAndDistinctMissingAndZero(){
        val actual=parseNativeCompareStats(scope,"231388",statsDoc())
        assertEquals(6,actual[NativeCompareMetric.APPEARANCES])
        assertEquals(537,actual[NativeCompareMetric.MINUTES])
        assertEquals(8,actual[NativeCompareMetric.GOALS])
        assertEquals(0,actual[NativeCompareMetric.ASSISTS])
        assertEquals(19,actual[NativeCompareMetric.ON_TARGET])
        assertFalse(actual.containsKey(NativeCompareMetric.SHOTS))
        assertTrue(parseNativeCompareStats(scope,"253989",statsDoc()).isEmpty())
        assertTrue(parseNativeCompareStats(scope.copy(year=2025),"231388",statsDoc()).isEmpty())
        assertTrue(parseNativeCompareStats(scope.copy(phaseId="2"),"231388",statsDoc()).isEmpty())
    }
    @Test fun rejectsWrongCompetitionAndNonparticipationAndWrongTotal(){
        val wrong=statsDoc()
        wrong.getJSONObject("season").put(refKey,base.replace("uefa.champions","esp.1")+"/seasons/2026")
        assertTrue(parseNativeCompareStats(scope,"231388",wrong).isEmpty())
        val notPlayed=statsDoc()
        notPlayed.getJSONObject("splits").getJSONArray("categories").getJSONObject(0).getJSONArray("stats")
            .getJSONObject(0).put("value",0).put("displayValue","0")
        assertTrue(parseNativeCompareStats(scope,"231388",notPlayed).isEmpty())
        val notTotal=statsDoc()
        notTotal.getJSONObject("splits").put("type","away")
        assertTrue(parseNativeCompareStats(scope,"231388",notTotal).isEmpty())
    }
    @Test fun rejectsMisleadingDisplayAndDuplicateMetric(){
        val doc=statsDoc()
        val off=doc.getJSONObject("splits").getJSONArray("categories").getJSONObject(1).getJSONArray("stats")
        off.getJSONObject(2).put("displayValue","—")
        off.put(JSONObject("""{"name":"totalGoals","value":9,"displayValue":"9"}"""))
        val out=parseNativeCompareStats(scope,"231388",doc)
        assertNull(out[NativeCompareMetric.ON_TARGET]);assertNull(out[NativeCompareMetric.GOALS])
        assertEquals(0,out[NativeCompareMetric.ASSISTS])
    }
    @Test fun samePlayerCanNotBeComparedAndCrossLeagueNeverDefaultMixed(){
        val madrid=NativeTeamRef("Real Madrid","https://a.espncdn.com/i/teamlogos/soccer/500/86.png","esp.1")
        val city=NativeTeamRef("Manchester City","https://a.espncdn.com/i/teamlogos/soccer/500/382.png","eng.1")
        val mbappe=NativePlayerRef(Player("Kylian Mbappé","9","","F",athleteId="231388"),madrid)
        val haaland=NativePlayerRef(Player("Erling Haaland","9","","F",athleteId="253989"),city)
        assertFalse(sameCompareSelection(mbappe,haaland))
        assertTrue(sameCompareSelection(mbappe,mbappe.copy(team=city)))
        fun facts(name:String,club:String,id:String)=NativePlayerFacts(name,club,id,"F","9","","",null,"",null,null,"","",emptyList())
        val a=NativeCompareProfile("231388",facts("Kylian Mbappé","Real Madrid","86"),"esp.1","")
        val b=NativeCompareProfile("253989",facts("Erling Haaland","Manchester City","382"),"eng.1","")
        val choices=playerCompareScopes(a,b,madrid,city,emptyList())
        assertEquals("uefa.champions",choices.first())
        assertFalse("eng.1" in choices);assertFalse("esp.1" in choices)
    }
    @Test fun teamCrestMustMatchDirectoryId(){
        val doc=JSONObject("""{"sports":[{"slug":"soccer","leagues":[{"slug":"eng.1","teams":[
        {"team":{"id":"382","displayName":"Manchester City","logos":[{"href":"https://a.espncdn.com/i/teamlogos/soccer/500/86.png"},{"href":"https://a.espncdn.com/i/teamlogos/soccer/500/382.png"}]}},
        {"team":{"id":"360","displayName":"Arsenal","logos":[{"href":"https://a.espncdn.com/i/teamlogos/soccer/500/382.png"}]}}
        ]}]}]}""")
        val teams=parseCompareTeamDirectory("eng.1",doc)
        assertEquals(2,teams.size)
        assertTrue(teams.single{it.name=="Manchester City"}.crest.endsWith("/382.png"))
        assertEquals("",teams.single{it.name=="Arsenal"}.crest)
        assertTrue(parseCompareTeamDirectory("esp.1",doc).isEmpty())
    }
}
