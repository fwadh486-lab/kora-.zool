package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.SimpleDateFormat

internal data class PrematchHistory(
    val home:List<TeamOutcome>,
    val away:List<TeamOutcome>,
    val meetings:List<Match>
)

internal fun prematchHistory(match:Match,board:List<Match>,now:Long):PrematchHistory {
    val end=minOf(nativeInstant(match.date)?.time ?: now,now)
    val home=NativeTeamRef(match.home,match.homeLogo,match.code)
    val away=NativeTeamRef(match.away,match.awayLogo,match.code)
    val available=board.asSequence()
        .filter{it.phase=="finished" && !(it.id==match.id && it.provider==match.provider)}
        .mapNotNull{m->nativeInstant(m.date)?.time?.takeIf{it<end}?.let{it to m}}
        .sortedByDescending{it.first}
        .distinctBy{Triple(it.first,arTeam(it.second.home),arTeam(it.second.away))}
        .map{it.second}.toList()
    return PrematchHistory(
        available.mapNotNull{teamOutcome(home,it)?.first}.take(5),
        available.mapNotNull{teamOutcome(away,it)?.first}.take(5),
        available.filter{other ->
            val h=matchedTeamSide(home,other)
            val a=matchedTeamSide(away,other)
            h!=null && a!=null && h!=a && teamOutcome(home,other)!=null
        }.take(3)
    )
}

@Composable
internal fun NativePrematchOverview(match:Match,details:MatchDetails?,board:List<Match>,
    noSpoilers:Boolean,homeRank:NativeTeamRank?,awayRank:NativeTeamRank?) {
    val language=LocalNativeLanguage.current
    fun local(ar:String,en:String)=if(language.rtl) ar else en
    val kickoff=remember(match.date,language) {
        nativeInstant(match.date)?.let{
            SimpleDateFormat(if(language.rtl) "EEEE، d MMMM · HH:mm" else "EEEE, d MMMM · HH:mm",language.locale).format(it)
        }
    }
    val knownVenue=details?.venue?.trim()?.takeIf{it.isNotBlank() && !it.equals("null",true)}?.let {
        if(language.rtl && it.equals("Stamford Bridge",true)) "ستامفورد بريدج" else it
    }
    val history=remember(match.id,match.date,match.code,match.home,match.away,match.homeLogo,match.awayLogo,board,noSpoilers) {
        if(noSpoilers) PrematchHistory(emptyList(),emptyList(),emptyList()) else prematchHistory(match,board,System.currentTimeMillis())
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        PreviewPanel(local("معلومات المباراة","Match information")) {
            if(kickoff!=null) PreviewFact(0,local("الموعد","Kickoff"),kickoff)
            PreviewFact(5,local("البطولة","Competition"),language.text(match.league),accent=true)
            details?.round?.let{PreviewFact(7,local("الجولة","Round"),it.toString())}
            if(knownVenue!=null) PreviewFact(8,local("الملعب","Venue"),knownVenue)
        }
        if(history.home.isNotEmpty() || history.away.isNotEmpty()) PreviewPanel(local("أداء الفريقين","Recent form")) {
            Text(local("آخر النتائج المتاحة · حتى ٥ لكل فريق","Latest available results · up to 5 per team"),
                color=Ninety.subtle,fontSize=11.sp)
            PreviewForm(match.home,match.homeLogo,history.home)
            PreviewForm(match.away,match.awayLogo,history.away)
        }
        if(homeRank!=null || awayRank!=null) PreviewPanel(local("ترتيب الفريقين","League positions")) {
            if(homeRank!=null) PreviewRank(match.home,match.homeLogo,homeRank)
            if(awayRank!=null) PreviewRank(match.away,match.awayLogo,awayRank)
        }
        if(history.meetings.isNotEmpty()) PreviewPanel(local("المواجهات المباشرة","Head-to-head")) {
            history.meetings.forEach { game ->
                val goals=scoreSides(game.score)
                Row(Modifier.fillMaxWidth().background(Ninety.scorePlate,RoundedCornerShape(8.dp)).padding(8.dp),
                    horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(language.team(game.home),Modifier.weight(1f),color=Ninety.ink,fontSize=12.sp,textAlign=TextAlign.Center)
                    Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                        Text(goals.home,color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.Bold)
                        Text(":",color=Ninety.subtle,fontSize=14.sp)
                        Text(goals.away,color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.Bold)
                    }
                    Text(language.team(game.away),Modifier.weight(1f),color=Ninety.ink,fontSize=12.sp,textAlign=TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PreviewPanel(title:String,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(Ninety.panel,RoundedCornerShape(15.dp)).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(title,color=Ninety.ink,fontSize=Ninety.readable(14),fontWeight=FontWeight.Bold)
        content()
    }
}

@Composable
private fun PreviewFact(icon:Int,label:String,value:String,accent:Boolean=false) {
    Row(Modifier.fillMaxWidth().background(Ninety.scorePlate,RoundedCornerShape(9.dp)).padding(8.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(icon)}
        Column(Modifier.weight(1f)) {
            Text(label,color=Ninety.subtle,fontSize=11.sp)
            Text(value,color=if(accent) Ninety.gold else Ninety.ink,fontSize=Ninety.readable(12,1),
                fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PreviewForm(name:String,crest:String,form:List<TeamOutcome>) {
    val lang=LocalNativeLanguage.current
    Row(Modifier.fillMaxWidth().padding(vertical=2.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if(crest.isNotBlank()) AsyncImage(crest,null,Modifier.size(19.dp))
        Text(lang.team(name),Modifier.weight(1f),color=Ninety.ink,fontSize=12.sp)
        if(form.isEmpty()) Text("—",color=Ninety.subtle)
        form.forEach { result ->
            val (ar,en,c)=when(result) {
                TeamOutcome.WIN -> Triple("فوز","Win",Ninety.sync)
                TeamOutcome.DRAW -> Triple("تعادل","Draw",Ninety.gold)
                TeamOutcome.LOSS -> Triple("خسارة","Loss",Ninety.live)
            }
            val label=if(lang.rtl) ar else en
            Box(Modifier.size(22.dp).background(Ninety.scorePlate,RoundedCornerShape(5.dp))
                .semantics { contentDescription=label },contentAlignment=Alignment.Center) {
                Text(label.take(1),color=c,fontSize=11.sp,fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PreviewRank(name:String,crest:String,entry:NativeTeamRank) {
    val lang=LocalNativeLanguage.current
    Row(Modifier.fillMaxWidth().background(Ninety.scorePlate,RoundedCornerShape(9.dp)).padding(8.dp),
        horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("#"+entry.rank,color=Ninety.gold,fontWeight=FontWeight.Bold,fontSize=14.sp)
        if(crest.isNotBlank()) AsyncImage(crest,null,Modifier.size(21.dp))
        Column(Modifier.weight(1f)) {
            Text(lang.team(name),color=Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
            entry.group.takeIf{it.isNotBlank()}?.let{Text(it,color=Ninety.subtle,fontSize=10.sp)}
        }
        entry.points?.let{Text(if(lang.rtl) "$it نقطة" else "$it pts",color=Ninety.subtle,fontSize=12.sp)}
    }
}
