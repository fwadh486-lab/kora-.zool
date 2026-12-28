package com.korazol.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun prettyPlayerRole(raw:String,language:NativeLanguage):String {
    val text=when(raw.trim().lowercase()){
        "g","gk","goalkeeper" -> "حارس مرمى"
        "d","df","defender" -> "مدافع"
        "cd","cb","central defender","centre back","center back" -> "قلب دفاع"
        "lb","ld","left back" -> "ظهير أيسر"
        "rb","rd","right back" -> "ظهير أيمن"
        "m","mf","midfielder" -> "وسط"
        "cm","central midfield","central midfielder" -> "وسط مركزي"
        "dm","defensive midfield","defensive midfielder" -> "وسط دفاعي"
        "am","attacking midfield","attacking midfielder" -> "وسط هجومي"
        "f","fw","forward" -> "مهاجم"
        "cf","st","centre forward","center forward","striker" -> "مهاجم صريح"
        "lw","left winger" -> "جناح أيسر"
        "rw","right winger" -> "جناح أيمن"
        else -> return raw
    }
    return language.text(text)
}

@Composable
internal fun NativePlayerPage(ref:NativePlayerRef,language:NativeLanguage,matches:List<Match>,
    openMatch:(Match)->Unit,back:()->Unit,compare:((NativePlayerRef)->Unit)?=null) {
    var info by remember(ref) { mutableStateOf<NativePlayerInfo?>(null) }
    var loading by remember(ref) { mutableStateOf(true) }
    var tab by rememberSaveable(ref) { mutableIntStateOf(0) }
    LaunchedEffect(ref) {
        loading=true
        info=fetchNativePlayerInfo(ref)
        loading=false
    }
    val facts=info?.facts
    val nations=info?.history.orEmpty().filter{it.national}
    val clubs=info?.history.orEmpty().filterNot{it.national}
    val name=facts?.fullName?.ifBlank{ref.player.name} ?: ref.player.name
    val jersey=facts?.shirt?.ifBlank{ref.player.number} ?: ref.player.number
    val role=prettyPlayerRole(facts?.position?.ifBlank{ref.player.pos} ?: ref.player.pos,language)
    val club=facts?.club?.ifBlank{ref.team.name} ?: ref.team.name
    val sameClub=isNativeTeam(ref.team,club,ref.team.crest,ref.team.league)
    val unknown=language.text("غير متوفر من المصدر")
    val licensed=nativeOpenPortrait(ref.player,ref.team)
    val portraitContext=LocalContext.current
    val portraitId=validPlayerId(ref.player.athleteId) ?: info?.athleteId?.let(::validPlayerId)
    val local=remember(ref,portraitId){portraitId?.let{bundledPortrait(portraitContext,ref.player.copy(athleteId=it))}}
    var fetchedCredit by remember(ref,portraitId){mutableStateOf<NativePortraitCredit?>(null)}
    LaunchedEffect(ref,portraitId) {
        if(portraitId!=null && licensed==null && local==null && ref.player.portraitCredit==null)
            fetchedCredit=fetchCommonsPortraits(listOf(ref.player.copy(athleteId=portraitId)),portraitContext)[portraitId]
    }
    val dynamicCredit=local ?: ref.player.portraitCredit ?: fetchedCredit
    val photo=licensed?.uri ?: dynamicCredit?.uri ?: facts?.photo?.takeIf{it.isNotBlank()} ?: ref.player.portrait
    val credit=licensed?.takeIf{it.uri==photo}
    val openCredit=dynamicCredit?.takeIf{it.uri==photo}
    val uriHandler=LocalUriHandler.current
    val now=System.currentTimeMillis()
    val upcoming=remember(matches,ref.team,sameClub) {
        if(sameClub) upcomingPlayerClubFixtures(ref.team,matches,now) else emptyList()
    }
    val factsGrid=listOf(
        language.text("المركز") to role.ifBlank{unknown},
        language.text("العمر") to (facts?.age?.let { if(language.rtl) "$it سنة" else "$it years" } ?: unknown),
        language.text("رقم القميص") to jersey.ifBlank{unknown},
        (if(language.rtl) "القدم المفضّلة" else "Preferred foot") to (facts?.foot?.let {
            if(language.rtl) when(it) {"Left" -> "اليسرى"; "Right" -> "اليمنى"; else -> "القدمان"} else it
        } ?: unknown),
        language.text("الطول") to (facts?.heightCm?.let{"$it "+language.text("سم")} ?: unknown),
        language.text("الوزن") to (facts?.weightKg?.let{"$it "+language.text("كجم")} ?: unknown)
    )
    val stats=facts?.stats.orEmpty().sortedBy { stat ->
        when(stat.label) {"أساسي (بديل)" -> 0; "الأهداف" -> 1; "التمريرات الحاسمة" -> 2; else -> 3}
    }
    LazyColumn(contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item("player-header") {
            TextButton(onClick=back){Text(language.text("رجوع"))}
            val shape=RoundedCornerShape(22.dp)
            Row(Modifier.fillMaxWidth().clip(shape)
                .background(Brush.horizontalGradient(listOf(Ninety.goldBg,Ninety.leaguePanel)))
                .padding(14.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                NativeLineupAvatar(photo,shirt=jersey,diameter=76.dp,profile=true)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    val number=jersey.takeIf{it.isNotBlank()}?.let { if(language.rtl) "رقم $it" else "No. $it" }
                    val summary=listOfNotNull(role.takeIf{it.isNotBlank()},number).joinToString(" · ")
                    if(summary.isNotBlank()) Text(summary,color=Ninety.gold,fontSize=Ninety.readable(11,1),fontWeight=FontWeight.Bold)
                    Text(language.player(name),color=Ninety.ink,fontSize=Ninety.readable(22,1),fontWeight=FontWeight.Black)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        if(sameClub && ref.team.crest.isNotBlank()) AsyncImage(ref.team.crest,null,Modifier.size(17.dp))
                        Text(language.team(club),color=Ninety.ink,fontSize=Ninety.readable(12,1))
                    }
                    if(nations.isNotEmpty()) Text(nations.joinToString(" · "){language.team(it.name)},
                        color=Ninety.subtle,fontSize=Ninety.readable(11,1),maxLines=2,overflow=TextOverflow.Ellipsis)
                }
            }
            if(openCredit!=null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={uriHandler.openUri(openCredit.source)},modifier=Modifier.weight(1f)) {
                    Text((if(language.rtl) "الصورة: " else "Photo: ")+openCredit.author+" · "+openCredit.taken+
                        (if(openCredit.uri.startsWith("file:///android_asset/portrait-catalog/")) if(language.rtl)" · قص وتصغير" else " · Cropped/resized" else ""),color=Ninety.subtle,fontSize=10.sp)
                }
                TextButton(onClick={uriHandler.openUri(openCredit.licenseUrl)}) {Text(openCredit.license,color=Ninety.subtle,fontSize=10.sp)}
            }
            if(credit!=null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),
                verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={uriHandler.openUri(credit.source)},modifier=Modifier.weight(1f)) {
                    Text((if(language.rtl) "الصورة: " else "Photo: ")+credit.author+" · "+credit.taken+
                        (if(language.rtl) " · قصّ للصورة" else " · Cropped"),color=Ninety.subtle,fontSize=10.sp)
                }
                TextButton(onClick={uriHandler.openUri(credit.licenseUrl)}) {
                    Text(credit.license,color=Ninety.subtle,fontSize=10.sp)
                }
            }
        }
        if(compare!=null) item("player-compare") {
            OutlinedButton(onClick={compare(ref)},modifier=Modifier.fillMaxWidth()) {
                Text(if(language.rtl) "مقارنة اللاعبين" else "Compare players",fontWeight=FontWeight.Bold)
            }
        }
        item("player-tabs") {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                val labels=if(language.rtl) listOf("نظرة عامة","المباريات","الإحصائيات")
                    else listOf("Overview","Fixtures","Statistics")
                labels.forEachIndexed { index,label ->
                    TextButton(onClick={tab=index},modifier=Modifier.weight(1f).background(
                        if(tab==index) Ninety.goldBg else Ninety.panel,RoundedCornerShape(10.dp)),
                        contentPadding=PaddingValues(3.dp)) {
                        Text(label,color=if(tab==index) Ninety.gold else Ninety.ink,fontSize=Ninety.readable(12,1),textAlign=TextAlign.Center)
                    }
                }
            }
        }
        if(loading) item("player-progress") { LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=Ninety.gold) }
        if(tab==0) item("player-facts") {
            PlayerPanel(if(language.rtl) "تفاصيل اللاعب" else "Player details") {
                PlayerTiles(factsGrid,unknown)
                facts?.citizenship?.takeIf{it.isNotBlank()}?.let{PlayerInfoLine(language.text("الجنسية"),language.team(it))}
                facts?.birth?.takeIf{it.isNotBlank()}?.let{PlayerInfoLine(language.text("تاريخ الميلاد"),it)}
                facts?.birthplace?.takeIf{it.isNotBlank()}?.let{PlayerInfoLine(language.text("مكان الميلاد"),it)}
                if(nations.isNotEmpty()) PlayerInfoLine(language.text("المنتخبات التي مثّلها"),
                    nations.joinToString(" · "){language.team(it.name)})
            }
        }
        if(tab==0 || tab==2) {
            val displayed=if(tab==0) stats.take(3) else stats
            if(displayed.isNotEmpty() || (!loading && tab==2)) item("player-season") {
                PlayerPanel(language.text("إحصائيات الموسم")) {
                    facts?.season?.takeIf{it.isNotBlank()}?.let{Text(it,color=Ninety.subtle,fontSize=Ninety.readable(11,1))}
                    if(displayed.isEmpty()) Text(unknown,color=Ninety.subtle,fontSize=Ninety.readable(12,1))
                    else PlayerTiles(displayed.map { language.text(it.label) to it.value },unknown,highlight=true)
                }
            }
        }
        if(tab==0 || tab==1) {
            val games=if(tab==0) upcoming.take(1) else upcoming
            if(games.isNotEmpty() || tab==1) item("player-fixtures") {
                PlayerPanel(if(tab==0) language.text("المباراة القادمة") else
                    if(language.rtl) "مباريات النادي القادمة" else "Upcoming club fixtures") {
                    if(games.isEmpty()) Text(unknown,color=Ninety.subtle,fontSize=Ninety.readable(12,1))
                    games.forEach { PlayerFixture(it,language,openMatch) }
                }
            }
        }
        if(!loading && tab==0) item("player-transfer") {
            val move=info?.latestTransfer
            PlayerPanel(language.text("آخر انتقال مؤكد")) {
                if(move==null) Text(unknown,color=Ninety.subtle,fontSize=Ninety.readable(12,1))
                else {
                    PlayerInfoLine(language.text("من"),language.team(move.from))
                    PlayerInfoLine(language.text("إلى"),language.team(move.to))
                    PlayerInfoLine(language.text("التاريخ"),move.date)
                    val type=when(move.type.lowercase()) {
                        "undisclosed" -> "القيمة غير معلنة"
                        "free","free transfer" -> "انتقال مجاني"
                        "loan" -> "إعارة"
                        "loan return","end of loan" -> "نهاية الإعارة"
                        else -> "انتقال"
                    }
                    Text(language.text(type),color=Ninety.subtle,fontSize=Ninety.readable(11,1))
                    if(move.amount.isNotBlank() && !move.amount.equals("undisclosed",true))
                        PlayerInfoLine(language.text("القيمة"),move.amount)
                }
            }
        }
        if(tab==0 && clubs.isNotEmpty()) item("player-career-title") {
            Text(language.text("المسيرة مع الأندية"),color=Ninety.gold,fontWeight=FontWeight.Bold)
        }
        if(tab==0) items(clubs,key={"player-career:"+it.id}) { c ->
            Row(Modifier.fillMaxWidth().background(Ninety.panel,RoundedCornerShape(10.dp)).padding(10.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(language.team(c.name),modifier=Modifier.weight(1f),color=Ninety.ink,fontSize=13.sp)
                Text(c.seasons,color=Ninety.subtle,fontSize=Ninety.readable(11,1))
            }
        }
    }
}

@Composable
private fun PlayerPanel(title:String,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(Ninety.panel,RoundedCornerShape(15.dp)).padding(11.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(title,color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=Ninety.readable(14,1))
        content()
    }
}

@Composable
private fun PlayerTiles(tiles:List<Pair<String,String>>,unknown:String,highlight:Boolean=false) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
        val cols=if(maxWidth<272.dp || scale>1.20f) 2 else 3
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            tiles.chunked(cols).forEach { row ->
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    row.forEach { (label,value) ->
                        val shape=RoundedCornerShape(9.dp)
                        val dark=Ninety.referenceDark
                        val tile=Modifier.weight(1f).heightIn(min=if(dark) 61.dp else 53.dp)
                            .background(if(dark) Ninety.darkPlayerTile else Ninety.leaguePanel,shape)
                            .let{if(dark) it.border(1.dp,Ninety.darkPlayerTileLine,shape) else it}
                        Column(tile.padding(horizontal=if(dark) 5.dp else 4.dp,vertical=if(dark) 6.dp else 5.dp),
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            Text(if(value==unknown) "—" else value,color=if(highlight) Ninety.gold else Ninety.ink,
                                fontSize=if(highlight) 18.sp else Ninety.readable(14,1),fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                            Text(label,color=Ninety.subtle,fontSize=10.sp,textAlign=TextAlign.Center)
                        }
                    }
                    repeat(cols-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}

@Composable
private fun PlayerFixture(game:Match,language:NativeLanguage,openMatch:(Match)->Unit) {
    val time=remember(game.date,language) {
        nativeInstant(game.date)?.let{SimpleDateFormat("EEE d MMM · HH:mm",language.locale).format(it)}.orEmpty()
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable{openMatch(game)}.padding(5.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
        listOf(game.home to game.homeLogo,game.away to game.awayLogo).forEachIndexed { index,(name,logo) ->
            if(index==1) Text(time,color=Ninety.gold,fontSize=10.sp,textAlign=TextAlign.Center,modifier=Modifier.weight(1.1f))
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                if(logo.isNotBlank()) AsyncImage(logo,null,Modifier.size(26.dp))
                Text(language.team(name),color=Ninety.ink,fontSize=Ninety.readable(11,1),textAlign=TextAlign.Center,maxLines=2,
                    overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PlayerInfoLine(label:String,value:String) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,modifier=Modifier.weight(1f),color=Ninety.subtle,fontSize=Ninety.readable(11,1))
        Text(value,modifier=Modifier.weight(1f),color=Ninety.ink,fontSize=Ninety.readable(12,1),textAlign=TextAlign.End)
    }
}
