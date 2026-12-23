package com.korazol.app

import org.json.JSONObject
import java.net.URI
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal const val APP_ORIGIN="https://fwadh486-lab.github.io"
internal const val MATCH_DATA_ENDPOINT="https://korazol-push.fwadh486.workers.dev"

internal fun nativeInstant(value:String):Date? {
    if(value.length !in 16..64) return null
    val iso=value.replace(Regex("\\.(\\d+)(?=Z|[+-]\\d{2}:?\\d{2}$)"),"")
        .replace(Regex("([+-]\\d{2}):(\\d{2})$"),"$1$2").replace(Regex("Z$"),"+0000")
    return listOf("yyyy-MM-dd'T'HH:mm:ssZ","yyyy-MM-dd'T'HH:mmZ").firstNotNullOfOrNull { pattern ->
        val parser=SimpleDateFormat(pattern,Locale.US).apply { isLenient=false }
        val pos=ParsePosition(0)
        parser.parse(iso,pos)?.takeIf { pos.index==iso.length }
    }
}
internal fun utcFeedDay(time:Long):String=SimpleDateFormat("yyyy-MM-dd",Locale.US)
    .apply { timeZone=TimeZone.getTimeZone("UTC") }.format(Date(time))
internal val nativeWebLeagues=mapOf("en" to "eng.1", "es" to "esp.1", "sa" to "ksa.1", "sasc" to "ksa.super_cup", "sd" to "sud.1",
    "cl" to "uefa.champions", "it" to "ita.1", "de" to "ger.1", "fr" to "fra.1",
    "br" to "bra.1", "nl" to "ned.1", "pt" to "por.1", "cafcl" to "caf.champions",
    "afccl" to "afc.champions", "uel" to "uefa.europa", "qa" to "qat.1", "eng2" to "eng.2", "rw" to "rwa.1",
    "afcon" to "caf.nations", "caf-nations" to "caf.nations", "world" to "fifa.world",
    "worldcup" to "fifa.world", "wc" to "fifa.world", "fifa.world" to "fifa.world",
    "frnd" to "fifa.friendly", "friendly" to "fifa.friendly")
internal data class NativeWebBoard(val rows:List<Match>,val fresh:Boolean,val partial:Boolean,val observedAt:Long?)

internal fun parseNativeWebBoard(data:JSONObject, requestedDay:String, now:Long, leagues:Map<String,String>,
    allowLive:Boolean=true):NativeWebBoard? {
    if(data.optString("date")!=requestedDay) return null
    val items=data.optJSONArray("matches") ?: return null
    if(items.length()>800) return null
    val observedAt=nativeInstant(data.optString("updated"))?.time
    val age=observedAt?.let{now-it}
    val fresh=allowLive && data.has("stale") && !data.optBoolean("stale",true) && age!=null && age in -60_000L..300_000L
    val rows=buildList {
        for(i in 0 until items.length()) {
            val row=items.optJSONObject(i) ?: continue
            val id=row.optString("id")
            if(!id.matches(Regex("ss:[A-Za-z0-9]{1,64}"))) continue
            val slug=row.optString("slug").takeIf{it.matches(Regex("[a-z0-9-]{1,200}"))}.orEmpty()
            val raw=row.optString("league")
            val code=nativeWebLeagues[raw] ?: raw
            val league=leagues[code] ?: continue
            val home=row.optString("home").trim()
            val away=row.optString("away").trim()
            if(home.isBlank() || away.isBlank() || home.length>100 || away.length>100 || home.equals(away,true)) continue
            val date=row.optString("date")
            val kickoff=nativeInstant(date)?.time ?: continue
            if(utcFeedDay(kickoff)!=requestedDay) continue
            val state=row.optString("status").uppercase(Locale.ROOT)
            val phase=row.optString("phase")
            val kind=when {
                phase=="finished" && state in setOf("FT","AET","PEN","FINISHED","AP") && kickoff<=now -> "finished"
                phase=="live" && fresh && row.optBoolean("live") &&
                    state in setOf("1H","HT","2H","ET","BT","P","LIVE","IN_PLAY") &&
                    kickoff in (now-8*3600000)..(now+10*60000) -> "live"
                phase=="upcoming" && state in setOf("NS","SCHEDULED","TIMED","UPCOMING") && kickoff>now -> "upcoming"
                else -> continue
            }
            val hs=row.optString("homeScore").toIntOrNull()?.takeIf{it in 0..99}
            val ascore=row.optString("awayScore").toIntOrNull()?.takeIf{it in 0..99}
            val score=if(kind!="upcoming" && hs!=null && ascore!=null) "$hs - $ascore" else ""
            add(Match(id,league,code,home,away,row.optString("homeLogo"),row.optString("awayLogo"),
                date,state,score,kind,"sportscore",slug,
                if(kind=="live" && state!="HT") row.optString("minute").toIntOrNull()?.takeIf{it in 1..150} else null,
                if(kind=="live") sportScoreMatchProgress(row,now,now-(age?:0L).coerceAtLeast(0)) else null))
        }
    }.distinctBy{it.id}
    return NativeWebBoard(rows,fresh,data.optBoolean("partial",true),observedAt)
}

internal data class Moment(val id:String,val minute:String,val type:String,val person:String,val home:Boolean,val assist:String="",
    val period:Int?=null,val eventScore:ScoreSides?=null,val note:String="",val outgoing:String="")
internal data class MatchStat(val home:Boolean,val label:String,val shown:String)
internal data class MatchDetails(
    val moments:List<Moment>, val homeXI:List<Player>,val awayXI:List<Player>,
    val homeFormation:String,val awayFormation:String,val stats:List<MatchStat>,val venue:String,
    val progress:SourceMatchProgress?=null,val halfScore:ScoreSides?=null,val round:Int?=null
)
private fun feedTeamKey(name:String)=arTeam(name.trim()).lowercase(Locale.ROOT).filter{it.isLetterOrDigit()}

// A provider portrait is bound to the confirmed XI entry, not guessed from a name.
internal fun verifiedWorkerPortrait(raw:String):String {
    if(raw.length !in 20..400) return ""
    val u=runCatching { URI(raw) }.getOrNull() ?: return ""
    return raw.takeIf { u.scheme=="https" && u.host=="img.thesports.com" && u.port==-1 &&
        u.rawUserInfo==null && u.rawQuery==null && u.rawFragment==null &&
        Regex("/football/player/[a-zA-Z0-9_-]+[.](?:png|jpg|jpeg|webp)").matches(u.rawPath) }.orEmpty()
}

internal fun parseNativeWebDetails(match:Match, data:JSONObject):MatchDetails? {
    val key=match.id
    if(match.provider!="sportscore" || !key.matches(Regex("ss:[a-zA-Z0-9]{1,64}")) ||
        data.optString("id")!=key || data.optString("slug")!=match.sourceSlug) return null
    val time=nativeInstant(match.date) ?: return null
    val league=data.optString("league")
    if((nativeWebLeagues[league] ?: league)!=match.code || nativeInstant(data.optString("date"))!=time) return null
    val homeKey=feedTeamKey(match.home); val awayKey=feedTeamKey(match.away)
    if(homeKey.isBlank() || awayKey.isBlank() || homeKey==awayKey ||
        feedTeamKey(data.optString("home"))!=homeKey || feedTeamKey(data.optString("away"))!=awayKey) return null

    val limit=scoreSides(data.optString("score"))
    val board=scoreSides(match.score)
    val maxHome=listOfNotNull(limit.home.toIntOrNull(),board.home.toIntOrNull()).minOrNull()
    val maxAway=listOfNotNull(limit.away.toIntOrNull(),board.away.toIntOrNull()).minOrNull()
    val raw=data.optJSONArray("events")
    val events=(0 until (raw?.length() ?: 0)).mapNotNull{raw?.optJSONObject(it)}
        .sortedBy { it.optString("minute").toIntOrNull() ?: Int.MAX_VALUE }
    var scoredHome=0;var scoredAway=0
    val moments=buildList {
        for((i,row) in events.withIndex()) {
            val home=when(row.optString("side")){"home"->true;"away"->false;else->continue}
            if(feedTeamKey(row.optString("team"))!=(if(home)homeKey else awayKey)) continue
            val minute=row.optString("minute").toIntOrNull()?.takeIf{it in 0..150} ?: continue
            val type=when(row.optString("type").lowercase(Locale.ROOT).trim()) {
                "goal","penalty goal","goal penalty","goal - penalty" -> {
                    val s=scoreSides(row.optString("score"))
                    val h=s.home.toIntOrNull() ?: continue
                    val a=s.away.toIntOrNull() ?: continue
                    if(maxHome==null || maxAway==null || h>maxHome || a>maxAway) continue
                    val credited=if(home) h>scoredHome && a==scoredAway else a>scoredAway && h==scoredHome
                    if(!credited) continue
                    scoredHome=h; scoredAway=a
                    "هدف"
                }
                "yellow card" -> "بطاقة صفراء"
                "red card","second yellow card" -> "بطاقة حمراء"
                "substitution" -> "تبديل"
                else -> workerVarType(row.optString("type")) ?: continue
            }
            add(Moment("worker:$i","$minute'",type,row.optString("player").trim().take(100),home,
                assist=if(type=="هدف") row.optString("assist","").trim().takeUnless{it.equals("null",true)}.orEmpty().take(100) else "",
                eventScore=if(type=="هدف") ScoreSides(scoredHome.toString(),scoredAway.toString()) else null,
                outgoing=if(type=="تبديل") row.optString("playerOut","").trim().take(100) else ""))
        }
    }
    val XIs=data.optJSONArray("verifiedLineups")
    fun lineup(side:String,team:String):Pair<List<Player>,String> {
        val candidates=(0 until (XIs?.length() ?: 0)).mapNotNull{XIs?.optJSONObject(it)}.filter{
            it.optString("side")==side && feedTeamKey(it.optString("team"))==team}
        val x=candidates.singleOrNull() ?: return emptyList<Player>() to ""
        val xi=x.optJSONArray("players")?.takeIf{it.length()==11} ?: return emptyList<Player>() to ""
        val players=(0 until xi.length()).mapNotNull { i ->
            val p=xi.optJSONObject(i) ?: return@mapNotNull null
            val name=p.optString("name").trim().takeIf{it.isNotBlank()&&it.length<=100} ?: return@mapNotNull null
            val number=p.optString("number").toIntOrNull()?.takeIf{it in 0..99}?.toString().orEmpty()
            // Portrait is a headshot only, not evidence of the kit worn today.
            Player(name,number,"",p.optString("position").take(12),portrait=verifiedWorkerPortrait(p.optString("photo")))
        }
        return if(players.size==11 && players.map{it.name.lowercase(Locale.ROOT)}.distinct().size==11)
            players to x.optString("formation").take(24) else emptyList<Player>() to ""
    }
    val (homeXI,hf)=lineup("home",homeKey)
    val (awayXI,af)=lineup("away",awayKey)
    val labels=mapOf("possession" to "الاستحواذ","ball possession" to "الاستحواذ",
        "shots" to "التسديدات","total shots" to "التسديدات","shots on target" to "على المرمى",
        "corners" to "الركنيات","corner kicks" to "الركنيات","fouls" to "الأخطاء","yellow cards" to "البطاقات الصفراء")
    val metrics=data.optJSONArray("stats")
    val stats=buildList {
        for(i in 0 until(metrics?.length() ?: 0)) {
            val r=metrics?.optJSONObject(i) ?: continue
            val label=labels[r.optString("name").trim().lowercase(Locale.ROOT)] ?: continue
            val pair=listOf(r.optString("home"),r.optString("away"))
            if(pair.any{!it.matches(Regex("[0-9]{1,3}(?:\\.[0-9]{1,2})?%?"))}) continue
            add(MatchStat(true,label,pair[0]));add(MatchStat(false,label,pair[1]))
        }
    }.distinctBy{it.home to it.label}
    val now=System.currentTimeMillis()
    val seen=nativeInstant(data.optString("updated"))?.time ?: (now-60_000)
    return MatchDetails(moments,homeXI,awayXI,hf,af,stats,"",sportScoreMatchProgress(data,now,seen))
}
