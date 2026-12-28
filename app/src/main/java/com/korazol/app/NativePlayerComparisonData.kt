package com.korazol.app

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal data class NativeCompareProfile(
    val id:String,val facts:NativePlayerFacts,val league:String,val crest:String,
    val openPortrait:NativeOpenPortrait?=null
)
internal data class NativeCompareScope(val league:String,val year:Int,val phaseId:String,val season:String,val phase:String)
internal enum class NativeCompareMetric(val category:String,val remote:String,val ar:String,val en:String) {
    GOALS("offensive","totalGoals","الأهداف","Goals"),
    ASSISTS("offensive","goalAssists","صناعة الأهداف","Assists"),
    APPEARANCES("general","appearances","المباريات","Appearances"),
    MINUTES("general","minutes","الدقائق","Minutes"),
    ON_TARGET("offensive","shotsOnTarget","التسديدات على المرمى","Shots on target"),
    SHOTS("offensive","totalShots","إجمالي التسديدات","Total shots")
}
internal data class NativeCompareResult(val scope:NativeCompareScope?,val first:Map<NativeCompareMetric,Int>,val second:Map<NativeCompareMetric,Int>)
private fun JSONObject.str(k:String)=optString(k,"").trim().takeIf{it.isNotBlank()&&!it.equals("null",true)&&it.length<=350}.orEmpty()
private fun JSONArray?.rows():List<JSONObject> = if(this==null) emptyList() else (0 until length().coerceAtMost(250)).mapNotNull(::optJSONObject)
private const val CORE="sports.core.api.espn.com"
private const val SITE="site.api.espn.com"

// Exact source references are evidence of the requested scope, never destinations to follow.
private fun compareRef(raw:String,path:String):Boolean=runCatching{
    val u=URI(raw)
    u.scheme in setOf("http","https") && u.host==CORE && u.port==-1 &&
        u.rawUserInfo==null && u.rawFragment==null && u.rawPath==path
}.getOrDefault(false)
private fun JSONObject.matchesRef(path:String)=compareRef(str("\$ref"),path)
private fun leaguePath(code:String)="/v2/sports/soccer/leagues/$code"
private fun safeCrest(team:JSONObject?):String {
    val checked=team ?: return ""
    val id=checked.str("id").let(::validPlayerId) ?: return ""
    return checked.optJSONArray("logos").rows().map{it.str("href")}.firstOrNull { raw ->
        val u=runCatching{URI(raw)}.getOrNull()
        u?.rawUserInfo==null && u?.rawQuery==null && u?.rawFragment==null && u?.port==-1 && espnNativeCrestId(raw)==id
    }.orEmpty()
}
internal fun parseNativeCompareProfile(ref:NativePlayerRef,id:String,doc:JSONObject?):NativeCompareProfile? {
    val facts=parsePlayerFacts(ref.player,id,doc) ?: return null
    val league=doc?.optJSONObject("league")?.str("slug")?.let(::validPlayerLeague).orEmpty()
    val team=doc?.optJSONObject("athlete")?.optJSONObject("team")
    val known=nativeOpenPortrait(ref.player.copy(athleteId=id),ref.team)?.takeIf {
        it.playerId==id && playerNameKey(ref.team.name)==playerNameKey(facts.club)
    }
    return NativeCompareProfile(id,facts,league,safeCrest(team),known)
}
internal suspend fun fetchNativeCompareProfile(ref:NativePlayerRef):NativeCompareProfile? {
    val league=validPlayerLeague(rosterLeague(ref.team.league)) ?: return null
    val id=validPlayerId(ref.player.athleteId) ?: fetchLineupSquad(ref.team).filter{
        playerNameKey(it.name)==playerNameKey(ref.player.name) &&
            (ref.player.number.isBlank()||it.shirt==ref.player.number)
    }.singleOrNull()?.id ?: return null
    val doc=requestPublicSoccerJson(SITE,"/apis/common/v3/sports/soccer/$league/athletes/$id")
        ?: requestPublicSoccerJson(SITE,"/apis/common/v3/sports/soccer/athletes/$id")
    return parseNativeCompareProfile(ref,id,doc)
}
internal fun parseNativeCompareScope(code:String,doc:JSONObject?,now:Long):NativeCompareScope? {
    if(validPlayerLeague(code)==null||doc==null||!doc.matchesRef(leaguePath(code))) return null
    val season=doc.optJSONObject("season") ?: return null
    val year=season.optInt("year",-1).takeIf{it in 1990..2100} ?: return null
    val seasonPath=leaguePath(code)+"/seasons/$year"
    if(!season.matchesRef(seasonPath)) return null
    val start=nativeInstant(season.str("startDate"))?.time ?: return null
    val end=nativeInstant(season.str("endDate"))?.time ?: return null
    if(now !in start..end || end<=start) return null
    val type=season.optJSONObject("type") ?: return null
    val id=type.str("id").let(::validPlayerId) ?: return null
    if(!type.matchesRef("$seasonPath/types/$id")) return null
    val label=season.str("displayName").takeIf{it.isNotBlank()&&it.length<=100} ?: return null
    val phase=type.str("name").takeIf{it.isNotBlank()&&it.length<=100} ?: return null
    return NativeCompareScope(code,year,id,label,phase)
}
internal fun parseNativeCompareStats(scope:NativeCompareScope,id:String,doc:JSONObject?):Map<NativeCompareMetric,Int> {
    if(validPlayerId(id)==null||doc==null||validPlayerLeague(scope.league)==null||validPlayerId(scope.phaseId)==null)return emptyMap()
    val seasonPath=leaguePath(scope.league)+"/seasons/"+scope.year
    val typePath="$seasonPath/types/"+scope.phaseId
    val requestPath="$typePath/athletes/$id/statistics"
    if(!doc.matchesRef("$requestPath/0") && !doc.matchesRef(requestPath)) return emptyMap()
    if(doc.optJSONObject("season")?.matchesRef(seasonPath)!=true ||
        doc.optJSONObject("athlete")?.matchesRef("$seasonPath/athletes/$id")!=true ||
        doc.optJSONObject("seasonType")?.matchesRef(typePath)!=true) return emptyMap()
    val splits=doc.optJSONObject("splits") ?: return emptyMap()
    if(splits.str("id")!="0"||splits.str("type")!="total") return emptyMap()
    val found=mutableListOf<Pair<NativeCompareMetric,Int>>()
    splits.optJSONArray("categories").rows().forEach{cat->
        val group=cat.str("name")
        cat.optJSONArray("stats").rows().forEach stat@{stat->
            val metric=NativeCompareMetric.values().singleOrNull{it.category==group&&it.remote==stat.str("name")} ?: return@stat
            val v=stat.optDouble("value")
            if(!v.isFinite()||v<0||v>1_000_000||v!=v.toInt().toDouble())return@stat
            // Missing display values and disagreement are not confirmed numbers.
            if(stat.str("displayValue").replace(",","").toIntOrNull()!=v.toInt())return@stat
            found+=metric to v.toInt()
        }
    }
    val result=found.groupBy{it.first}.mapNotNull{(key,rows)->rows.singleOrNull()?.second?.let{key to it}}.toMap()
    // A zero/absent participation record is not evidence to display other zero totals.
    if((result[NativeCompareMetric.APPEARANCES]?:0)<=0)return emptyMap()
    return result
}
internal suspend fun fetchNativeCompareResult(code:String,first:NativeCompareProfile,second:NativeCompareProfile):NativeCompareResult {
    if(validPlayerLeague(code)==null||first.id==second.id) return NativeCompareResult(null,emptyMap(),emptyMap())
    val scope=parseNativeCompareScope(code,requestPublicSoccerJson(CORE,leaguePath(code)),System.currentTimeMillis())
        ?: return NativeCompareResult(null,emptyMap(),emptyMap())
    suspend fun stats(id:String):Map<NativeCompareMetric,Int> {
        val path=leaguePath(code)+"/seasons/"+scope.year+"/types/"+scope.phaseId+"/athletes/$id/statistics"
        return parseNativeCompareStats(scope,id,requestPublicSoccerJson(CORE,path))
    }
    return coroutineScope {
        val a=async{stats(first.id)}
        val b=async{stats(second.id)}
        NativeCompareResult(scope,a.await(),b.await())
    }
}
internal fun parseCompareTeamDirectory(code:String,doc:JSONObject?):List<NativeTeamRef> {
    if(validPlayerLeague(code)==null||doc==null) return emptyList()
    val leagues=doc.optJSONArray("sports").rows().filter{it.str("slug")=="soccer"}.flatMap{it.optJSONArray("leagues").rows()}
    val league=leagues.singleOrNull{it.str("slug")==code} ?: return emptyList()
    return league.optJSONArray("teams").rows().mapNotNull{ row ->
        val team=row.optJSONObject("team") ?: return@mapNotNull null
        if(validPlayerId(team.str("id"))==null)return@mapNotNull null
        val name=team.str("displayName").takeIf{it.isNotBlank()&&it.length<=120} ?: return@mapNotNull null
        NativeTeamRef(name,safeCrest(team),code)
    }.groupBy{playerNameKey(it.name)}.values.mapNotNull{it.distinct().singleOrNull()}
}
internal suspend fun compareTeamDirectory(code:String):List<NativeTeamRef> {
    if(validPlayerLeague(code)==null)return emptyList()
    return parseCompareTeamDirectory(code,requestPublicSoccerJson(SITE,"/apis/site/v2/sports/soccer/$code/teams?limit=200"))
}
internal fun sameCompareSelection(a:NativePlayerRef?,b:NativePlayerRef?):Boolean {
    if(a==null || b==null)return false
    val aId=validPlayerId(a.player.athleteId)
    val bId=validPlayerId(b.player.athleteId)
    if(aId!=null&&bId!=null)return aId==bId
    return playerNameKey(a.player.name)==playerNameKey(b.player.name) &&
        (a.team.name==b.team.name || isNativeTeam(a.team,b.team.name,b.team.crest,b.team.league))
}
internal fun playerCompareScopes(a:NativeCompareProfile,b:NativeCompareProfile,first:NativeTeamRef,second:NativeTeamRef,matches:List<Match>):List<String> {
    val known=boardLeagues.keys
    val codes=linkedSetOf<String>()
    if(a.league.isNotBlank()&&a.league==b.league)codes.add(a.league)
    if(first.league==second.league)codes.add(first.league)
    fun represented(p:NativeCompareProfile,ref:NativeTeamRef)=matches.filter { game ->
        val team=p.facts.club
        if(team.isBlank())return@filter false
        // Profile's verified club identity, exact club name and source ID when available.
        val id=p.facts.clubId
        fun side(n:String,c:String)=playerNameKey(n)==playerNameKey(team) ||
            (validPlayerId(id)!=null&&espnNativeCrestId(c)==id)
        side(game.home,game.homeLogo)||side(game.away,game.awayLogo)
    }.map{it.code}.toSet()+ref.league
    codes.addAll(represented(a,first).intersect(represented(b,second)))
    val european=setOf("esp.1","eng.1","eng.2","ger.1","ita.1","fra.1","ned.1","por.1")
    if(a.league in european&&b.league in european)codes.addAll(listOf("uefa.champions","uefa.europa","uefa.europa.conf"))
    if(a.league in setOf("ksa.1","qat.1")&&b.league in setOf("ksa.1","qat.1")) codes.add("afc.champions")
    if(a.league in setOf("sud.1","rwa.1")&&b.league in setOf("sud.1","rwa.1")) codes.add("caf.champions")
    return codes.filter{it in known && validPlayerLeague(it)!=null}
}
