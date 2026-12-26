package com.korazol.app

import org.json.JSONObject

internal data class NativeGoalEvent(
    val id:String,val home:Boolean,val minute:String,val homeScore:Int,val awayScore:Int,
    val scorer:String="",val assist:String="",val scorerId:String=""
)
internal data class NativeGoalSide(val name:String,val score:Int,val short:String)
internal data class NativeGoalCard(val line:String,val minute:String,val left:NativeGoalSide,val right:NativeGoalSide,
    val scorer:String,val assist:String,val demo:Boolean,val scoringLeft:Boolean=false,val scoringTeam:String="")
internal data class NativeGoalCopy(val title:String,val compact:String,val expanded:String,val hidden:Boolean,val card:NativeGoalCard?=null,val event:NativeAlertEvent?=null)
private val goalTeamAbbr=mapOf(
    "brentford" to "BRE","برينتفورد" to "BRE","برنتفورد" to "BRE",
    "newcastleunited" to "NEW","newcastle" to "NEW","نيوكاسليونايتد" to "NEW","نيوكاسل" to "NEW",
    "realmadrid" to "RMA","ريالمدريد" to "RMA","barcelona" to "BAR","برشلونة" to "BAR",
    "manchestercity" to "MCI","مانشسترسيتي" to "MCI","manchesterunited" to "MUN","مانشستريونايتد" to "MUN",
    "arsenal" to "ARS","أرسنال" to "ARS","liverpool" to "LIV","ليفربول" to "LIV","chelsea" to "CHE","تشيلسي" to "CHE"
)
private fun goalSide(name:String,show:String,score:Int):NativeGoalSide {
    val short=goalTeamAbbr[playerNameKey(name)] ?: goalTeamAbbr[playerNameKey(show)]
    return NativeGoalSide(show,score,short.orEmpty())
}

private val browserBidi=Regex("[\\u202A-\\u202E\\u2066-\\u2069\\u200E\\u200F]")
private fun goalText(text:String, limit:Int):String = text.replace(browserBidi,"").replace(Regex("[\\p{Cc}\\p{Cf}]")," ")
    .replace(Regex("\\s+")," ").trim().take(limit)
private fun isolate(value:String,rtl:Boolean):String = (if(rtl) "\u2067" else "\u2066")+value+"\u2069"
private val goalMinute=Regex("(?:[1-9][0-9]{0,2})(?:\\+[1-9][0-9]?)?[′']")
internal fun scoreWithNamedSides(home:String,homeScore:Int,away:String,awayScore:Int,rtl:Boolean):String {
    fun pair(name:String,value:Int)=isolate(isolate(goalText(name,72),rtl)+": "+isolate(value.toString(),false),rtl)
    return pair(home,homeScore)+"  ·  "+pair(away,awayScore)
}
internal fun goalNoticeCopy(match:Match,event:NativeGoalEvent,language:NativeLanguage,hide:Boolean,demo:Boolean):NativeGoalCopy {
    val rtl=language.rtl
    val review=if(rtl)"تنبيه تجريبي" else "Test alert"
    if(hide) {
        val title=if(demo) review else if(rtl)"تحديث مباراة" else "Match update"
        val body=if(rtl)"افتح مركز المباراة لعرض التفاصيل." else "Open Match Center for details."
        return NativeGoalCopy(title,body,body,true)
    }
    val home=language.team(match.home); val away=language.team(match.away)
    val clock=event.minute.replace("'","′")
    val team=if(event.home)home else away
    val validClock=clock.takeIf(goalMinute::matches).orEmpty()
    val title=(if(demo)review+" · " else "")+(if(rtl)"⚽ هدف" else "⚽ GOAL")+" · "+team+
        if(validClock.isNotBlank()) "  "+isolate(validClock,false) else ""
    val score=scoreWithNamedSides(home,event.homeScore,away,event.awayScore,rtl)
    val scorer=language.player(goalText(event.scorer,85))
    val assist=language.player(goalText(event.assist,85))
    val who=if(scorer.isBlank()) "" else (if(rtl)"المسجّل: " else "Scorer: ")+scorer
    val helper=if(scorer.isBlank()||assist.isBlank()) "" else (if(rtl)"الصانع: " else "Assist: ")+assist
    val expanded=listOf(score,who,helper).filter(String::isNotBlank).joinToString("\n")
    val compact=listOf(who,helper).filter(String::isNotBlank).joinToString(" · ").ifBlank{score}
    val h=goalSide(match.home,home,event.homeScore)
    val a=goalSide(match.away,away,event.awayScore)
    val line=if(rtl)"هدف · $team" else "GOAL · $team"
    val card=NativeGoalCard(line,validClock,if(rtl)a else h,if(rtl)h else a,scorer,
        assist.takeIf{scorer.isNotBlank()}.orEmpty(),demo,if(rtl)!event.home else event.home,team)
    return NativeGoalCopy(title,compact,expanded,false,card)
}

internal fun verifiedEspnGoalEvents(match:Match,data:JSONObject):List<NativeGoalEvent> {
    val h=data.optJSONObject("header") ?: return emptyList()
    val c=h.optJSONArray("competitions")?.optJSONObject(0) ?: return emptyList()
    if(h.optString("id")!=match.id || c.optString("id")!=match.id ||
        nativeInstant(c.optString("date"))?.time?.let{it==nativeInstant(match.date)?.time}!=true) return emptyList()
    val teams=c.optJSONArray("competitors") ?: return emptyList()
    if(teams.length()!=2) return emptyList()
    val pairs=(0..1).mapNotNull { teams.optJSONObject(it) }.associateBy { it.optString("homeAway") }
    val home=pairs["home"] ?: return emptyList();val away=pairs["away"] ?: return emptyList()
    val hi=home.optString("id");val ai=away.optString("id")
    if(hi.isBlank()||ai.isBlank()||hi==ai) return emptyList()
    val hn=home.optJSONObject("team")?.optString("displayName").orEmpty()
    val an=away.optJSONObject("team")?.optString("displayName").orEmpty()
    if(!isNativeTeam(NativeTeamRef(match.home,"",match.code),hn,"",match.code) ||
        !isNativeTeam(NativeTeamRef(match.away,"",match.code),an,"",match.code)) return emptyList()
    val validScore=Regex("^Goal! "+Regex.escape(hn)+" ([0-9]{1,2}), "+Regex.escape(an)+" ([0-9]{1,2})\\. (.+)$")
    val rosters=data.optJSONArray("rosters")
    val namedSides=buildMap<String,Set<String>> {
        for(i in 0 until (rosters?.length() ?: 0).coerceAtMost(4)) {
            val roster=rosters?.optJSONObject(i) ?: continue
            val id=roster.optJSONObject("team")?.optString("id").orEmpty()
            val list=roster.optJSONArray("roster") ?: continue
            if(id!=hi && id!=ai)continue
            put(id,(0 until list.length().coerceAtMost(100)).mapNotNull { j ->
                list.optJSONObject(j)?.optJSONObject("athlete")?.optString("id")?.let(::validPlayerId)
            }.toSet())
        }
    }
    val events=data.optJSONArray("keyEvents") ?: return emptyList()
    var oldHome=0;var oldAway=0
    val found=mutableListOf<NativeGoalEvent>()
    val ids=hashSetOf<String>()
    for(i in 0 until events.length().coerceAtMost(400)) {
        val e=events.optJSONObject(i) ?: continue
        if(!e.optBoolean("scoringPlay") || e.optBoolean("shootout"))continue
        val kind=e.optJSONObject("type")?.optString("type").orEmpty()
        if(!kind.startsWith("goal") || kind.contains("own") || kind.contains("disallow") || kind.contains("overturn"))continue
        val id=e.optString("id").takeIf { it.matches(Regex("[0-9]{1,16}")) } ?: continue
        if(!ids.add(id))continue
        val team=e.optJSONObject("team")?.optString("id").orEmpty()
        if(team!=hi&&team!=ai)continue
        val text=goalText(e.optString("text"),1000)
        val m=validScore.matchEntire(text) ?: continue
        val hs=m.groupValues[1].toInt();val ascore=m.groupValues[2].toInt()
        val forHome=team==hi
        if(if(forHome) hs!=oldHome+1||ascore!=oldAway else ascore!=oldAway+1||hs!=oldHome) continue
        oldHome=hs;oldAway=ascore
        val minute=e.optJSONObject("clock")?.optString("displayValue").orEmpty().takeIf(goalMinute::matches).orEmpty()
        val participants=e.optJSONArray("participants")
        val player=participants?.optJSONObject(0)?.optJSONObject("athlete")
        val rawScorer=goalText(player?.optString("displayName").orEmpty(),85)
        val scorer=rawScorer.takeIf{it.isNotBlank() && m.groupValues[3].startsWith("$it (")}.orEmpty()
        val scorerId=if(scorer.isBlank()) "" else validPlayerId(player?.optString("id").orEmpty()).orEmpty()
        val helper=participants?.optJSONObject(1)?.optJSONObject("athlete")
        val candidate=goalText(helper?.optString("displayName").orEmpty(),85)
        val candidateId=validPlayerId(helper?.optString("id").orEmpty())
        val assist=candidate.takeIf {
            scorer.isNotBlank() && it.isNotBlank() && candidateId!=null && candidateId!=scorerId &&
                namedSides[team]?.contains(candidateId)==true &&
                Regex("\\bAssisted by "+Regex.escape(it)+"(?=\\s|[.,]|$)").containsMatchIn(m.groupValues[3])
        }.orEmpty()
        found+=NativeGoalEvent(id,forHome,minute,hs,ascore,scorer,assist,scorerId)
    }
    return found
}

/** Production rich FCM already sends the verified goal as title / three body lines.
 * Treat that feed as data: keep each named score pair intact; never guess a scorer
 * from an earlier or later event and never open arbitrary links. */
internal data class NativeWorkerGoal(val route:String,val dedupe:String,val copy:NativeGoalCopy)
internal fun parseNativeWorkerGoal(data:Map<String,String>,language:NativeLanguage,hide:Boolean):NativeWorkerGoal? {
    val type=data["type"]
    if(type !in setOf("goal-home","goal-away","general"))return null
    val route=data["url"] ?: return null
    val link=parseNativeMatchLink(route) ?: return null
    if(!link.id.startsWith("ss:") || link.day==null)return null
    val tag=data["tag"]?.takeIf{it.matches(Regex("korazol-[A-Za-z0-9._:+-]{3,150}"))} ?: return null
    // The Worker intentionally strips the type and uses one quiet tag per hidden match.
    val serverHidden=type=="general" && tag=="korazol-hidden-"+link.id
    if(type=="general" && !serverHidden)return null
    val title=goalText(data["title"].orEmpty(),180)
    val lines=data["body"].orEmpty().take(650).lines().take(3).map{goalText(it,195)}
    val rtl=language.rtl
    val key="${link.id}|${link.day}|$tag"
    if(hide || serverHidden) {
        val heading=if(rtl)"تحديث مباراة" else "Match update"
        val body=if(rtl)"افتح مركز المباراة لعرض التفاصيل." else "Open Match Center for details."
        return NativeWorkerGoal(route,key,NativeGoalCopy(heading,body,body,true))
    }
    if(lines.size<2 || title.isBlank())return null
    val score=Regex("^(.{1,72}):\\s*(\\d{1,2})\\s+·\\s+(.{1,72}):\\s*(\\d{1,2})$").matchEntire(lines[1]) ?: return null
    val home=score.groupValues[1];val away=score.groupValues[3]
    val team=if(type=="goal-home")home else away
    val whoTeam=lines.first()
    // Server may send only team if the scorer is unavailable.
    val who=whoTeam.substringBeforeLast(" · ","").takeIf { whoTeam.substringAfterLast(" · ")==team }.orEmpty()
    if(who.isBlank() && whoTeam!=team) return null
    val last=lines.getOrNull(2).orEmpty()
    val assist=last.removePrefix("صناعة: ").removePrefix("Assist: ").takeIf {
        who.isNotBlank() && it!=last && !it.contains("غير متا") && !it.startsWith("Not available",true)
    }.orEmpty()
    val minute=Regex("[0-9]{1,3}(?:\\+[0-9]{1,2})?[′']").find(title)?.value.orEmpty()
    val event=NativeGoalEvent(tag,type=="goal-home",minute,score.groupValues[2].toInt(),score.groupValues[4].toInt(),who,assist)
    val view=goalNoticeCopy(Match(link.id,"","",home,away,"","","","","","live"),event,language,false,false)
    return NativeWorkerGoal(route,key,view)
}

internal val goalDemoFixture=Match("401879203","الدوري الإنجليزي","eng.1","Brentford","Newcastle United",
    "https://a.espncdn.com/i/teamlogos/soccer/500/337.png","https://a.espncdn.com/i/teamlogos/soccer/500/361.png",
    "2026-12-19T12:30Z","FT","1 - 4","finished")
internal val goalDemoEvent=NativeGoalEvent("56571416",true,"4′",1,0,"Dango Ouattara","Igor Thiago","315530")

// Persistent recent receipt keys are bounded. Preserve all fresh prior receipts
// while checking the incoming key; only evict the oldest after a new post succeeds.
internal fun recentGoalReceipts(all:Map<String,Long>,now:Long):Map<String,Long> = all.entries
    .asSequence().filter{now-it.value in 0L..(48L*60L*60L*1000L)}
    .sortedByDescending{it.value}.take(180).associate{it.key to it.value}

internal fun validNativeGoalServerTest(data:Map<String,String>):Boolean {
    if(data["type"]!="test" || data["tag"]?.matches(Regex("korazol-test-[0-9]{10,15}"))!=true) return false
    val url=runCatching { java.net.URI(data["url"] ?: return false) }.getOrNull() ?: return false
    return url.scheme=="https" && url.host=="fwadh486-lab.github.io" && url.port in listOf(-1,443) &&
        url.rawUserInfo==null && url.rawQuery==null && url.rawFragment==null &&
        url.rawPath in setOf("/kora-.zool","/kora-.zool/")
}
