package com.korazol.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collect
import org.json.JSONArray
import org.json.JSONObject

internal const val CATCH_UP_MAX_EVENTS = 256
private const val CATCH_UP_MAX_FIXTURES = 32
private const val CATCH_UP_RETENTION_MS = 30L * 86_400_000L
private val catchUpKinds = listOf("هدف", "هدف ملغى", "بطاقة حمراء", "تبديل", "بطاقة صفراء")
internal data class CatchUpEvent(val key:String,val moment:Moment)
internal data class CatchUpVisit(val seen:Set<String>,val minute:String?,val time:Long)
internal data class NativeCatchUp(val match:Match,val events:List<CatchUpEvent>,val from:String?,val to:String?,val score:ScoreSides?)
private data class CatchUpInput(val track:Boolean,val visible:Boolean,val match:Match,val details:MatchDetails?)

internal fun catchUpFixtureKey(match:Match):String? {
    val time=nativeInstant(match.date)?.time ?: return null
    if(match.id.isBlank() || match.id.length>100 || match.code.isBlank())return null
    return listOf(match.provider,match.code,match.id,time.toString()).joinToString("|")
}

internal fun catchUpEvents(match:Match,moments:List<Moment>):List<CatchUpEvent> {
    val progress=scoreSides(match.score)
    val counts=mutableMapOf<String,Int>()
    return archiveTimeline(moments,true,false).mapNotNull { entry ->
        val m=(entry as? ArchiveTimelineEntry.Event)?.moment ?: return@mapNotNull null
        val kind=catchUpKinds.indexOf(m.type)
        val minute=formattedArchiveMinute(m.minute)
        if(kind<0 || minute=="—")return@mapNotNull null
        val side=if(m.home)"h" else "a"
        val key=if(kind==0) {
            // Exact, scoreboard-compatible provider goal. Extra scorer/assist metadata
            // arriving later does not create a second goal.
            val score=archiveGoalScore(m,progress) ?: return@mapNotNull null
            "g:$side:${score.home}:${score.away}"
        } else {
            val base="$kind:$side:$minute"
            val n=(counts[base] ?: 0)+1
            counts[base]=n
            "$base:$n"
        }
        CatchUpEvent(key,m)
    }.distinctBy{it.key}.take(CATCH_UP_MAX_EVENTS)
}

internal fun catchUpDifference(baseline:CatchUpVisit?,rows:List<CatchUpEvent>):List<CatchUpEvent> =
    baseline?.let { old -> rows.filterNot { it.key in old.seen } }.orEmpty()

internal fun seenCatchUpVisit(previous:CatchUpVisit?, rows:List<CatchUpEvent>, clock:String?,now:Long):CatchUpVisit =
    CatchUpVisit((rows.map { it.key } + previous?.seen.orEmpty()).distinct().take(CATCH_UP_MAX_EVENTS).toSet(),
        clock ?: previous?.minute,now)

private fun readVisits(prefs:SharedPreferences,now:Long):LinkedHashMap<String,CatchUpVisit> = runCatching {
    val data=JSONObject(prefs.getString("visits","{}").orEmpty())
    val entries=linkedMapOf<String,CatchUpVisit>()
    for(key in data.keys()){
        val item=data.optJSONObject(key) ?: continue
        val time=item.optLong("time")
        if(now-time !in 0L..CATCH_UP_RETENTION_MS)continue
        val raw=item.optJSONArray("seen")
        val seen=(0 until minOf(raw?.length() ?: 0,CATCH_UP_MAX_EVENTS)).mapNotNull {
            raw?.optString(it)?.takeIf { keyValue -> keyValue.isNotBlank() && keyValue.length<=64 }
        }.toSet()
        val clock=officialClock(item.optString("minute"))
        entries[key]=CatchUpVisit(seen,clock,time)
    }
    entries
}.getOrDefault(linkedMapOf())

private fun storeVisit(prefs:SharedPreferences,key:String,rows:List<CatchUpEvent>,clock:String?,now:Long) {
    val all=readVisits(prefs,now)
    val prior=all[key]
    val visit=seenCatchUpVisit(prior,rows,clock,now)
    if(prior!=null && visit.seen==prior.seen && visit.minute==prior.minute)return
    all[key]=visit
    val encoded=JSONObject()
    all.entries.sortedByDescending { it.value.time }.take(CATCH_UP_MAX_FIXTURES).forEach { (id,value) ->
        encoded.put(id,JSONObject().put("time",value.time).put("minute",value.minute.orEmpty())
            .put("seen",JSONArray(value.seen.toList())))
    }
    prefs.edit().putString("visits",encoded.toString()).apply()
}

@Composable
internal fun rememberNativeCatchUp(
    match:Match,details:MatchDetails?,hidden:Boolean,timelineVisible:Boolean,lifecycle:Lifecycle,active:Boolean=true
):NativeCatchUp? {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("ninety_match_catch_up_v1",Context.MODE_PRIVATE)}
    val key=catchUpFixtureKey(match)
    val input by rememberUpdatedState(CatchUpInput(active&&!hidden, timelineVisible, match,details))
    var result by remember(key,active){mutableStateOf<NativeCatchUp?>(null)}
    LaunchedEffect(key,active,lifecycle,prefs){
        if(!active || key==null)return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val baseline=readVisits(prefs,System.currentTimeMillis())[key]
            try {
                snapshotFlow { input }.collect { info ->
                    val game=info.match
                    if(!info.track || !info.visible) {
                        result=null
                        return@collect
                    }
                    val now=System.currentTimeMillis()
                    if(game.phase=="upcoming" && nativeInstant(game.date)?.time?.let { it>now }==true){
                        storeVisit(prefs,key,emptyList(),null,now)
                        result=null
                        return@collect
                    }
                    if(game.phase !in setOf("live","finished") || info.details==null){result=null; return@collect}
                    val fresh=game.phase=="finished" || info.details.progress?.let{
                        it.phase=="live" && now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS
                    }==true
                    if(!fresh){result=null; return@collect}
                    val events=catchUpEvents(game,info.details.moments)
                    val unseen=catchUpDifference(baseline,events)
                    val currentClock=verifiedLiveClock(game,now)
                    val score=scoreSides(game.score).takeIf{
                        it.home.toIntOrNull()?.let { n->n in 0..99 }==true && it.away.toIntOrNull()?.let { n->n in 0..99 }==true
                    }
                    // Keep the entry baseline unchanged while reading this visit.
                    result=if(unseen.isEmpty())null else NativeCatchUp(game,unseen,baseline?.minute,currentClock,score)
                    storeVisit(prefs,key,events,currentClock,now)
                }
            } finally { result=null }
        }
    }
    return result.takeIf{active && !hidden && timelineVisible}
}

private fun validCatchUpRange(from:String,to:String):Boolean {
    fun minuteOrder(s:String):Int? {
        val base=s.takeWhile { it.isDigit() }.toIntOrNull() ?: return null
        val extra=if('+' in s) s.substringAfter('+').takeWhile { it.isDigit() }.toIntOrNull() ?: 0 else 0
        val sec=if(':' in s) s.substringAfter(':').toIntOrNull() ?: 0 else 0
        return base*3600+extra*60+sec
    }
    val a=minuteOrder(from) ?: return false
    val b=minuteOrder(to) ?: return false
    return a<b
}

@Composable
internal fun NativeCatchUpCard(summary:NativeCatchUp,onOpenTimeline:()->Unit) {
    val language=LocalNativeLanguage.current
    val ar=language.rtl
    val shape=RoundedCornerShape(16.dp)
    val groups=summary.events.groupingBy{it.moment.type}.eachCount()
    val selected=summary.events.sortedBy { if(it.moment.type in setOf("هدف","هدف ملغى","بطاقة حمراء")) 0 else 1 }.take(4)
    Column(Modifier.fillMaxWidth().padding(bottom=10.dp).border(1.dp,Ninety.line,shape)
        .background(Ninety.surface,shape).padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Text(if(ar) "شنو الفاتني؟" else "What did I miss?",color=Ninety.gold,
                fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            when {
                summary.from!=null && summary.to!=null && validCatchUpRange(summary.from,summary.to) ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("${summary.from} → ${summary.to}",color=Ninety.subtle,fontSize=11.sp)
                    }
                summary.match.phase=="finished" ->
                    Text(if(ar) "نهاية المباراة" else "Full time",color=Ninety.subtle,fontSize=11.sp)
            }
        }
        Text(if(ar) "أحداث وصلت من آخر مرة فتحت المباراة" else "Events reported since your last visit",
            color=Ninety.subtle,fontSize=11.sp)
        summary.score?.let{score ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(language.team(summary.match.home)+"  "+score.home,color=Ninety.ink,fontSize=13.sp,modifier=Modifier.weight(1f))
                Text(language.team(summary.match.away)+"  "+score.away,color=Ninety.ink,fontSize=13.sp,modifier=Modifier.weight(1f))
            }
        }
        Text(catchUpKinds.mapNotNull{ kind->groups[kind]?.let { count->language.text(kind)+" × "+count } }.joinToString("  •  "),
            color=Ninety.ink,fontSize=12.sp)
        selected.forEach { (_,event)->
            HorizontalDivider(color=Ninety.line)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr){
                    Text(formattedArchiveMinute(event.minute),color=Ninety.gold,fontSize=12.sp,softWrap=false)
                }
                Column(Modifier.weight(1f)){
                    Text(language.text(event.type)+" · "+language.team(if(event.home)summary.match.home else summary.match.away),
                        color=Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                    event.person.takeIf{it.isNotBlank()}?.let { name ->
                        val assistant=event.assist.takeIf{it.isNotBlank()}?.let { " · "+(if(ar) "صناعة " else "Assist: ")+language.player(it) }.orEmpty()
                        Text(language.player(name)+assistant,color=Ninety.subtle,fontSize=11.sp)
                    }
                }
            }
        }
        TextButton(onClick=onOpenTimeline,modifier=Modifier.align(Alignment.End)){
            Text(if(ar) "ورّيني الأحداث الكاملة" else "Show all events",color=Ninety.gold,fontSize=12.sp)
        }
    }
}

