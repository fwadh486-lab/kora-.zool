package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONObject
import java.net.URI

/** A real crest from the existing feed, never a fabricated club or league mark. */
@Composable
internal fun NinetyCrest(url:String,diameter:Dp) {
    var ready by remember(url){mutableStateOf(false)}
    Box(Modifier.size(diameter),contentAlignment=Alignment.Center) {
        if(!ready) CompositionLocalProviderColor(Ninety.subtle){NinetyNavIcon(5)}
        if(url.isNotBlank()) AsyncImage(url,null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit,
            onLoading={ready=false},onSuccess={ready=true},onError={ready=false})
    }
}

internal fun verifiedLeagueLogo(data:JSONObject,code:String):String {
    val leagues=data.optJSONArray("leagues")?:return ""
    val matches=(0 until leagues.length()).mapNotNull { leagues.optJSONObject(it) }.filter{it.optString("slug")==code}
    val logos=matches.singleOrNull()?.optJSONArray("logos")?:return ""
    return (0 until logos.length()).mapNotNull { logos.optJSONObject(it) }.firstNotNullOfOrNull { logo ->
        val url=logo.optString("href")
        val u=runCatching{URI(url)}.getOrNull()?:return@firstNotNullOfOrNull null
        val rel=logo.optJSONArray("rel")?:return@firstNotNullOfOrNull null
        if((0 until rel.length()).none{rel.optString(it)=="default"})return@firstNotNullOfOrNull null
        url.takeIf{u.scheme=="https"&&u.host=="a.espncdn.com"&&u.rawUserInfo==null&&u.port==-1&&u.rawQuery==null&&u.rawFragment==null&&
            Regex("/i/leaguelogos/soccer/[0-9]+/[0-9]+[.]png").matches(u.rawPath.orEmpty())}
    }.orEmpty()
}

internal data class SideBySideStat(val label:String,val home:String?,val away:String?)
internal fun pairMatchStats(stats:List<MatchStat>):List<SideBySideStat> = stats.filter{it.label.isNotBlank()}.groupBy{it.label}.mapNotNull{(label,rows)->
    val home=rows.filter{it.home}.map{it.shown}.distinct().singleOrNull()?.takeIf{it.isNotBlank()}
    val away=rows.filter{!it.home}.map{it.shown}.distinct().singleOrNull()?.takeIf{it.isNotBlank()}
    if(home==null&&away==null)null else SideBySideStat(label,home,away)
}
internal fun statPortion(row:SideBySideStat):Float? {
    fun number(s:String?)=s?.trim()?.removeSuffix("%")?.toDoubleOrNull()?.takeIf{it.isFinite()&&it>=0}
    val h=number(row.home)?:return null;val a=number(row.away)?:return null
    return if(h+a>0&&(h+a).isFinite()) (h/(h+a)).toFloat() else null
}

@Composable
internal fun NinetyMatchStats(match:Match,stats:List<MatchStat>) {
    val language=LocalNativeLanguage.current
    val rows=remember(stats){pairMatchStats(stats)}
    Column(Modifier.fillMaxWidth().background(Ninety.panel,Ninety.shapes.large).border(1.dp,Ninety.line,Ninety.shapes.large).padding(13.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)) {
        LText("الإحصائيات",color=Ninety.gold,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            MatchStatsTeam(match.home,match.homeLogo,Modifier.weight(1f));MatchStatsTeam(match.away,match.awayLogo,Modifier.weight(1f))
        }
        rows.forEach { row ->
            HorizontalDivider(color=Ninety.line)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(row.home?:"—",color=Ninety.ink,fontFamily=Ninety.font,fontWeight=FontWeight.Bold,fontSize=16.sp,modifier=Modifier.weight(1f),textAlign=TextAlign.Start)
                Text(language.text(row.label),color=Ninety.subtle,fontSize=13.sp,modifier=Modifier.weight(2.6f),textAlign=TextAlign.Center)
                Text(row.away?:"—",color=Ninety.ink,fontFamily=Ninety.font,fontWeight=FontWeight.Bold,fontSize=16.sp,modifier=Modifier.weight(1f),textAlign=TextAlign.End)
            }
            statPortion(row)?.let { fraction ->
                Row(Modifier.fillMaxWidth().height(5.dp).background(Ninety.line,Ninety.shapes.extraSmall),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                    if(fraction>0f) Spacer(Modifier.weight(fraction).fillMaxHeight().background(Ninety.selectionLine,Ninety.shapes.extraSmall))
                    if(fraction<1f) Spacer(Modifier.weight(1f-fraction).fillMaxHeight().background(Ninety.gold,Ninety.shapes.extraSmall))
                }
            }
        }
    }
}
@Composable private fun MatchStatsTeam(name:String,logo:String,modifier:Modifier) {
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        NinetyCrest(logo,30.dp)
        Text(LocalNativeLanguage.current.team(name),color=Ninety.ink,fontWeight=FontWeight.SemiBold,fontSize=13.sp,textAlign=TextAlign.Center)
    }
}
