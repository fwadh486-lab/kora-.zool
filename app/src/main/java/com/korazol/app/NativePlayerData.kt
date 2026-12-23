package com.korazol.app

import org.json.JSONObject
import org.json.JSONArray
import java.net.URI
import java.text.Normalizer
import java.util.Locale

internal data class NativePlayerRef(val player:Player,val team:NativeTeamRef)
internal data class NativePlayerStat(val label:String,val value:String)
internal data class NativeCareerClub(val id:String,val name:String,val seasons:String,val national:Boolean)
internal data class NativeTransfer(val date:String,val from:String,val to:String,val type:String,val amount:String)

internal data class NativePlayerFacts(
    val fullName:String,val club:String,val clubId:String,val position:String,val shirt:String,val birthplace:String,
    val citizenship:String,val age:Int?,val birth:String,val heightCm:Int?,val weightKg:Int?,
    val photo:String,val season:String,val stats:List<NativePlayerStat>,val foot:String?=null
)
internal data class NativePlayerInfo(val facts:NativePlayerFacts?,val history:List<NativeCareerClub>,val latestTransfer:NativeTransfer?,val athleteId:String="")

private val athleteIdPattern=Regex("[0-9]{1,12}")
private val safeLeaguePattern=Regex("[a-z0-9]+(?:[._-][a-z0-9]+)*")
private val knownTransactionTypes=setOf("free","free transfer","transfer","transfer fee","undisclosed","loan","loan return","end of loan","signed")

internal fun validPlayerId(id:String)=id.takeIf(athleteIdPattern::matches)
internal fun validPlayerLeague(code:String)=code.takeIf{it.length<=50 && safeLeaguePattern.matches(it)}

internal fun playerNameKey(value:String):String=Normalizer.normalize(value,Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"),"").lowercase(Locale.ROOT).filter{it.isLetterOrDigit()}
private fun JSONObject.attr(key:String)=optString(key,"").trim().takeIf{it.isNotEmpty() && it!="null" && it.length<=150}.orEmpty()
private fun JSONArray?.entries():List<JSONObject> = if(this==null) emptyList() else (0 until length().coerceAtMost(250)).mapNotNull(::optJSONObject)

internal fun parsePlayerFacts(expected:Player,id:String,doc:JSONObject?):NativePlayerFacts? {
    if(validPlayerId(id)==null || doc==null) return null
    val a=doc.optJSONObject("athlete")?:return null
    if(a.attr("id")!=id || a.attr("type")!="soccer")return null
    val first=a.attr("displayName"); val full=a.attr("fullName")
    if(expected.name.isBlank() || listOf(first,full).none{playerNameKey(it)==playerNameKey(expected.name)}) return null
    val team=a.optJSONObject("team")
    val position=a.optJSONObject("position")?.attr("displayName").orEmpty()
    val photo=nativePortraitUrl(a.optJSONObject("headshot")?.attr("href").orEmpty(),id)
    val inches=Regex("^([3-7])'\\s*([0-9]{1,2})\"?$").matchEntire(a.attr("displayHeight"))
    val cm=inches?.let { ((it.groupValues[1].toInt()*12+it.groupValues[2].toInt())*2.54+.5).toInt() }?.takeIf{it in 145..220}
    val pounds=Regex("^([0-9]{2,3}) lbs$").matchEntire(a.attr("displayWeight"))?.groupValues?.get(1)?.toIntOrNull()
    val kg=pounds?.let{(it*.45359237+.5).toInt()}?.takeIf{it in 35..160}
    val dob=a.attr("displayDOB").split('/')
    val date=if(dob.size==3 && dob.all{it.all(Char::isDigit)}) {
        val candidate=dob[2]+"-"+dob[0].padStart(2,'0')+"-"+dob[1].padStart(2,'0')
        candidate.takeIf{nativeInstant(it+"T00:00Z")!=null && it.length==10}.orEmpty()
    } else ""
    val summary=a.optJSONObject("statsSummary")
    val label=mapOf("starts-subIns" to "أساسي (بديل)","totalGoals" to "الأهداف",
        "goalAssists" to "التمريرات الحاسمة","totalShots" to "التسديدات","saves" to "التصديات")
    val stats=summary?.optJSONArray("statistics").entries().mapNotNull{row->
        val name=label[row.attr("name")] ?: return@mapNotNull null
        val v=row.attr("displayValue").takeIf{it.matches(Regex("[0-9]+(?:\\s*\\([0-9]+\\))?"))}?:return@mapNotNull null
        NativePlayerStat(name,v)
    }.distinctBy{it.label}
    val birthPlace=a.optJSONObject("birthPlace")
    return NativePlayerFacts(full.ifEmpty{first},team?.attr("displayName").orEmpty(),team?.attr("id").orEmpty(),
        position,a.attr("jersey").takeIf{it.matches(Regex("[0-9]{1,3}"))}.orEmpty(),
        listOfNotNull(birthPlace?.attr("city"),birthPlace?.attr("country")).filter{it.isNotBlank()}.joinToString(", "),
        a.attr("citizenship"),a.optInt("age",-1).takeIf{it in 14..70},date,cm,kg,photo,summary?.attr("displayName").orEmpty(),stats,
        when(a.attr("preferredFoot").lowercase(Locale.ROOT)) {
            "left" -> "Left"
            "right" -> "Right"
            "both" -> "Both"
            else -> null
        })
}

internal fun parsePlayerHistory(doc:JSONObject?):List<NativeCareerClub> =
    doc?.optJSONArray("teamHistory").entries().mapNotNull { club ->
        val id=club.attr("id").takeIf(athleteIdPattern::matches) ?: return@mapNotNull null
        val name=club.attr("displayName").takeIf{it.isNotBlank()}?:return@mapNotNull null
        val logo=runCatching{ URI(club.attr("logo")) }.getOrNull()
        val national=logo?.scheme=="https" && logo.host=="a.espncdn.com" &&
            logo.path.startsWith("/i/teamlogos/countries/")
        NativeCareerClub(id,name,club.attr("seasons"),national)
    }.distinctBy{it.id}

private fun refId(value:String,kind:String):String?=try {
    // Interpret only public ESPN references as identifiers. Never follow the supplied URL.
    val u=URI(value)
    if(u.host!="sports.core.api.espn.com" || u.scheme !in setOf("http","https") || u.userInfo!=null) null
    else Regex("/v2/sports/soccer/(?:leagues/[a-z0-9._-]+/seasons/[0-9]{4}/)?$kind/([0-9]{1,12})")
        .matchEntire(u.path)?.groupValues?.get(1)
} catch(_:Exception){ null }

internal fun parseLatestPlayerTransfer(id:String,doc:JSONObject?,history:List<NativeCareerClub>,
    facts:NativePlayerFacts?,now:Long):NativeTransfer? {
    if(validPlayerId(id)==null || doc==null || doc.optInt("pageCount",1)>1) return null
    val teamNames=history.filter{!it.national}.associate{it.id to it.name}.toMutableMap()
    if(facts!=null && validPlayerId(facts.clubId)!=null && facts.club.isNotBlank()) teamNames[facts.clubId]=facts.club
    val candidate=doc.optJSONArray("items").entries().mapNotNull { row ->
        if(refId(row.optJSONObject("athlete")?.attr("\$ref").orEmpty(),"athletes")!=id) return@mapNotNull null
        val date=nativeInstant(row.attr("date")) ?: return@mapNotNull null
        if(date.time>now) return@mapNotNull null
        val from=refId(row.optJSONObject("from")?.attr("\$ref").orEmpty(),"teams") ?: return@mapNotNull null
        val to=refId(row.optJSONObject("to")?.attr("\$ref").orEmpty(),"teams") ?: return@mapNotNull null
        val type=row.attr("type")
        if(from==to || type.lowercase(Locale.ROOT) !in knownTransactionTypes) return@mapNotNull null
        Triple(date.time,from to to,row)
    }.maxByOrNull{it.first} ?: return null
    // Select the latest before resolving names: don't backfill an older move as if it were latest.
    val from=teamNames[candidate.second.first] ?: return null
    val to=teamNames[candidate.second.second] ?: return null
    return NativeTransfer(utcFeedDay(candidate.first),from,to,candidate.third.attr("type"),candidate.third.attr("displayAmount"))
}

// Club schedule only: it is not evidence the athlete will play in the fixture.
internal fun upcomingPlayerClubFixtures(team:NativeTeamRef,matches:List<Match>,now:Long):List<Match> =
    matches.asSequence().filter{it.phase=="upcoming" && matchedTeamSide(team,it)!=null}
        .mapNotNull{m -> nativeInstant(m.date)?.time?.takeIf{it>=now}?.let{it to m}}
        .sortedBy{it.first}.map{it.second}.distinctBy{Triple(it.provider,it.code,it.id)}.take(5).toList()
