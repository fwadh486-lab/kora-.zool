package com.korazol.app

import org.json.JSONObject
import org.json.JSONArray
import java.net.URI
import java.net.HttpURLConnection
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal data class TeamProfileFact(val founded:Int,val home:String,val coachAr:String,val coachEn:String,
    val appointment:String,val source:String)
internal data class TeamSeasonLine(val ref:NativeTeamRef,val rank:Int,val played:Int,val points:Int?,val gf:Int?,val ga:Int?,val diff:Int?)
internal data class TeamLeader(val player:NativeSquadPlayer,val count:Int)
internal data class TeamDashboard(
    val league:String="",val season:String="",val stadium:String="",val country:String="",val averageAge:Double?=null,
    val table:List<TeamSeasonLine> = emptyList(),val goals:List<TeamLeader> = emptyList(),
    val assists:List<TeamLeader> = emptyList(),val profile:TeamProfileFact?=null
)

private fun JSONArray?.rows(limit:Int=300):List<JSONObject> =
    if(this==null) emptyList() else (0 until length().coerceAtMost(limit)).mapNotNull(::optJSONObject)
private fun JSONObject.txt(key:String):String =
    optString(key,"").replace(Regex("[\\p{Cc}\\p{Cf}]")," ").trim().take(150).takeUnless{it=="null"}.orEmpty()
private fun JSONObject.statNumber():Int? =
    optDouble("value").takeIf { it.isFinite() && it in -999.0..999.0 && it==it.toInt().toDouble() }?.toInt()
        ?: txt("displayValue").toIntOrNull()?.takeIf { it in -999..999 }

internal fun teamDashboardFacts(team:NativeTeamRef, id:String?):TeamProfileFact? {
    val key=playerNameKey(arTeam(team.name))
    if(id=="83" && key in setOf("برشلونة","barcelona","fcbarcelona")) return TeamProfileFact(1899,
        "Barcelona","هانز فليك","Hansi Flick","2024-05-29",
        "https://www.fcbarcelona.com/en/futbol/primer-equipo/staff/4030694/hansi-flick")
    if(id=="86" && key in setOf("ريالمدريد","realmadrid")) return TeamProfileFact(1902,
        "Madrid","جوزيه مورينيو","José Mourinho","2026-06-11",
        "https://www.realmadrid.com/en-US/news/club/latest-news/comunicado-oficial-mourinho-11-06-2026")
    return null
}

internal fun parseTeamSeasonBoard(doc:JSONObject?, team:NativeTeamRef, canonicalId:String?):List<TeamSeasonLine> {
    if(doc==null) return emptyList()
    val groups=mutableListOf<List<TeamSeasonLine>>()
    fun walk(node:JSONObject, depth:Int) {
        if(depth>4 || groups.size>=40)return
        val rows=node.optJSONObject("standings")?.optJSONArray("entries").rows().mapNotNull { row ->
            val club=row.optJSONObject("team") ?: return@mapNotNull null
            val name=club.txt("displayName").takeIf{it.isNotBlank()} ?: return@mapNotNull null
            val crest=club.optJSONArray("logos").rows(5).firstOrNull()?.txt("href").orEmpty()
            val stats=row.optJSONArray("stats").rows(80).associateBy{it.txt("name")}
            fun number(n:String)=stats[n]?.statNumber()
            val rank=number("rank")?.takeIf{it in 1..200} ?: return@mapNotNull null
            val played=number("gamesPlayed")?.takeIf{it in 0..150} ?: return@mapNotNull null
            val ref=NativeTeamRef(name,crest,team.league)
            val id=club.txt("id")
            Pair(id,TeamSeasonLine(ref,rank,played,number("points"),number("pointsFor")?.takeIf{it>=0},
                number("pointsAgainst")?.takeIf{it>=0},number("pointDifferential")))
        }
        if(rows.any{ (id,line) -> (canonicalId==null||canonicalId==id) &&
                isNativeTeam(team.copy(crest=""),line.ref.name,"",team.league) }) groups+=rows.map{it.second}.sortedBy{it.rank}
        node.optJSONArray("children").rows(40).forEach{walk(it,depth+1)}
    }
    walk(doc,0)
    return groups.singleOrNull().orEmpty()
}

internal fun verifiedTeamSquadAverage(doc:JSONObject?, squad:List<NativeSquadPlayer>):Double? {
    if(squad.size<11)return null
    val ids=squad.map{it.id}.toSet()
    val ages=doc?.optJSONArray("athletes").rows().filter{it.txt("id") in ids}.distinctBy{it.txt("id")}
        .mapNotNull{it.optInt("age",-1).takeIf{a->a in 15..55}}
    return if(ages.size>=11 && ages.size*4>=squad.size*3) ages.average() else null
}

internal fun verifiedTeamLeaders(doc:JSONObject?, squad:List<NativeSquadPlayer>,league:String,year:Int,id:String,
    category:String):List<TeamLeader> {
    val byId=squad.associateBy{it.id}
    val standings=doc?.optJSONArray("categories").rows(40).firstOrNull{it.txt("name")==category} ?:return emptyList()
    fun exactId(ref:String, path:String):String? {
        val url=runCatching{URI(ref)}.getOrNull()?:return null
        if(url.scheme !in setOf("https","http") || url.host!="sports.core.api.espn.com" || url.userInfo!=null)return null
        return url.path.removePrefix(path).takeIf{url.path.startsWith(path) && validPlayerId(it)!=null}
    }
    val root="/v2/sports/soccer/leagues/$league/seasons/$year"
    return standings.optJSONArray("leaders").rows(60).mapNotNull { row ->
        val teamId=exactId(row.optJSONObject("team")?.txt("\$ref").orEmpty(),"$root/teams/")
        if(teamId!=id)return@mapNotNull null
        val athleteId=exactId(row.optJSONObject("athlete")?.txt("\$ref").orEmpty(),"$root/athletes/")
        val person=byId[athleteId]?:return@mapNotNull null
        val count=row.statNumber()?.takeIf{it in 1..300}?:return@mapNotNull null
        TeamLeader(person,count)
    }.distinctBy{it.player.id}.sortedByDescending{it.count}
}

internal suspend fun fetchTeamDashboard(team:NativeTeamRef,id:String?,doc:JSONObject?,roster:JSONObject?,
    squad:List<NativeSquadPlayer>):TeamDashboard {
    val profile=teamDashboardFacts(team,id)
    val year=(doc?.optJSONObject("season")?.optInt("year",-1) ?: -1).takeIf{it in 2000..2100}
        ?: roster?.optJSONObject("season")?.optInt("year",-1)?.takeIf{it in 2000..2100}
    val season=doc?.optJSONObject("season")?.txt("displayName").orEmpty()
    val fallback=TeamDashboard(league=team.league,season=season,table=parseTeamSeasonBoard(doc,team,id),
        averageAge=verifiedTeamSquadAverage(roster,squad),profile=profile)
    if(id==null||year==null || validPlayerLeague(team.league)==null)return fallback
    val host="sports.core.api.espn.com"
    val corePath="/v2/sports/soccer/leagues/${team.league}/seasons/$year"
    return coroutineScope {
        val clubRequest=async{requestPublicSoccerJson(host,"$corePath/teams/$id")}
        val leadersRequest=async{
            if(squad.isEmpty())null else requestPublicSoccerJson(host,"$corePath/types/1/teams/$id/leaders")
        }
        val club=clubRequest.await()?.takeIf {
            it.txt("id")==id && isNativeTeam(team.copy(crest=""),it.txt("displayName"),"",team.league)
        }
        val venue=club?.optJSONObject("venue")
        val declaredLeague=runCatching{URI(club?.optJSONObject("defaultLeague")?.txt("\$ref").orEmpty())}.getOrNull()
        val actualLeague=declaredLeague?.takeIf{it.host=="sports.core.api.espn.com"}
            ?.path?.removePrefix("/v2/sports/soccer/leagues/")?.takeIf { it in boardLeagues }
            ?: team.league
        val primary=if(actualLeague!=team.league) requestPublicSoccerJson(
            "site.api.espn.com","/apis/v2/sports/soccer/$actualLeague/standings") else doc
        val base=if(actualLeague!=team.league && primary!=null) fallback.copy(league=actualLeague,
            table=parseTeamSeasonBoard(primary,team.copy(league=actualLeague),id),
            season=primary.optJSONObject("season")?.txt("displayName").orEmpty()) else fallback
        val lead=leadersRequest.await()
        val assists=verifiedTeamLeaders(lead,squad,team.league,year,id,"assistsLeaders").ifEmpty{
            verifiedTeamLeaders(lead,squad,team.league,year,id,"goalAssistsLeaders")
        }
        // Do not put non-domestic leader counts under the domestic competition title.
        val primaryLeaders=if(base.league!=team.league && squad.isNotEmpty())
            requestPublicSoccerJson(host,"/v2/sports/soccer/leagues/${base.league}/seasons/$year/types/1/teams/$id/leaders")
            else lead
        base.copy(stadium=venue?.txt("fullName").orEmpty(), country=venue?.optJSONObject("address")?.txt("country").orEmpty(),
            goals=verifiedTeamLeaders(primaryLeaders,squad,base.league,year,id,"goalsLeaders"),
            assists=if(base.league==team.league) assists else verifiedTeamLeaders(primaryLeaders,squad,base.league,year,id,"assistsLeaders"))
    }
}

internal data class LeagueTeamMove(val date:String,val player:String,val otherClub:String,val type:String,val incoming:Boolean)
internal data class LeagueTeamMoves(val source:String,val entries:List<LeagueTeamMove>)
private val clubMarket = mapOf("برشلونة" to "fc-barcelona", "ريالمدريد" to "real-madrid",
    "barcelona" to "fc-barcelona","fcbarcelona" to "fc-barcelona","realmadrid" to "real-madrid")

internal fun leagueTeamMarket(team:NativeTeamRef):String? =
    clubMarket[playerNameKey(arTeam(team.name))]?.let { slug -> "https://www.laliga.com/en-US/clubs/$slug/transfers" }

private val trTag=Regex("<tr\\b[^>]*>(.*?)</tr>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL))
private val tdTag=Regex("<td\\b[^>]*>(.*?)</td>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL))
private val htmlTag=Regex("<[^<>]*>")
private fun tableText(s:String)=s.replace(htmlTag,"").replace("&amp;","&").replace("&nbsp;"," ")
    .replace("&#x27;","'").replace("&#39;","'").replace("&quot;","\"")
    .replace(Regex("\\s+")," ").trim().take(110)

internal fun parseLeagueTeamMoves(html:String,team:NativeTeamRef,today:String):List<LeagueTeamMove> {
    if(html.length>2_000_000)return emptyList()
    val accepted=if(leagueTeamMarket(team)?.contains("/fc-barcelona/")==true) setOf("fcbarcelona","barcelona")
        else if(leagueTeamMarket(team)?.contains("/real-madrid/")==true) setOf("realmadrid") else emptySet()
    if(accepted.isEmpty())return emptyList()
    return trTag.findAll(html).take(500).mapNotNull { row ->
        val cells=tdTag.findAll(row.groupValues[1]).map { tableText(it.groupValues[1]) }.toList()
        if(cells.size!=7)return@mapNotNull null
        val date=cells[0].split("/")
        if(date.size!=3 || date[0].length!=2 || date[1].length!=2 || date[2].length!=4)return@mapNotNull null
        val iso= "${date[2]}-${date[1]}-${date[0]}"
        if(nativeInstant("${iso}T00:00Z")==null || iso>today)return@mapNotNull null
        val name=cells[3].takeIf{it.isNotBlank()} ?:return@mapNotNull null
        val destination=playerNameKey(cells[4]) in accepted
        val origin=playerNameKey(cells[5]) in accepted
        if(destination==origin)return@mapNotNull null
        val other=cells[if(destination)5 else 4].takeIf{it.isNotBlank()} ?:return@mapNotNull null
        val type=cells[6].takeIf{it.lowercase(Locale.ROOT) in setOf("transfer","free","loan","loan return","clause payment","end of loan")}?:return@mapNotNull null
        LeagueTeamMove(iso,name,other,type,destination)
    }.distinctBy{listOf(it.date,it.player,it.otherClub,it.incoming.toString())}.sortedByDescending{it.date}.take(30).toList()
}

internal suspend fun fetchLeagueTeamMoves(team:NativeTeamRef):LeagueTeamMoves? = withContext(Dispatchers.IO) {
    val source=leagueTeamMarket(team) ?:return@withContext null
    val c=try { URI(source).toURL().openConnection() as HttpURLConnection } catch(_:Exception){return@withContext null}
    try {
        c.instanceFollowRedirects=false
        c.connectTimeout=5000;c.readTimeout=6500
        c.setRequestProperty("Accept","text/html")
        if(c.responseCode!=200)return@withContext null
        val body=c.inputStream.bufferedReader().use{r->
            val buf=CharArray(4096);val text=StringBuilder()
            while(true){val n=r.read(buf);if(n<0)break;if(text.length+n>2_000_000)return@withContext null;text.append(buf,0,n)}
            text.toString()
        }
        val ymd=utcFeedDay(System.currentTimeMillis())
        val date=if(ymd.contains('-')) ymd else ymd.take(4)+"-"+ymd.substring(4,6)+"-"+ymd.takeLast(2)
        LeagueTeamMoves(source,parseLeagueTeamMoves(body,team,date))
    } catch(e:CancellationException){throw e} catch(_:Exception){null}
    finally {c.disconnect()}
}
