package com.korazol.app

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
internal fun ArchiveMatchBar(match:Match,hidden:Boolean,tab:Int,onTab:(Int)->Unit,back:()->Unit,
    backLabel:String,openTeam:(NativeTeamRef)->Unit,now:Long) {
    val language=LocalNativeLanguage.current
    val context=LocalContext.current
    val route=PreviewMatchNotification.routeFor(match)?.let { base ->
        val day=nativeInstant(match.date)?.let { utcFeedDay(it.time) }
        if(day==null) null else base.buildUpon().appendQueryParameter("date",day).build()
    }
    val rtl=language.rtl
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Ninety.appBar,Ninety.scorePlate)))) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
            val backText=language.text(backLabel)
            IconButton(onClick=back,modifier=Modifier.semantics { contentDescription=backText }) {
                val tint=Ninety.ink
                Canvas(Modifier.size(22.dp)) {
                    val start=if(rtl) .83f else .17f
                    val wing=if(rtl) .55f else .45f
                    val stroke=2.dp.toPx()
                    drawLine(tint,Offset(size.width*.17f,size.height*.5f),Offset(size.width*.83f,size.height*.5f),stroke)
                    drawLine(tint,Offset(size.width*start,size.height*.5f),Offset(size.width*wing,size.height*.22f),stroke)
                    drawLine(tint,Offset(size.width*start,size.height*.5f),Offset(size.width*wing,size.height*.78f),stroke)
                }
            }
            Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                listOf(NativeTeamRef(match.home,match.homeLogo,match.code),NativeTeamRef(match.away,match.awayLogo,match.code))
                    .forEachIndexed { index,team ->
                        if(index==1) {
                            Column(Modifier.padding(horizontal=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                if(hidden) Text("—",color=Ninety.subtle)
                                else ArchiveScore(scoreSides(match.score),Ninety.ink,20)
                                if(match.phase=="live") {
                                    val clock=verifiedLiveClock(match,now)
                                    if(clock!=null) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(clock,color=Ninety.live,fontSize=10.sp,lineHeight=11.sp,textAlign=TextAlign.Center,fontFamily=Ninety.font)
                                    } else Text(language.text(clockPauseLabel(match.status) ?: "مباشر"),
                                        color=Ninety.live,fontSize=10.sp,lineHeight=13.sp,textAlign=TextAlign.Center)
                                }
                            }
                        }
                        val teamLabel=language.team(team.name)
                        val openLabel=language.text("افتح صفحة الفريق")
                        IconButton(onClick={openTeam(team)},modifier=Modifier.semantics {
                            contentDescription="$openLabel: $teamLabel"
                        }) {
                            if(team.crest.isBlank()) CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(5)}
                            else AsyncImage(team.crest,null,Modifier.size(29.dp))
                        }
                    }
            }
            if(route!=null) {
                val shareLabel=if(rtl) "مشاركة المباراة" else "Share match"
                IconButton(onClick={
                    val share=Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT,language.team(match.home)+" • "+language.team(match.away)+"\n"+route)
                    runCatching { context.startActivity(Intent.createChooser(share,shareLabel)) }
                },modifier=Modifier.semantics { contentDescription=shareLabel }) {
                    val tint=Ninety.ink
                    Canvas(Modifier.size(21.dp)) {
                        val a=Offset(size.width*.19f,size.height*.49f)
                        val b=Offset(size.width*.79f,size.height*.19f)
                        val c=Offset(size.width*.79f,size.height*.81f)
                        val stroke=1.65.dp.toPx()
                        fun edge(to:Offset)=drawLine(tint,a+(to-a)*.18f,to-(to-a)*.18f,stroke)
                        edge(b);edge(c)
                        listOf(a,b,c).forEach{drawCircle(tint,size.width*.10f,it,style=Stroke(stroke))}
                    }
                }
            } else Spacer(Modifier.width(48.dp))
        }
        ArchiveTabs(if(rtl) listOf("المباراة","التشكيلة","الإحصائيات") else listOf("Match","Lineups","Stats"),tab,onTab)
    }
}

@Composable
private fun ArchiveTabs(labels:List<String>,selection:Int,select:(Int)->Unit) {
    Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { index,label ->
            val active=index==selection
            Column(Modifier.weight(1f).heightIn(min=44.dp).semantics { selected=active }
                .clickable(role=Role.Tab,onClick={select(index)}),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().heightIn(min=41.dp).padding(horizontal=2.dp,vertical=7.dp),contentAlignment=Alignment.Center) {
                    Text(label,color=if(active) Ninety.ink else Ninety.subtle,fontSize=13.sp,
                        fontWeight=if(active) FontWeight.Bold else FontWeight.Normal,textAlign=TextAlign.Center)
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(if(active) Ninety.gold else Ninety.line))
            }
        }
    }
}

@Composable
private fun ArchiveScore(score:ScoreSides,tint:Color,size:Int,modifier:Modifier=Modifier) {
    // This mirrors as a row with the crests, not as ambiguous bidirectional punctuation.
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(score.home,color=tint,fontSize=size.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Bold,softWrap=false)
        Text("–",color=tint,fontSize=size.sp,fontFamily=Ninety.font,softWrap=false)
        Text(score.away,color=tint,fontSize=size.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Bold,softWrap=false)
    }
}

internal fun LazyListScope.archiveMatchEvents(match:Match,details:MatchDetails?,loading:Boolean,all:Boolean,
    setAll:(Boolean)->Unit,language:NativeLanguage,stage:MatchTimelineStage,onComment:((CommentatorGoal)->Unit)?=null) {
    val rtl=language.rtl
    val moments=details?.moments.orEmpty()
    val total=scoreSides(match.score)
    val half=details?.halfScore?.takeIf { h ->
        listOf(h.home to total.home,h.away to total.away).all { (p,f) ->
            val cap=f.toIntOrNull()
            cap!=null && p.toIntOrNull()?.let{it in 0..cap}==true
        }
    }
    val rows=archiveTimeline(moments,all,half!=null && stage!=MatchTimelineStage.HALFTIME)
    item("archive-heading") {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart=14.dp,topEnd=14.dp)).background(Ninety.surface)) {
            Text(if(rtl) "مجريات المباراة" else "Match timeline",color=Ninety.ink,fontSize=14.sp,
                fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=13.dp,vertical=12.dp))
            HorizontalDivider(color=Ninety.line)
            ArchiveTabs(if(rtl) listOf("الأبرز","عرض الكل") else listOf("Highlights","All events"),if(all)1 else 0) { setAll(it==1) }
        }
    }
    if(stage.hasStarted || rows.isNotEmpty()) item("timeline-current-state") {
        val status=if(stage==MatchTimelineStage.LIVE) clockPauseLabel(match.status)?.let(language::text) else null
        val label=status ?: if(rtl) stage.arabic else stage.english
        val score=total.takeIf{stage.showScore && it.home!="—" && it.away!="—"}
        Box(Modifier.fillMaxWidth().background(Ninety.surface).padding(top=14.dp)) {
            ArchiveMilestone(label,score,connect=rows.isNotEmpty(),live=match.phase=="live")
        }
    }
    rows.forEach { entry ->
        when(entry) {
            ArchiveTimelineEntry.HalfTime -> item("archive-half") {
                ArchiveMilestone(if(rtl) "نهاية الشوط الأول" else "Half time",half!!,connect=true)
            }
            is ArchiveTimelineEntry.Event -> item("archive-event:${entry.moment.id}") {
                val goal=if(onComment!=null) commentatorGoal(match,entry.moment,language) else null
                ArchiveMoment(entry.moment,total,language,if(goal!=null && onComment!=null) { { onComment(goal) } } else null)
            }
        }
    }
    item("archive-end") {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart=14.dp,bottomEnd=14.dp))
            .background(Ninety.surface).padding(bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            if(stage.hasStarted && rows.isNotEmpty()) ArchiveMilestone(if(rtl) "بداية المباراة" else "Kickoff",null,connect=true)
            val count=total.home.toIntOrNull()?.let { h -> total.away.toIntOrNull()?.let { h+it } }
            val status=when {
                loading && moments.isEmpty() -> if(rtl) "جاري تحميل الأحداث…" else "Loading events…"
                stage==MatchTimelineStage.UPCOMING -> if(rtl) "الأحداث بتظهر بعد بداية المباراة." else "Events appear after kickoff."
                stage==MatchTimelineStage.OTHER && moments.isEmpty() ->
                    if(rtl) "تفاصيل الأحداث ما متاحة." else "Match events are unavailable."
                moments.isEmpty() && match.phase=="live" ->
                    if(rtl) "الأحداث بتظهر هنا لمن تصل من المصدر." else "Events will appear as they are reported."
                moments.isEmpty() -> if(rtl) "المصدر ما نشر تفاصيل الأحداث." else "The source has not published match events."
                count!=null && count>moments.count{it.type=="هدف"} ->
                    if(rtl) "المصدر ما نشر تفاصيل كل الأهداف." else "Some goal details were not provided."
                rows.none{it is ArchiveTimelineEntry.Event} ->
                    if(rtl) "ما في أحداث بارزة. افتح «عرض الكل»." else "No highlights. Try All events."
                else -> ""
            }
            if(status.isNotEmpty()) Text(status,color=Ninety.subtle,fontSize=12.sp,textAlign=TextAlign.Center,
                modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp))
        }
    }
    if(!details?.venue.isNullOrBlank()) item("archive-venue") {
        Text(details?.venue.orEmpty(),color=Ninety.subtle,fontSize=12.sp,modifier=Modifier.padding(horizontal=10.dp,vertical=12.dp))
    }
}

@Composable
private fun archiveRail(connect:Boolean=true):Modifier {
    val rail=Ninety.outline.copy(alpha=.68f)
    return Modifier.fillMaxWidth().background(Ninety.surface).drawBehind {
        if(connect) drawLine(rail,Offset(size.width*.5f,0f),Offset(size.width*.5f,size.height),1.dp.toPx())
    }
}

@Composable
private fun ArchiveMilestone(label:String,score:ScoreSides?,connect:Boolean,live:Boolean=false) {
    Box(archiveRail(connect).padding(vertical=5.dp),contentAlignment=Alignment.Center) {
        Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if(live) Ninety.liveBg else Ninety.scorePlate)
            .padding(horizontal=12.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Text(label,color=if(live) Ninety.live else Ninety.subtle,fontSize=11.sp)
            if(score!=null) ArchiveScore(score,Ninety.ink,12)
        }
    }
}

@Composable
private fun ArchiveMoment(moment:Moment,total:ScoreSides,language:NativeLanguage,onComment:(()->Unit)?) {
    val rtl=language.rtl
    val note=when(moment.note) {
        "free-kick" -> if(rtl) "ركلة حرة" else "Free kick"
        "penalty" -> if(rtl) "ركلة جزاء" else "Penalty"
        else -> ""
    }
    val eventColor=when(moment.type) {
        "بطاقة حمراء" -> Ninety.live
        "بطاقة صفراء" -> Ninety.gold
        "هدف ملغى" -> Ninety.live
        "مراجعة VAR" -> Ninety.gold
        "تبديل" -> Ninety.sync
        else -> Ninety.ink
    }
    val eventName=language.text(moment.type)
    val person=moment.person.takeIf{it.isNotBlank()}?.let(language::player) ?: eventName
    val score=archiveGoalScore(moment,total)
    Row(archiveRail().heightIn(min=58.dp).padding(vertical=4.dp,horizontal=9.dp),verticalAlignment=Alignment.Top) {
        if(moment.home) ArchiveMomentContent(Modifier.weight(1f),true,person,eventName,eventColor,
            moment,score,note,language,onComment) else Spacer(Modifier.weight(1f))
        Box(Modifier.widthIn(min=40.dp).padding(top=6.dp),contentAlignment=Alignment.Center) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(formattedArchiveMinute(moment.minute),color=Ninety.ink,fontSize=12.sp,fontFamily=Ninety.font,
                    fontWeight=FontWeight.Bold,softWrap=false,modifier=Modifier.background(Ninety.surface).padding(horizontal=3.dp))
            }
        }
        if(!moment.home) ArchiveMomentContent(Modifier.weight(1f),false,person,eventName,eventColor,
            moment,score,note,language,onComment) else Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ArchiveMomentContent(modifier:Modifier,start:Boolean,person:String,eventName:String,tint:Color,moment:Moment,
    score:ScoreSides?,note:String,language:NativeLanguage,onComment:(()->Unit)?) {
    val rtl=language.rtl
    Row(modifier.padding(top=4.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),
        verticalAlignment=Alignment.Top) {
        if(!start) ArchiveEventGlyph(moment.type,eventName,tint)
        Column(Modifier.weight(1f),horizontalAlignment=if(start) Alignment.End else Alignment.Start,
            verticalArrangement=Arrangement.spacedBy(2.dp)) {
            val align=if(start) TextAlign.End else TextAlign.Start
            if(moment.type=="هدف ملغى" && moment.person.isNotBlank()) Text(eventName,color=tint,fontSize=11.sp,lineHeight=14.sp,textAlign=align)
            Text(person,color=Ninety.ink,fontSize=12.sp,fontWeight=FontWeight.Bold,textAlign=align,lineHeight=16.sp)
            if(moment.assist.isNotBlank()) Text(language.player(moment.assist),color=Ninety.subtle,fontSize=11.sp,
                lineHeight=14.sp,textAlign=align)
            if(moment.outgoing.isNotBlank()) Text((if(rtl) "خرج: " else "Out: ")+language.player(moment.outgoing),
                color=Ninety.subtle,fontSize=10.sp,lineHeight=14.sp,textAlign=align)
            if(note.isNotBlank()) Text(note,color=Ninety.subtle,fontSize=10.sp,lineHeight=14.sp,textAlign=align)
            if(score!=null) ArchiveScore(score,Ninety.ink,11)
            if(onComment!=null) TextButton(onClick=onComment,contentPadding=PaddingValues(horizontal=4.dp,vertical=2.dp)) {
                Text(if(rtl) "علّق بصوتك" else "Record a reaction",color=Ninety.gold,fontSize=11.sp,
                    textAlign=align,lineHeight=13.sp)
            }
        }
        if(start) ArchiveEventGlyph(moment.type,eventName,tint)
    }
}

@Composable
private fun ArchiveEventGlyph(type:String,label:String,tint:Color) {
    Box(Modifier.size(16.dp).semantics { contentDescription=label },contentAlignment=Alignment.Center) {
        when(type) {
            "بطاقة صفراء","بطاقة حمراء" -> Box(Modifier.size(8.dp,12.dp).background(tint,RoundedCornerShape(1.5.dp)))
            "هدف ملغى" -> Text("⊘",color=tint,fontWeight=FontWeight.Bold,fontSize=14.sp)
            "مراجعة VAR" -> Text("V",color=tint,fontWeight=FontWeight.Bold,fontSize=12.sp)
            "تبديل" -> Text("⇄",color=tint,fontWeight=FontWeight.Bold,fontSize=13.sp)
            else -> Text("⚽︎",color=tint,fontSize=12.sp)
        }
    }
}
