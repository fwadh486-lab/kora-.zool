package com.korazol.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

internal const val WATCH_LIMIT=4
internal const val OPEN_WATCH_WIDGET="com.korazol.app.action.OPEN_WATCH_WIDGET"
private const val WATCH_PREFS="native_multi_watch_v1"
private const val WATCH_SELECTION="choices"

/** A selected match is bound to its provider, event id, competition, date, and explicitly
 * ordered home/away sides. Never join merely on team names or reverse scores in RTL. */
internal fun watchIdentity(m:Match):String =
    listOf(m.provider,m.code,m.id,nativeInstant(m.date)?.time?.toString()?:m.date).joinToString("|")
internal fun watchSame(a:Match,b:Match):Boolean =
    a.provider==b.provider && a.code==b.code && a.id==b.id &&
        nativeInstant(a.date)==nativeInstant(b.date) &&
        arTeam(a.home)==arTeam(b.home) && arTeam(a.away)==arTeam(b.away)

internal fun watchMerge(old:Match,new:Match,now:Long):Match {
    if(!watchSame(old,new))return old
    val prior=old.sourceProgress
    val fresh=new.sourceProgress?.takeIf{
        it.observedAt<=now+60_000L &&
            (it.phase=="finished" || now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS) &&
            it.observedAt >= (prior?.observedAt ?: Long.MIN_VALUE) &&
            !(prior?.phase=="finished" && it.phase!="finished") &&
            !(prior?.phase=="live" && it.phase=="upcoming")
    }
    val labels=old.copy(
        homeLogo=new.homeLogo.takeIf(::allowedReminderCrest)?:old.homeLogo,
        awayLogo=new.awayLogo.takeIf(::allowedReminderCrest)?:old.awayLogo,
        sourceSlug=new.sourceSlug.takeIf{it.matches(Regex("[a-z0-9-]{1,200}"))}?:old.sourceSlug
    )
    return if(fresh!=null) labels.copy(phase=fresh.phase,status=fresh.state,score=fresh.score.orEmpty(),
        sourceProgress=fresh) else labels
}

internal data class WatchPresentation(val state:String,val score:ScoreSides?,val time:String?,val observedAt:Long?,val fresh:Boolean)
internal fun watchPresentation(m:Match,hidden:Boolean,now:Long):WatchPresentation {
    val p=m.sourceProgress
    val verified=p?.takeIf{it.observedAt<=now+60_000L &&
        (it.phase=="finished" || now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS)}
    val scheduled=nativeInstant(m.date)?.time?.takeIf{it>now}
    val phase=verified?.phase ?: m.phase
    if(phase=="upcoming" && scheduled!=null) {
        val count=matchStartsIn(scheduled,now)
        return WatchPresentation("لم تبدأ",null,count,verified?.observedAt,verified!=null)
    }
    if(verified==null) return WatchPresentation("في انتظار تحديث موثوق",null,null,p?.observedAt,false)
    val label=when(phase) {
        "live"->if(hidden)"مباشر" else clockPauseLabel(verified.state)?:verified.clock?.let(::officialClock)?:"مباشر"
        "finished"->"انتهت"
        "other"->clockPauseLabel(verified.state)?:"توقفت مؤقتاً"
        else->"في انتظار تأكيد البداية"
    }
    val score=if(hidden || phase !in setOf("live","finished"))null else
        Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").matchEntire(verified.score.orEmpty())?.groupValues
            ?.let{ScoreSides(it[1],it[2])}
    return WatchPresentation(label,score,null,verified.observedAt,true)
}

internal data class WatchMoment(val moment:Moment,val observedAt:Long,val score:String)
internal fun watchLatestMoment(details:MatchDetails?,now:Long):WatchMoment? {
    val verifiedDetails=details?:return null
    val p=verifiedDetails.progress?.takeIf{it.phase=="live"&&now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS}?:return null
    val score=p.score?.takeIf{it.matches(Regex("""\d{1,2}\s*-\s*\d{1,2}"""))}?:return null
    val last=verifiedDetails.moments.filter{it.type in setOf("هدف","هدف ملغى","مراجعة VAR")&&officialClock(it.minute)!=null}
        .maxByOrNull{ e->val parts=officialClock(e.minute).orEmpty().removeSuffix("′").split('+',':',limit=2)
            (parts[0].toIntOrNull()?:0)*100+(parts.getOrNull(1)?.toIntOrNull()?:0)}?:return null
    return WatchMoment(last,p.observedAt,score)
}

internal object NativeMultiWatch {
    private val lock=Any()
    private fun prefs(c:Context)=c.getSharedPreferences(WATCH_PREFS,Context.MODE_PRIVATE)
    fun available(m:Match)=NativePinnedMatch.supported(m)
    private fun decode(o:JSONObject):Match?=runCatching {
        val progress=o.optJSONObject("progress")?.let{p->SourceMatchProgress(
            p.getString("phase"),p.getString("state"),p.optString("clock").takeIf(String::isNotBlank),
            p.optString("score").takeIf(String::isNotBlank),p.getLong("at"))}
        Match(o.getString("id"),o.getString("league"),o.getString("code"),o.getString("home"),
            o.getString("away"),o.optString("homeLogo"),o.optString("awayLogo"),o.getString("date"),
            progress?.state.orEmpty(),progress?.score.orEmpty(),o.getString("phase"),o.getString("provider"),
            o.optString("slug"),sourceProgress=progress).takeIf(::available)
    }.getOrNull()
    private fun encode(m:Match)=JSONObject().put("id",m.id).put("league",m.league).put("code",m.code)
        .put("home",m.home).put("away",m.away).put("homeLogo",m.homeLogo.takeIf(::allowedReminderCrest).orEmpty())
        .put("awayLogo",m.awayLogo.takeIf(::allowedReminderCrest).orEmpty())
        .put("date",m.date).put("phase",m.phase).put("provider",m.provider).put("slug",m.sourceSlug).apply {
            m.sourceProgress?.let{p->put("progress",JSONObject().put("phase",p.phase).put("state",p.state)
                .put("clock",p.clock.orEmpty()).put("score",p.score.orEmpty()).put("at",p.observedAt))}
        }
    private fun read(c:Context):List<Match> {
        val list=runCatching{JSONArray(prefs(c).getString(WATCH_SELECTION,"[]")?:"[]")}.getOrNull()?:return emptyList()
        return (0 until minOf(list.length(),WATCH_LIMIT)).mapNotNull{list.optJSONObject(it)?.let(::decode)}
            .distinctBy(::watchIdentity)
    }
    private fun write(c:Context,rows:List<Match>) {
        prefs(c).edit().putString(WATCH_SELECTION,JSONArray(rows.take(WATCH_LIMIT).map(::encode)).toString()).apply()
    }
    fun selectList(context:Context):List<Match> = synchronized(lock){read(context)}
    fun contains(context:Context,m:Match)=synchronized(lock){read(context).any{watchSame(it,m)}}
    fun toggle(context:Context,m:Match):Boolean=synchronized(lock) {
        val prior=read(context)
        if(prior.any{watchSame(it,m)}) {write(context,prior.filterNot{watchSame(it,m)});return@synchronized true}
        if(prior.size>=WATCH_LIMIT || prior.any{watchIdentity(it)==watchIdentity(m)} || !available(m))return@synchronized false
        val now=System.currentTimeMillis()
        val p=m.sourceProgress?.takeIf{it.observedAt<=now+60_000L &&
            (it.phase=="finished" || now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS)}
        write(context,prior+ m.copy(score=p?.score.orEmpty(),sourceProgress=p));true
    }
    fun updateBoard(context:Context,rows:List<Match>):List<Match> = synchronized(lock){
        val prior=read(context);val now=System.currentTimeMillis()
        val next=prior.map { old ->
            rows.filter{watchSame(old,it)}.maxByOrNull{it.sourceProgress?.observedAt?:Long.MIN_VALUE}
                ?.let{watchMerge(old,it,now)}?:old
        }
        if(next!=prior)write(context,next)
        next
    }
    fun updateDetail(context:Context,m:Match,detail:SourceMatchProgress?):List<Match> = synchronized(lock) {
        val prior=read(context);val now=System.currentTimeMillis()
        val next=prior.map { old ->
            if(watchSame(old,m)&&detail!=null)watchMerge(old,m.copy(sourceProgress=detail),now)else old
        }
        if(next!=prior)write(context,next);next
    }
    fun cached(context:Context,link:NativeMatchLink?):Match? {
        if(link==null)return null
        return selectList(context).singleOrNull { m->
            nativeInstant(m.date)?.let{link.matches(m.id,m.code,utcFeedDay(it.time).replace("-",""))}==true
        }?.copy(phase="cached",status="",score="",sourceProgress=null)
    }
}

@Composable
internal fun NativeMultiWatchPage(matches:List<Match>,language:NativeLanguage,hidden:Boolean,
    lifecycle:Lifecycle,openMatch:(Match)->Unit,back:()->Unit) {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    var selected by remember { mutableStateOf(NativeMultiWatch.selectList(ctx)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var latest by remember { mutableStateOf<Map<String,WatchMoment>>(emptyMap()) }
    var manual by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val en=!language.rtl
    fun label(ar:String,english:String)=if(en)english else ar
    fun toggle(m:Match){
        if(NativeMultiWatch.toggle(ctx,m)){
            selected=NativeMultiWatch.selectList(ctx)
            NativeScoreWidget.refreshAll(ctx)
        }
    }
    LaunchedEffect(matches) {selected=NativeMultiWatch.updateBoard(ctx,matches)}
    LaunchedEffect(hidden) {if(hidden)latest=emptyMap()}
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true){now=System.currentTimeMillis();delay(1000)}
        }
    }
    LaunchedEffect(selected.map(::watchIdentity),manual,hidden) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true){
                val active=NativeMultiWatch.selectList(ctx).filter{it.phase !in setOf("finished","other") &&
                    (nativeInstant(it.date)?.time?.let{time->time-System.currentTimeMillis()<60*60_000L}==true)}
                if(active.isNotEmpty()){
                    busy=true
                    try {
                        coroutineScope {active.map{m->async {m to fetchMatchDetails(m)}}.awaitAll()}.forEach{(m,detail)->
                            selected=NativeMultiWatch.updateDetail(ctx,m,detail?.progress)
                            val key=watchIdentity(m)
                            val moment=if(hidden)null else watchLatestMoment(detail,System.currentTimeMillis())
                            latest=if(moment!=null) latest+(key to moment) else latest-key
                        }
                        NativeScoreWidget.refreshAll(ctx)
                    } finally {busy=false}
                }
                delay(45_000L)
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(label("لوحة المتابعة","Watchboard"),color=Ninety.ink,fontSize=24.sp,fontWeight=FontWeight.Black,modifier=Modifier.weight(1f))
            TextButton(onClick=back){Text(label("رجوع","Back"),color=Ninety.gold)}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(label("${selected.size} / $WATCH_LIMIT مباريات","${selected.size} / $WATCH_LIMIT matches"),color=Ninety.gold,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            TextButton(enabled=!busy,onClick={manual++}) {Text(label("تحديث","Refresh"))}
            Button(onClick={picking=!picking}) {Text(if(picking)label("تم","Done") else label("+ إضافة","+ Add"))}
        }
        if(picking){
            OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,modifier=Modifier.fillMaxWidth(),
                placeholder={Text(label("ابحث عن مباراة أو فريق","Find a match or team"))})
            val options=matches.asSequence().filter{NativeMultiWatch.available(it)&&it.phase in setOf("live","upcoming")}
                .filter{m->query.isBlank() || listOf(m.home,m.away,language.team(m.home),language.team(m.away),language.text(m.league)).any{it.contains(query.trim(),true)}}
                .distinctBy(::watchIdentity).sortedWith(compareBy<Match>{it.phase!="live"}.thenBy {nativeInstant(it.date)?.time?:Long.MAX_VALUE}).take(100).toList()
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                if(options.isEmpty())item{Text(label("ما في مباريات متاحة حالياً","No available matches"),color=Ninety.subtle)}
                items(options,key=::watchIdentity){ m->
                    val chosen=selected.any{watchSame(it,m)}
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Ninety.panel)
                        .clickable(enabled=chosen||selected.size<WATCH_LIMIT){toggle(m)}.padding(8.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        AsyncImage(m.homeLogo,null,Modifier.size(30.dp))
                        Column(Modifier.weight(1f)){
                            Text(language.team(m.home)+" × "+language.team(m.away),color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp,maxLines=2)
                            Text(language.text(m.league),color=Ninety.gold,fontSize=11.sp)
                        }
                        AsyncImage(m.awayLogo,null,Modifier.size(30.dp))
                        Checkbox(chosen,onCheckedChange={toggle(m)},enabled=chosen||selected.size<WATCH_LIMIT)
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                if(selected.isEmpty())item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ninety.panel).padding(20.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(label("مبارياتك في مكان واحد","Your matches in one place"),fontWeight=FontWeight.Bold,fontSize=18.sp,color=Ninety.ink)
                        Text(label("اختار حتى أربع مباريات. نفس القائمة بتظهر في ويدجت الشاشة الرئيسية.","Select up to four matches. This list also powers your home-screen widget."),color=Ninety.subtle,textAlign=TextAlign.Center)
                        Button(onClick={picking=true}){Text(label("اختار المباريات","Choose matches"))}
                    }
                }
                items(selected,key=::watchIdentity){m -> WatchTile(m,language,hidden,now,latest[watchIdentity(m)],{openMatch(m)},{toggle(m)})}
                if(selected.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.surface).padding(12.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        Box(Modifier.size(8.dp).background(Ninety.gold,CircleShape))
                        Text(label("تحديث تلقائي أثناء فتح الشاشة","Automatic refresh while open"),color=Ninety.subtle,fontSize=12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchTile(m:Match,language:NativeLanguage,hidden:Boolean,now:Long,event:WatchMoment?,open:()->Unit,remove:()->Unit) {
    val v=watchPresentation(m,hidden,now)
    val ar=language.rtl
    fun l(a:String,b:String)=if(ar)a else b
    val state=if(v.state=="في انتظار تحديث موثوق")l(v.state,"Waiting for verified data") else
        if(v.state=="في انتظار تأكيد البداية")l(v.state,"Waiting for kickoff confirmation") else language.text(v.state)
    val upcoming=v.time!=null
    val clockAt=nativeInstant(m.date)?.let{SimpleDateFormat("HH:mm",language.locale).format(it)}?:"—"
    val matchDay=nativeInstant(m.date)?.let{SimpleDateFormat("dd MMM",language.locale).format(it)}
    val updated=v.observedAt?.let{SimpleDateFormat("HH:mm",language.locale).format(Date(it))}
    val recent=event?.takeIf{!hidden && m.phase=="live"&&v.fresh &&
        now-it.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS && it.score==m.sourceProgress?.score }
        ?.moment?.let { e->
            val eventLabel=language.text(e.type)
            listOfNotNull(officialClock(e.minute),eventLabel,
                e.person.takeIf{it.isNotBlank()}?.let(language::player),
                language.team(if(e.home)m.home else m.away)).joinToString(" · ")
        }
    val shape=RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Ninety.panel).border(1.dp,Ninety.line,shape).padding(10.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(language.text(m.league),fontSize=13.sp,color=Ninety.gold,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            Text(state,color=if(m.phase=="live"&&v.fresh)Ninety.live else Ninety.subtle,fontSize=11.sp)
            TextButton(onClick=remove,contentPadding=PaddingValues(horizontal=5.dp)){Text(l("إزالة","Remove"),fontSize=10.sp)}
        }
        HorizontalDivider(color=Ninety.line)
        Row(Modifier.fillMaxWidth().clickable{open()}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            WatchTeam(m.home,m.homeLogo,language,Modifier.weight(1f))
            Column(Modifier.weight(1.3f),horizontalAlignment=Alignment.CenterHorizontally) {
                if(upcoming) {
                    Text(clockAt,color=Ninety.gold,fontWeight=FontWeight.Black,fontSize=26.sp)
                    if(matchDay!=null)Text(matchDay,color=Ninety.subtle,fontSize=11.sp)
                    Text(v.time.orEmpty(),color=Ninety.subtle,fontSize=12.sp)
                }else if(v.score!=null){
                    Row(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(v.score.home,color=Ninety.gold,fontWeight=FontWeight.Black,fontSize=30.sp)
                        Text(":",color=Ninety.subtle,fontSize=25.sp)
                        Text(v.score.away,color=Ninety.gold,fontWeight=FontWeight.Black,fontSize=30.sp)
                    }
                }else Text("—",color=Ninety.subtle,fontSize=28.sp)
                if(hidden&&!upcoming)Text(l("النتيجة مخفية","Score hidden"),color=Ninety.subtle,fontSize=10.sp)
            }
            WatchTeam(m.away,m.awayLogo,language,Modifier.weight(1f))
        }
        HorizontalDivider(color=Ninety.line)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(recent?:if(updated!=null)l("آخر تحديث: $updated","Last update: $updated") else l("لا يوجد تحديث مؤكد","No verified update"),
                color=Ninety.subtle,fontSize=11.sp,modifier=Modifier.weight(1f))
            TextButton(onClick=open,contentPadding=PaddingValues(0.dp)){Text(l("تفاصيل المباراة","Match details"),fontSize=11.sp)}
        }
    }
}
@Composable
private fun WatchTeam(name:String,logo:String,language:NativeLanguage,modifier:Modifier){
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
        if(logo.isNotBlank())AsyncImage(logo,null,Modifier.size(44.dp))
        else Box(Modifier.size(44.dp).background(Ninety.surface,CircleShape),contentAlignment=Alignment.Center){NinetyNavIcon(5)}
        Text(language.team(name),color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}
