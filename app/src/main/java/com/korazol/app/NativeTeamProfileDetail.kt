package com.korazol.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

internal data class NativeSquadPlayer(val id:String,val name:String,val shirt:String,val position:String,val positionGroup:String,val photo:String)
internal data class NativeTeamRank(val rank:Int,val group:String,val points:Int?,val played:Int?)
internal data class NativeTeamDetail(val rank:NativeTeamRank?=null,val squad:List<NativeSquadPlayer> = emptyList(),val loading:Boolean=true,val dashboard:TeamDashboard=TeamDashboard())
private fun JSONArray?.objects():List<JSONObject> = if(this==null) emptyList() else (0 until length().coerceAtMost(300)).mapNotNull(::optJSONObject)
private fun JSONObject.field(k:String):String = optString(k, "").trim().takeUnless{it.equals("null",true)}.orEmpty().take(180)
private fun JSONObject.whole(k:String):Int? = optDouble(k).let { v -> v.toInt().takeIf { v.isFinite() && v==it.toDouble() } }
private val teamIdPattern=Regex("[0-9]{1,12}")
private val crestIdPattern=Regex("/i/teamlogos/soccer/(?:[0-9]+(?:-dark)?/)?([0-9]{1,12})\\.png")
internal fun espnNativeCrestId(crest:String):String? = try {
    val link=URI(crest)
    if(link.scheme=="https" && link.host=="a.espncdn.com") crestIdPattern.matchEntire(link.path)?.groupValues?.get(1) else null
} catch (_:Exception) { null }

internal data class NativeStandingIdentity(val id:String,val rank:NativeTeamRank?)
internal fun nativeStandingIdentity(doc:JSONObject?, team:NativeTeamRef):NativeStandingIdentity? {
    if(doc==null) return null
    val crestId=espnNativeCrestId(team.crest)
    val groups=mutableListOf<Pair<String,JSONArray?>>()
    fun visit(node:JSONObject,group:String,depth:Int) {
        if(depth>5 || groups.size>40) return
        node.optJSONObject("standings")?.let { groups += group to it.optJSONArray("entries") }
        node.optJSONArray("children").objects().forEach { visit(it,it.field("name"),depth+1) }
    }
    visit(doc,"",0)
    return groups.flatMap { (group,entries) -> entries.objects().mapNotNull { row ->
        val club=row.optJSONObject("team") ?: return@mapNotNull null
        val id=club.field("id").takeIf(teamIdPattern::matches) ?: return@mapNotNull null
        if(crestId!=null && crestId!=id) return@mapNotNull null
        // The same ESPN numeric id can have differently sized or dark crests.
        if(listOf("displayName","shortDisplayName","name").none{isNativeTeam(team.copy(crest=""),club.field(it),"",team.league)}) return@mapNotNull null
        val stats=row.optJSONArray("stats").objects().associateBy{it.field("name")}
        fun stat(key:String)=stats[key]?.let{it.whole("value") ?: it.field("displayValue").toIntOrNull()}
        val rank=stat("rank")?.takeIf{it in 1..200}?.let{NativeTeamRank(it,group,stat("points"),stat("gamesPlayed"))}
        NativeStandingIdentity(id,rank)
    } }.distinct().singleOrNull()
}

internal fun parseNativeTeamSquad(doc:JSONObject?,expectedId:String,team:NativeTeamRef):List<NativeSquadPlayer> {
    val club=doc?.optJSONObject("team") ?: return emptyList()
    if(club.field("id")!=expectedId || listOf("displayName","name","location").none{isNativeTeam(team.copy(crest=""),club.field(it),"",team.league)}) return emptyList()
    val groups=listOf("G","D","M","F","?")
    return doc.optJSONArray("athletes").objects().mapNotNull { player ->
        val id=player.field("id").takeIf(teamIdPattern::matches) ?: return@mapNotNull null
        val name=player.field("displayName").ifBlank{player.field("fullName")}.takeIf{it.isNotBlank()} ?: return@mapNotNull null
        val p=player.optJSONObject("position")
        val group=p?.field("abbreviation")?.takeIf{it in groups} ?: "?"
        val shirt=player.field("jersey").takeIf{it.matches(Regex("[0-9]{1,3}"))}.orEmpty()
        val raw=player.optJSONObject("headshot")?.field("href").orEmpty()
        val photo=nativePortraitUrl(raw,id)
        NativeSquadPlayer(id,name,shirt,p?.field("displayName").orEmpty(),group,photo)
    }.distinctBy{it.id}.sortedWith(compareBy({groups.indexOf(it.positionGroup)},{it.shirt.toIntOrNull() ?: Int.MAX_VALUE},{it.name}))
}

internal suspend fun requestPublicSoccerJson(host:String,path:String):JSONObject? = withContext(Dispatchers.IO) {
    if(host !in setOf("site.api.espn.com","sports.core.api.espn.com") || !path.startsWith("/") || path.startsWith("//")) return@withContext null
    val c=try { URI("https://$host$path").toURL().openConnection() as HttpURLConnection } catch(_:Exception){return@withContext null}
    try {
        c.connectTimeout=5000;c.readTimeout=6500;c.instanceFollowRedirects=false
        if(c.responseCode!=200) return@withContext null
        val raw=c.inputStream.bufferedReader().use { reader ->
            val buf=CharArray(4096);val data=StringBuilder()
            while(true){val n=reader.read(buf);if(n<0)break;if(data.length+n>3_000_000) throw IOException("soccer data too large");data.append(buf,0,n)}
            data.toString()
        }
        JSONObject(raw)
    } catch(e:CancellationException){throw e} catch(_:IOException){null} catch(_:org.json.JSONException){null}
    finally{c.disconnect()}
}

// Keep portrait enrichment off the fixture refresh path; one team-level request, never eleven player requests.
internal fun rosterLeague(code:String)=if(code=="ksa.super_cup") "ksa.1" else code
internal suspend fun fetchLineupSquad(team:NativeTeamRef):List<NativeSquadPlayer> {
    val code=validPlayerLeague(rosterLeague(team.league)) ?: return emptyList()
    val id=espnNativeCrestId(team.crest) ?: nativeStandingIdentity(
        requestPublicSoccerJson("site.api.espn.com","/apis/v2/sports/soccer/$code/standings"),team
    )?.id ?: return emptyList()
    val doc=requestPublicSoccerJson("site.api.espn.com","/apis/site/v2/sports/soccer/$code/teams/$id/roster")
    return parseNativeTeamSquad(doc,id,team)
}
internal suspend fun fetchNativeTeamDetail(team:NativeTeamRef,includeDashboard:Boolean=true):NativeTeamDetail {
    val code=validPlayerLeague(team.league) ?: return NativeTeamDetail(loading=false)
    val espnId=espnNativeCrestId(team.crest)
    suspend fun roster(id:String)=requestPublicSoccerJson("site.api.espn.com","/apis/site/v2/sports/soccer/$code/teams/$id/roster")
    return coroutineScope {
        val standings=async{requestPublicSoccerJson("site.api.espn.com","/apis/v2/sports/soccer/$code/standings")}
        val early=espnId?.let{id->async{roster(id)}}
        val tableDoc=standings.await()
        val identity=nativeStandingIdentity(tableDoc,team)
        val id=espnId ?: identity?.id
        val doc=early?.await() ?: if(espnId==null && id!=null) roster(id) else null
        val squad=id?.let{parseNativeTeamSquad(doc,it,team)}.orEmpty()
        NativeTeamDetail(identity?.rank,squad,false,if(includeDashboard)fetchTeamDashboard(team,id,tableDoc,doc,squad) else TeamDashboard())
    }
}

@Composable
internal fun rememberNativeTeamDetail(team:NativeTeamRef):State<NativeTeamDetail> = produceState(NativeTeamDetail(),team) {
    value=NativeTeamDetail()
    value=fetchNativeTeamDetail(team)
}

internal suspend fun fetchNativePlayerInfo(ref:NativePlayerRef): NativePlayerInfo {
    val league=validPlayerLeague(rosterLeague(ref.team.league)) ?: return NativePlayerInfo(null,emptyList(),null)
    val id=validPlayerId(ref.player.athleteId) ?: fetchLineupSquad(ref.team).filter {
        playerNameKey(it.name)==playerNameKey(ref.player.name) &&
            (ref.player.number.isBlank() || it.shirt==ref.player.number)
    }.singleOrNull()?.id ?: return NativePlayerInfo(null,emptyList(),null)
    val profilePath="/apis/common/v3/sports/soccer/$league/athletes/$id"
    return coroutineScope {
        val info=async{
            requestPublicSoccerJson("site.api.espn.com",profilePath)
                ?: requestPublicSoccerJson("site.api.espn.com","/apis/common/v3/sports/soccer/athletes/$id")
        }
        val history=async{requestPublicSoccerJson("site.api.espn.com","$profilePath/bio")}
        val transfers=async{requestPublicSoccerJson("sports.core.api.espn.com","/v2/sports/soccer/athletes/$id/transactions?lang=en&region=us&limit=100")}
        val facts=parsePlayerFacts(ref.player,id,info.await())
        if(facts==null) {
            // If the canonical player didn't verify, don't display other responses.
            history.cancel();transfers.cancel()
            return@coroutineScope NativePlayerInfo(null,emptyList(),null)
        }
        val clubs=parsePlayerHistory(history.await())
        NativePlayerInfo(facts,clubs,parseLatestPlayerTransfer(id,transfers.await(),clubs,facts,System.currentTimeMillis()),id)
    }
}
