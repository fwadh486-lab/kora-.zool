package com.korazol.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private fun NativeLanguage.c(ar:String,en:String)=if(rtl)ar else en

@Composable
internal fun NativePlayerComparePage(first:NativePlayerRef?,language:NativeLanguage,matches:List<Match>,back:()->Unit) {
    var a by remember(first){mutableStateOf(first)}
    var b by remember(first){mutableStateOf<NativePlayerRef?>(null)}
    var pick by remember(first){mutableStateOf<Int?>(null)}
    val currentA=a
    val currentB=b
    var profileA by remember(currentA){mutableStateOf<NativeCompareProfile?>(null)}
    var profileB by remember(currentB){mutableStateOf<NativeCompareProfile?>(null)}
    var loadA by remember(currentA){mutableStateOf(currentA!=null)}
    var loadB by remember(currentB){mutableStateOf(currentB!=null)}
    var retryA by remember(currentA){mutableIntStateOf(0)}
    var retryB by remember(currentB){mutableIntStateOf(0)}
    LaunchedEffect(currentA,retryA) {
        profileA=null;if(currentA!=null){loadA=true;profileA=fetchNativeCompareProfile(currentA)};loadA=false
    }
    LaunchedEffect(currentB,retryB) {
        profileB=null;if(currentB!=null){loadB=true;profileB=fetchNativeCompareProfile(currentB)};loadB=false
    }
    val pa=profileA
    val pb=profileB
    val codes=remember(pa,pb,currentA,currentB,matches) {
        if(pa!=null&&pb!=null&&currentA!=null&&currentB!=null&&pa.id!=pb.id)
            playerCompareScopes(pa,pb,currentA.team,currentB.team,matches) else emptyList()
    }
    var desiredCode by remember(currentA,currentB) { mutableStateOf<String?>(null) }
    val code=desiredCode?.takeIf{it in codes} ?: codes.firstOrNull()
    var result by remember(pa,pb,code){mutableStateOf<NativeCompareResult?>(null)}
    var fetchLoading by remember(pa,pb,code){mutableStateOf(pa!=null&&pb!=null&&code!=null)}
    var retry by remember(pa,pb,code){mutableIntStateOf(0)}
    LaunchedEffect(pa,pb,code,retry) {
        result=null
        if(pa!=null&&pb!=null&&code!=null){fetchLoading=true;result=fetchNativeCompareResult(code,pa,pb)}
        fetchLoading=false
    }
    if(pick!=null) {
        val other=if(pick==0)currentB else currentA
        NativeComparePicker(language,matches,other,
            preferred=if(pick==0)currentA?.team else currentB?.team ?: currentA?.team,
            onPlayer={if(pick==0)a=it else b=it;pick=null},back={pick=null})
        return
    }
    LazyColumn(contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            TextButton(onClick=back){Text(language.c("رجوع","Back"))}
            Text(language.c("مقارنة اللاعبين","Player comparison"),color=Ninety.ink,
                fontSize=Ninety.readable(22,2),fontWeight=FontWeight.Black)
            Text(language.c("نفس البطولة والموسم والمرحلة","Same competition, season and phase"),
                color=Ninety.subtle,fontSize=12.sp)
        }
        item {
            ComparePanel {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    ComparePlayerCard(currentA,pa,loadA,language,Ninety.gold,Modifier.weight(1f),{pick=0},{retryA++})
                    Text("VS",color=Ninety.subtle,fontWeight=FontWeight.Black,fontSize=13.sp)
                    ComparePlayerCard(currentB,pb,loadB,language,Ninety.selectionLine,Modifier.weight(1f),{pick=1},{retryB++})
                }
            }
        }
        if(loadA||loadB) item { LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold) }
        when {
            currentA==null||currentB==null -> item {
                ComparePanel{Text(language.c("اختر لاعبين من الفرق المتاحة لبدء المقارنة.","Choose two players from available teams."),
                    color=Ninety.subtle,fontSize=14.sp)}
            }
            loadA||loadB -> Unit
            pa==null||pb==null -> item {
                ComparePanel{Text(language.c("تعذّر التحقق من هوية أحد اللاعبين. الأرقام غير متاحة.","Could not verify one player's identity. Statistics unavailable."),
                    color=Ninety.subtle,fontSize=13.sp)}
            }
            pa.id==pb.id -> item { ComparePanel{Text(language.c("اختر لاعبين مختلفين.","Select two different players."),color=Ninety.subtle)} }
            codes.isEmpty() -> item {
                ComparePanel {
                    Text(language.c("لا تتوفر بطولة مشتركة للّاعبين من المصادر الحالية.","No common competition available for these players."),color=Ninety.subtle)
                    Text(language.c("لا نخلط أرقام دوريين أو موسمين مختلفين.","Different leagues or seasons are never mixed."),color=Ninety.subtle,fontSize=12.sp)
                }
            }
            else -> {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        codes.forEach { option ->
                            FilterChip(selected=code==option,onClick={desiredCode=option},
                                label={Text(language.text(boardLeagues[option]?:option),fontSize=12.sp)})
                        }
                    }
                }
                if(fetchLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold) }
                if(!fetchLoading) item {
                    val stats=result
                    ComparePanel {
                        val scope=stats?.scope
                        Text(language.c("الإحصائيات","Statistics"),color=Ninety.gold,fontSize=Ninety.readable(17,1),fontWeight=FontWeight.Bold)
                        if(stats==null||scope==null) {
                            Text(language.c("لم يؤكد المصدر الموسم والمرحلة الحالية لهذه البطولة.","The source did not verify the current season and phase."),color=Ninety.subtle,fontSize=13.sp)
                            TextButton(onClick={retry++}){Text(language.c("إعادة المحاولة","Retry"))}
                        } else {
                            Text(scope.season,color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp)
                            Text(comparePhaseLabel(scope.phase,language),color=Ninety.subtle,fontSize=12.sp)
                            NativeCompareMetric.values().forEach { metric ->
                                CompareStatLine(metric,stats.first[metric],stats.second[metric],language)
                            }
                            if(stats.first.isEmpty()||stats.second.isEmpty()) {
                                Text(language.c("لا تتوفر مشاركة مؤكدة لأحد اللاعبين في هذه المرحلة؛ جرّب بطولة أخرى.","One player has no verified participation in this phase; try another competition."),color=Ninety.subtle,fontSize=12.sp)
                                TextButton(onClick={retry++}){Text(language.c("تحديث البيانات","Refresh data"))}
                            }
                            Text(language.c("الشرطة (—) تعني غير متوفر، وليست صفراً. المصدر: ESPN.","— means unavailable, not zero. Source: ESPN."),color=Ninety.subtle,fontSize=11.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun comparePhaseLabel(phase:String,language:NativeLanguage):String {
    if(!language.rtl)return phase
    val name=when(phase.lowercase()) {
        "league phase"->"مرحلة الدوري"
        "regular season"->"الموسم العادي"
        "group stage"->"دور المجموعات"
        "round of 16"->"دور الـ16"
        "knockout round playoffs"->"ملحق الأدوار الإقصائية"
        "quarterfinals"->"ربع النهائي"
        "semifinals"->"نصف النهائي"
        "final"->"النهائي"
        else->phase
    }
    return name
}

@Composable
private fun ComparePanel(body:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().background(Ninety.panel,shape).border(1.dp,Ninety.line,shape).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=body)
}

@Composable
private fun ComparePlayerCard(ref:NativePlayerRef?,profile:NativeCompareProfile?,loading:Boolean,language:NativeLanguage,
    accent:Color,modifier:Modifier,choose:()->Unit,retry:()->Unit) {
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        val uriHandler=LocalUriHandler.current
        val ctx=LocalContext.current
        val confirmedId=profile?.id ?: ref?.player?.athleteId?.let(::validPlayerId)
        val local=remember(ref,confirmedId){if(ref!=null&&confirmedId!=null)bundledPortrait(ctx,ref.player.copy(athleteId=confirmedId))else null}
        val supplied=ref?.let{p->p.player.portraitCredit?.takeIf{confirmedId!=null && p.player.athleteId==confirmedId}}
        var credit by remember(ref,confirmedId){mutableStateOf<NativePortraitCredit?>(null)}
        LaunchedEffect(profile,ref,confirmedId) {
            if(profile!=null && profile.openPortrait==null && local==null && supplied==null && ref!=null)
                credit=fetchCommonsPortraits(listOf(ref.player.copy(athleteId=profile.id)),ctx)[profile.id]
        }
        val licensed=profile?.openPortrait
        val approvedCredit=local ?: supplied ?: credit
        val verifiedRefPhoto=if(ref!=null&&confirmedId!=null)
            nativePortraitUrl(ref.player.portrait,confirmedId).ifBlank{verifiedWorkerPortrait(ref.player.portrait)}
            else ""
        val portrait=licensed?.uri ?: approvedCredit?.uri ?: profile?.facts?.photo?.takeIf{it.isNotBlank()} ?: verifiedRefPhoto
        val name=profile?.facts?.fullName ?: ref?.player?.name.orEmpty()
        val shirt=profile?.facts?.shirt.orEmpty()
        Box(Modifier.size(86.dp).border(2.dp,accent,CircleShape),contentAlignment=Alignment.Center) {
            NativeLineupAvatar(portrait,shirt=shirt,diameter=80.dp,profile=false)
        }
        Text(if(name.isBlank())language.c("اختر لاعباً","Choose a player") else language.player(name),
            color=Ninety.ink,fontSize=Ninety.readable(14,1),fontWeight=FontWeight.Bold,
            textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
        if(profile!=null) {
            if(profile.facts.club.isNotBlank()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                if(profile.crest.isNotBlank()) AsyncImage(profile.crest,null,Modifier.size(19.dp).padding(end=3.dp))
                Text(language.team(profile.facts.club),color=Ninety.subtle,fontSize=11.sp,
                    maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
            }
            val position=prettyPlayerRole(profile.facts.position,language)
            if(position.isNotBlank()) Text(position,color=accent,fontSize=11.sp,fontWeight=FontWeight.Bold,
                textAlign=TextAlign.Center)
        }
        if(licensed!=null) {
            TextButton(onClick={uriHandler.openUri(licensed.source)},contentPadding=PaddingValues(2.dp)){
                Text(licensed.author+" · "+licensed.license,color=Ninety.subtle,fontSize=9.sp,textAlign=TextAlign.Center)
            }
        } else if(approvedCredit!=null && portrait==approvedCredit.uri) {
            TextButton(onClick={uriHandler.openUri(approvedCredit.source)},contentPadding=PaddingValues(2.dp)){
                Text(approvedCredit.author+" · "+approvedCredit.taken,color=Ninety.subtle,fontSize=9.sp,textAlign=TextAlign.Center)
            }
            TextButton(onClick={uriHandler.openUri(approvedCredit.licenseUrl)},contentPadding=PaddingValues(2.dp)){
                Text(approvedCredit.license+(if(approvedCredit.uri.startsWith("file:///android_asset/")) language.c(" · قص وتصغير"," · Cropped/resized") else ""),color=Ninety.subtle,fontSize=9.sp,textAlign=TextAlign.Center)
            }
        }
        if(ref!=null && profile==null && !loading) TextButton(onClick=retry,contentPadding=PaddingValues(2.dp)){
            Text(language.c("إعادة التحقق","Retry identity"),color=Ninety.subtle,fontSize=10.sp)
        }
        OutlinedButton(onClick=choose,modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=5.dp,vertical=4.dp)){
            Text(if(ref==null)language.c("اختيار +","Select +") else language.c("تغيير","Change"),fontSize=12.sp)
        }
    }
}
@Composable
private fun CompareStatLine(metric:NativeCompareMetric,a:Int?,b:Int?,language:NativeLanguage) {
    val first=Ninety.gold
    val second=Ninety.selectionLine
    val barTrack=Ninety.line
    val denom=if(a!=null&&b!=null) maxOf(a,b,1).toFloat() else null
    Column(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(a?.toString()?:"—",modifier=Modifier.weight(.75f),color=if(a==null)Ninety.subtle else first,
                fontSize=Ninety.readable(15,1),fontWeight=FontWeight.Black,textAlign=TextAlign.Start)
            Text(if(language.rtl)metric.ar else metric.en,modifier=Modifier.weight(2f),color=Ninety.ink,fontSize=12.sp,
                textAlign=TextAlign.Center,maxLines=2)
            Text(b?.toString()?:"—",modifier=Modifier.weight(.75f),color=if(b==null)Ninety.subtle else second,
                fontSize=Ninety.readable(15,1),fontWeight=FontWeight.Black,textAlign=TextAlign.End)
        }
        if(denom!=null&&a!=null&&b!=null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val shape=RoundedCornerShape(7.dp)
            Box(Modifier.weight(1f).height(6.dp).clip(shape).background(barTrack),contentAlignment=Alignment.CenterStart) {
                if(a>0)Box(Modifier.fillMaxHeight().fillMaxWidth(a/denom).background(first,shape))
            }
            Box(Modifier.weight(1f).height(6.dp).clip(shape).background(barTrack),contentAlignment=Alignment.CenterEnd) {
                if(b>0)Box(Modifier.fillMaxHeight().fillMaxWidth(b/denom).background(second,shape))
            }
        }
    }
}
@Composable
private fun NativeComparePicker(language:NativeLanguage,matches:List<Match>,other:NativePlayerRef?,
    preferred:NativeTeamRef?,onPlayer:(NativePlayerRef)->Unit,back:()->Unit) {
    var code by remember{mutableStateOf<String?>(preferred?.league?.takeIf{it in boardLeagues})}
    var team by remember{mutableStateOf<NativeTeamRef?>(null)}
    var search by remember{mutableStateOf("")}
    val currentCode=code
    val currentTeam=team
    var directory by remember(currentCode){mutableStateOf<List<NativeTeamRef>>(emptyList())}
    var directoryLoading by remember(currentCode){mutableStateOf(currentCode!=null)}
    var directoryRetry by remember(currentCode){mutableIntStateOf(0)}
    var roster by remember(currentTeam){mutableStateOf<List<NativeSquadPlayer>>(emptyList())}
    var rosterLoading by remember(currentTeam){mutableStateOf(currentTeam!=null)}
    var rosterRetry by remember(currentTeam){mutableIntStateOf(0)}
    LaunchedEffect(currentCode,directoryRetry) {
        directory=emptyList()
        if(currentCode!=null){directoryLoading=true;directory=compareTeamDirectory(currentCode)}
        directoryLoading=false
    }
    LaunchedEffect(currentTeam,rosterRetry) {
        roster=emptyList()
        if(currentTeam!=null){rosterLoading=true;roster=fetchLineupSquad(currentTeam)}
        rosterLoading=false
    }
    fun up(){
        search=""
        when{team!=null->team=null;code!=null->code=null;else->back()}
    }
    BackHandler { up() }
    val used=remember(directory,matches,currentCode,preferred) {
        if(currentCode==null) emptyList() else
            competitionHubTeams(currentCode,directory,matches).ifEmpty{listOfNotNull(preferred?.takeIf{it.league==currentCode})}
    }
    // Filter local choices; search is never sent to a provider.
    fun matchesQuery(vararg labels:String):Boolean {
        val query=playerNameKey(search)
        return query.isBlank()||labels.any{playerNameKey(it).contains(query)}
    }
    LazyColumn(contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        item {
            TextButton(onClick=::up){Text(language.c("رجوع","Back"))}
            Text(when{currentTeam!=null->language.team(currentTeam.name)
                currentCode!=null->language.text(boardLeagues[currentCode]?:currentCode)
                else->language.c("اختر بطولة","Choose a competition")},
                color=Ninety.ink,fontSize=Ninety.readable(20,2),fontWeight=FontWeight.Black)
            Text(when {currentTeam!=null->language.c("اختر اللاعب","Choose a player")
                currentCode!=null->language.c("اختر الفريق","Choose a team")
                else->language.c("اختيار اللاعب من قائمة الفريق","Choose a player from a team roster")},
                fontSize=12.sp,color=Ninety.subtle)
            OutlinedTextField(value=search,onValueChange={search=it.take(80)},modifier=Modifier.fillMaxWidth(),
                singleLine=true,label={Text(language.c("بحث","Search"))})
        }
        when {
            currentTeam!=null -> {
                if(rosterLoading)item{LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)}
                val rows=roster.filter{matchesQuery(it.name,language.player(it.name))}
                if(!rosterLoading && rows.isEmpty()) item {
                    ComparePanel { Text(language.c("لا تتوفر قائمة لاعبين مطابقة من المصدر.","No matching roster players available from the source."),color=Ninety.subtle)
                        TextButton(onClick={rosterRetry++}){Text(language.c("إعادة المحاولة","Retry"))} }
                }
                items(rows,key={it.id}) { member ->
                    val ctx=LocalContext.current
                    val raw=Player(member.name,member.shirt,member.photo,member.position,
                        athleteId=member.id,portrait=member.photo)
                    val known=remember(member){bundledPortrait(ctx,raw)}
                    val selected=known?.let{raw.copy(portrait=it.uri,portraitCredit=it)}?:raw
                    val candidate=NativePlayerRef(selected,currentTeam)
                    val duplicate=sameCompareSelection(other,candidate)
                    val shape=RoundedCornerShape(12.dp)
                    Row(Modifier.fillMaxWidth().clip(shape).background(Ninety.panel)
                        .clickable(enabled=!duplicate){onPlayer(candidate)}.padding(10.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        NativeLineupAvatar(selected.portrait,shirt=member.shirt,diameter=41.dp)
                        Column(Modifier.weight(1f)) {
                            Text(language.player(member.name),fontWeight=FontWeight.Bold,color=Ninety.ink,fontSize=14.sp)
                            Text(prettyPlayerRole(member.position,language),color=Ninety.subtle,fontSize=11.sp)
                            if(known!=null)Text(known.author+" · "+known.license,color=Ninety.subtle,fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        if(duplicate)Text(language.c("مختار","Selected"),color=Ninety.subtle,fontSize=10.sp)
                    }
                }
            }
            currentCode!=null -> {
                if(directoryLoading)item{LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)}
                val teams=used.filter{matchesQuery(it.name,language.team(it.name))}.sortedBy{language.team(it.name)}
                if(!directoryLoading&&directory.isEmpty())item{
                    Text(language.c("قائمة المصدر غير متاحة؛ تعرض الفرق الموجودة في المباريات فقط.","Source directory unavailable; showing available fixture teams."),
                        color=Ninety.subtle,fontSize=12.sp)
                    TextButton(onClick={directoryRetry++}){Text(language.c("إعادة المحاولة","Retry"))}
                }
                if(!directoryLoading&&teams.isEmpty())item{Text(language.c("لا توجد فرق مطابقة.","No matching teams."),color=Ninety.subtle)}
                items(teams,key={it.league+":"+it.name}) { club ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.panel)
                        .clickable {team=club;search=""}.padding(12.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        if(club.crest.isNotBlank())AsyncImage(club.crest,null,Modifier.size(35.dp))
                        Text(language.team(club.name),color=Ninety.ink,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                    }
                }
            }
            else -> {
                val options=boardLeagues.entries.filter{matchesQuery(it.value,language.text(it.value),it.key)}
                items(options,key={it.key}){ entry ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ninety.panel)
                        .clickable{code=entry.key;search=""}.padding(12.dp)) {
                        Text(language.text(entry.value),color=Ninety.ink,fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
    }
}
