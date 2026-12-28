package com.korazol.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private fun openTeamReference(ctx:Context,url:String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
}

private fun shareNativeTeam(ctx:Context,team:NativeTeamRef,label:String) {
    val league=mapOf("eng.1" to "en","esp.1" to "es","ksa.1" to "sa","sud.1" to "sd",
        "uefa.champions" to "cl","uefa.europa" to "uel","afc.champions" to "afccl","caf.champions" to "cafcl",
        "ger.1" to "de","ita.1" to "it","fra.1" to "fr","eng.2" to "eng2","ned.1" to "nl","por.1" to "pt",
        "bra.1" to "br","qat.1" to "qa","rwa.1" to "rw")[team.league] ?: team.league
    val link=Uri.parse("https://fwadh486-lab.github.io/kora-.zool/team-details.html").buildUpon()
        .appendQueryParameter("team",team.name).appendQueryParameter("league",league).build()
    val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"$label\n$link")
    runCatching {ctx.startActivity(Intent.createChooser(send,null))}
}

private fun memberRef(member:NativeSquadPlayer,team:NativeTeamRef,credits:Map<String,NativePortraitCredit> = emptyMap()):NativePlayerRef {
    val player=Player(member.name,member.shirt,"",member.position,athleteId=member.id,portrait=member.photo)
    return NativePlayerRef(player.copy(portrait=nativeOpenPortrait(player,team)?.uri ?: member.photo).withCommonsPortrait(credits),team)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NativeTeamPage(team:NativeTeamRef,matches:List<Match>,favorites:Set<String>,toggle:(String)->Unit,
    onMatch:(Match)->Unit,onPlayer:(NativePlayerRef)->Unit,onTeam:(NativeTeamRef)->Unit,
    onCompetition:(String)->Unit,openAlertSettings:()->Unit,back:()->Unit) {
    val language=LocalNativeLanguage.current
    val ctx=LocalContext.current
    val label=language.team(team.name)
    val related=remember(team,matches) {
        matches.filter{matchedTeamSide(team,it)!=null}.sortedBy { nativeInstant(it.date)?.time ?: Long.MAX_VALUE }
    }
    val recent=remember(related){related.filter{it.phase=="finished"&&nativeInstant(it.date)!=null}.asReversed()}
    val upcoming=remember(related){related.filter{it.phase=="upcoming"}}
    val live=remember(related){related.filter{it.phase=="live"}}

    val detail by rememberNativeTeamDetail(team)
    val dashboard=detail.dashboard
    var coachDirectory by remember(team){mutableStateOf<CoachDirectoryEntry?>(null)}
    LaunchedEffect(team) { coachDirectory=fetchCoachDirectoryEntry(team) }
    val competitions=remember(team,related,dashboard.league){
        (listOf(dashboard.league,team.league)+related.map{it.code}).distinct().filter{it in boardLeagues}
    }
    val leagueLabel=boardLeagues[dashboard.league.ifBlank{team.league}] ?: "البطولات"
    val followed=remember(team,favorites){favorites.any { nativeFollowTeamKeys(it).any(nativeFollowTeamKeys(team.name)::contains) }}
    fun toggleFollowing() {
        val saved=favorites.firstOrNull { nativeFollowTeamKeys(it).any(nativeFollowTeamKeys(team.name)::contains) }
        toggle(saved ?: arTeam(team.name))
    }
    var main by rememberSaveable(team.name,team.league){mutableStateOf("details")}
    var page by rememberSaveable(team.name,team.league){mutableStateOf("summary")}
    var squadCredits by remember(team){mutableStateOf(emptyMap<String,NativePortraitCredit>())}
    LaunchedEffect(main,detail.squad,team) {
        if(main=="squad") {
            val missing=detail.squad.map{memberRef(it,team).player}.filter{!it.portrait.startsWith("file:///android_asset/open-portraits/")}
            if(missing.isNotEmpty()){
                squadCredits=missing.mapNotNull{p->bundledPortrait(ctx,p)?.let{p.athleteId to it}}.toMap()
                squadCredits=fetchCommonsPortraits(missing,ctx)
            }
        }
    }

    var alertPrompt by remember{mutableStateOf(false)}
    var transferRows by remember(team){mutableStateOf<LeagueTeamMoves?>(null)}
    var transferLoading by remember(team){mutableStateOf(leagueTeamMarket(team)!=null)}
    var news by remember(team,language){mutableStateOf<List<FootballHeadline>?>(null)}
    val scroll=rememberLazyListState()
    val jump=rememberCoroutineScope()
    fun showPane(key:String) { page=key; jump.launch{scroll.scrollToItem(1)} }
    fun showTop(key:String) { main=key; jump.launch{scroll.scrollToItem(1)} }
    LaunchedEffect(team) {
        transferRows=fetchLeagueTeamMoves(team)
        transferLoading=false
    }
    LaunchedEffect(main,team,language) {
        if(main=="news") {
            val keys=nativeFollowTeamKeys(team.name).map{playerNameKey(it)}.filter{it.length>=4}
            news=withContext(Dispatchers.IO) {
                try {fetchFootballHeadlines(if(language.rtl) FootballNewsSource.ARABIC else FootballNewsSource.ENGLISH)
                    .filter{headline->val headlineKey=playerNameKey(headline.title);keys.any(headlineKey::contains)}}
                catch(e:CancellationException){throw e} catch(_:Exception){emptyList()}
            }
        }
    }
    if(alertPrompt) AlertDialog(onDismissRequest={alertPrompt=false},
        title={LText("تنبيهات الفريق")},text={LText("تابع الفريق واختَر أنواع الإشعارات البتوصلك من الإعدادات.")},
        confirmButton={TextButton(onClick={alertPrompt=false;openAlertSettings()}){LText("إعدادات التنبيهات")}},
        dismissButton={if(!followed) TextButton(onClick={toggleFollowing();alertPrompt=false}){LText("تابع الفريق")}})
    Column(Modifier.fillMaxSize()) {
        Surface(color=Ninety.appBar) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min=50.dp).padding(horizontal=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=back,contentPadding=PaddingValues(horizontal=7.dp)){LText("رجوع",fontSize=12.sp)}
                Text(label,modifier=Modifier.weight(1f),color=Ninety.ink,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                TextButton(onClick={alertPrompt=true},contentPadding=PaddingValues(horizontal=4.dp)){LText("تنبيهات",fontSize=11.sp)}
                TextButton(onClick={toggleFollowing()},contentPadding=PaddingValues(horizontal=4.dp)){
                    Text(if(followed)"★" else "☆",color=Ninety.gold,fontSize=21.sp)
                }
                TextButton(onClick={shareNativeTeam(ctx,team,label)},contentPadding=PaddingValues(horizontal=4.dp)){LText("مشاركة",fontSize=11.sp)}
            }
        }
        LazyColumn(Modifier.weight(1f),state=scroll,contentPadding=PaddingValues(bottom=20.dp),
            verticalArrangement=Arrangement.spacedBy(7.dp)) {
            item("club-identity") {
                Column(Modifier.fillMaxWidth().background(Ninety.appBar).padding(start=12.dp,end=12.dp,top=9.dp,bottom=15.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    NinetyCrest(team.crest,88.dp)
                    Text(label,color=Ninety.ink,fontSize=25.sp,fontWeight=FontWeight.Bold)
                    OutlinedButton(onClick={toggleFollowing()},shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Ninety.gold)){
                        LText(if(followed) "متابَع" else "متابعة",fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                    }
                    dashboard.profile?.let { Text(language.text("تأسس في")+" "+it.founded,color=Ninety.subtle,fontSize=13.sp) }
                    if(dashboard.profile==null) LText(leagueLabel,color=Ninety.subtle,fontSize=12.sp)
                }
            }
            stickyHeader("club-tabs") {
                Column(Modifier.fillMaxWidth().background(Ninety.appBar)) {
                    TeamTopTabs(listOf("details" to "التفاصيل","news" to "أخبار الفريق","squad" to "اللاعبون"),main,::showTop)
                    if(main=="details") {
                        HorizontalDivider(color=Ninety.line)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
                            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf("summary" to "نظرة عامة","games" to "المباريات","ranking" to "الترتيب",
                                "numbers" to "الإحصائيات","transfers" to "الانتقالات").forEach { (key,title) ->
                                FilterChip(selected=page==key,onClick={showPane(key)},label={LText(title,fontSize=11.sp)})
                            }
                        }
                    }
                }
            }
            when(main) {
                "news" -> {
                    val headlines=news
                    if(headlines==null) item{LinearProgressIndicator(Modifier.fillMaxWidth().padding(13.dp),color=Ninety.gold)}
                    else if(headlines.isEmpty()) item{TeamBox("أخبار الفريق"){LText("ما في أخبار متاحة للفريق هسّي.",color=Ninety.subtle)}}
                    else items(headlines,key={it.url}){ article ->
                        TeamBox("أخبار الفريق",headlineVisible=false) {
                            Text(article.title,Modifier.fillMaxWidth().clickable(role=Role.Button){openTeamReference(ctx,article.url)}
                                .padding(vertical=8.dp),color=Ninety.ink,fontWeight=FontWeight.Bold)
                            Text(if(language.rtl) "سكاي نيوز عربية" else "BBC Sport",color=Ninety.subtle,fontSize=10.sp)
                        }
                    }
                }
                "squad" -> {
                    if(detail.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(12.dp),color=Ninety.gold) }
                    else if(detail.squad.isEmpty()) item { TeamBox("اللاعبون"){LText("قائمة اللاعبين غير متاحة من المصدر.",color=Ninety.subtle)} }
                    detail.squad.groupBy{it.positionGroup}.forEach { (group,members)->
                        item("group:$group") { LText(when(group){"G"->"الحراس";"D"->"المدافعون";"M"->"الوسط";"F"->"المهاجمون";else->"اللاعبون"},
                            Modifier.padding(horizontal=15.dp),Ninety.gold,fontWeight=FontWeight.Bold) }
                        items(members,key={it.id}) { member ->
                            val ref=memberRef(member,team,squadCredits)
                            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp).clip(RoundedCornerShape(10.dp)).background(Ninety.panel)
                                .clickable(role=Role.Button){onPlayer(ref)}.padding(horizontal=10.dp,vertical=7.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                NativeLineupAvatar(ref.player.portrait,diameter=36.dp)
                                Column(Modifier.weight(1f).padding(horizontal=7.dp)){
                                    Text(language.player(member.name),color=Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.Bold)
                                    Text(prettyPlayerRole(member.position,language),color=Ninety.subtle,fontSize=11.sp)
                                }
                                Text(member.shirt.ifBlank{"—"},color=Ninety.gold,fontWeight=FontWeight.Bold)
                            }
                        }
                    }
                }
                else -> when(page) {
                    "games" -> {
                        if(related.isEmpty()) item {TeamBox("المباريات"){LText("ما في مباريات مطابقة من المصادر المتاحة",color=Ninety.subtle)}}
                        for((name,bucket) in listOf("شغّالة الآن" to live,"المباريات القادمة" to upcoming,"جميع النتائج" to recent)){
                            if(bucket.isEmpty())continue
                            item("games:$name"){LText(name,Modifier.padding(horizontal=14.dp),Ninety.gold,fontWeight=FontWeight.Bold)}
                            items(bucket,key={"team-game:${it.code}:${it.id}"}){m->Box(Modifier.padding(horizontal=12.dp)){MatchCard(m){onMatch(m)}}}
                        }
                    }
                    "ranking" -> item("full-ranking") {
                        TeamRanking(dashboard,team,leagueLabel,false,detail.loading,onTeam,null)
                    }
                    "numbers" -> {
                        item("full-team-numbers"){TeamNumbers(dashboard,leagueLabel,false,detail.loading,onTeam,null)}
                        item("full-player-numbers"){TeamLeaders(dashboard,team,leagueLabel,false,detail.loading,onPlayer,null)}
                    }
                    "transfers" -> item("full-transfers"){TeamTransfers(team,transferRows,transferLoading,false,null)}
                    else -> {
                        item("team-facts"){
                            TeamBox("تفاصيل الفريق") {
                                if(detail.loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).clickable(role=Role.Button){
                                        onCompetition(dashboard.league.ifBlank{team.league})
                                    }.padding(5.dp)) {
                                        LText("البطولة الرئيسية",color=Ninety.subtle,fontSize=11.sp)
                                        LText(leagueLabel,color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp)
                                    }
                                    Column(Modifier.weight(1f).padding(5.dp),horizontalAlignment=Alignment.CenterHorizontally,
                                        verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                        DashboardCoachPortrait(dashboard.profile,coachDirectory) { openTeamReference(ctx,it) }
                                    }
                                }
                                HorizontalDivider(color=Ninety.line)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()) {
                                    TeamFactValue("الملعب",dashboard.stadium.ifBlank{"—"},Modifier.weight(1f))
                                    TeamFactValue("معدل الأعمار",dashboard.averageAge?.let{String.format(language.locale,"%.1f",it)} ?: "—",Modifier.weight(1f))
                                    TeamFactValue("البلد",language.text(dashboard.country).ifBlank{"—"},Modifier.weight(.75f))
                                }
                            }
                        }
                        item("last-match"){
                            TeamBox("المباراة الأخيرة") {
                                val last=recent.firstOrNull()
                                if(last==null)LText("غير متوفر من المصدر",color=Ninety.subtle)
                                else MatchCard(last){onMatch(last)}
                            }
                        }
                        if(upcoming.isNotEmpty()) item("next-match"){
                            TeamBox("المباراة القادمة"){
                                upcoming.firstOrNull()?.let { m ->
                                    MatchCard(m){onMatch(m)}
                                    PersonalMatchPrediction(m)
                                }
                            }
                        }
                        item("observed-competitions"){
                            TeamBox("البطولات") {
                                competitions.forEach { code ->
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role=Role.Button){onCompetition(code)}
                                        .padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(5)}
                                        LText(boardLeagues.getValue(code),Modifier.weight(1f),Ninety.ink,fontSize=13.sp)
                                        if(code==dashboard.league.ifBlank{team.league})LText("البطولة الرئيسية",color=Ninety.subtle,fontSize=10.sp)
                                        CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(9)}
                                    }
                                }
                            }
                        }
                        item("preview-ranking"){TeamRanking(dashboard,team,leagueLabel,true,detail.loading,onTeam,{showPane("ranking")})}
                        item("preview-players"){TeamLeaders(dashboard,team,leagueLabel,true,detail.loading,onPlayer,{showPane("numbers")})}
                        item("preview-numbers"){TeamNumbers(dashboard,leagueLabel,true,detail.loading,onTeam,{showPane("numbers")})}
                        item("preview-transfers"){TeamTransfers(team,transferRows,transferLoading,true,{showPane("transfers")})}
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamTopTabs(rows:List<Pair<String,String>>,selected:String,pick:(String)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        rows.forEach{(k,title)->
            Column(Modifier.weight(1f).clickable(role=Role.Tab){pick(k)},horizontalAlignment=Alignment.CenterHorizontally) {
                LText(title,Modifier.padding(vertical=9.dp),if(k==selected)Ninety.selectionInk else Ninety.subtle,
                    fontSize=14.sp,fontWeight=if(k==selected)FontWeight.Bold else FontWeight.Normal,maxLines=1)
                Box(Modifier.fillMaxWidth().height(2.dp).background(if(k==selected)Ninety.selectionLine else Ninety.appBar))
            }
        }
    }
}

@Composable
private fun TeamBox(title:String,headlineVisible:Boolean=true,content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(12.dp)
    Surface(modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp),shape=shape,color=Ninety.panel,
        border=androidx.compose.foundation.BorderStroke(1.dp,Ninety.line)) {
        Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(headlineVisible){LText(title,color=Ninety.gold,fontWeight=FontWeight.Bold,fontSize=16.sp);HorizontalDivider(color=Ninety.line)}
            content()
        }
    }
}

@Composable private fun TeamFactValue(caption:String,value:String,modifier:Modifier) {
    Column(modifier.padding(horizontal=3.dp,vertical=3.dp)) {
        Text(value,color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        LText(caption,color=Ninety.subtle,fontSize=10.sp)
    }
}

@Composable
private fun TeamRanking(data:TeamDashboard,team:NativeTeamRef,league:String,compact:Boolean,loading:Boolean,
    onTeam:(NativeTeamRef)->Unit,more:(()->Unit)?) {
    val l=LocalNativeLanguage.current
    TeamBox("جدول الترتيب") {
        LText(league,color=Ninety.subtle,fontSize=11.sp)
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)
        else if(data.table.isEmpty()) LText("الترتيب غير متاح من المصدر حالياً.",color=Ninety.subtle)
        else {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("#",color=Ninety.gold,fontSize=11.sp,modifier=Modifier.width(23.dp))
                LText("الفريق",Modifier.weight(1f),Ninety.subtle,fontSize=10.sp)
                listOf("لعب","له : عليه","الفارق","النقاط").forEach { LText(it,Modifier.width(39.dp),Ninety.subtle,fontSize=9.sp,textAlign=TextAlign.Center) }
            }
            val own=data.table.firstOrNull{isNativeTeam(team,it.ref.name,it.ref.crest,it.ref.league)}
            val rows=if(compact&&own!=null&&own.rank>3) (data.table.take(2)+own).distinct() else if(compact)data.table.take(3) else data.table
            rows.forEach { line ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if(line==own)Ninety.goldBg else Ninety.scorePlate)
                    .clickable(role=Role.Button){onTeam(line.ref)}.padding(vertical=6.dp,horizontal=2.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(line.rank.toString(),color=Ninety.gold,modifier=Modifier.width(21.dp),fontSize=11.sp)
                    AsyncImage(line.ref.crest,null,Modifier.size(19.dp))
                    Text(l.team(line.ref.name),color=Ninety.ink,modifier=Modifier.weight(1f).padding(horizontal=4.dp),
                        maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=11.sp)
                    val score=if(line.gf!=null&&line.ga!=null)"\u2066${line.gf}:${line.ga}\u2069" else "—"
                    listOf(line.played.toString(),score,line.diff?.toString() ?: "—",line.points?.toString() ?: "—")
                        .forEachIndexed{index,value->Text(value,color=if(index==3)Ninety.gold else Ninety.ink,
                            modifier=Modifier.width(39.dp),fontSize=11.sp,textAlign=TextAlign.Center)}
                }
            }
            if(more!=null) TextButton(onClick=more){LText("اعرض الترتيب كاملاً")}
        }
    }
}

@Composable
private fun TeamLeaders(data:TeamDashboard,team:NativeTeamRef,league:String,compact:Boolean,loading:Boolean,
    onPlayer:(NativePlayerRef)->Unit,more:(()->Unit)?) {
    var assists by rememberSaveable(team.name){mutableStateOf(false)}
    val lang=LocalNativeLanguage.current
    val rows=if(assists)data.assists else data.goals
    TeamBox("أفضل اللاعبين") {
        LText(league,color=Ninety.subtle,fontSize=11.sp)
        TeamTopTabs(listOf("goals" to "الأهداف","assists" to "الصناعة"),if(assists)"assists" else "goals"){assists=it=="assists"}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)
        else if(rows.isEmpty()) LText("الإحصائيات غير متاحة من المصدر.",color=Ninety.subtle)
        else if(compact) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            rows.take(3).forEach{ entry ->
                val ref=memberRef(entry.player,team)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).clickable(role=Role.Button){onPlayer(ref)}
                    .padding(horizontal=2.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    NativeLineupAvatar(ref.player.portrait,diameter=48.dp)
                    Text(entry.count.toString(),color=Ninety.gold,fontSize=16.sp,fontWeight=FontWeight.Bold)
                    Text(lang.player(entry.player.name),color=Ninety.ink,fontSize=11.sp,maxLines=2,
                        overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
                }
            }
        } else rows.forEach{ entry ->
            val ref=memberRef(entry.player,team)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).clickable(role=Role.Button){onPlayer(ref)}
                .padding(5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                NativeLineupAvatar(ref.player.portrait,diameter=32.dp)
                Text(lang.player(entry.player.name),Modifier.weight(1f),Ninety.ink,fontSize=13.sp)
                Text(entry.count.toString(),color=Ninety.gold,fontWeight=FontWeight.Bold)
            }
        }
        if(more!=null && rows.isNotEmpty())TextButton(onClick=more){LText("كل الإحصائيات")}
    }
}

@Composable
private fun TeamNumbers(data:TeamDashboard,league:String,compact:Boolean,loading:Boolean,
    onTeam:(NativeTeamRef)->Unit,more:(()->Unit)?) {
    var category by rememberSaveable{mutableStateOf("goals")}
    val language=LocalNativeLanguage.current
    val rows=data.table.mapNotNull{line->
        val count=when(category){"against"->line.ga;"diff"->line.diff;else->line.gf}
        count?.takeIf { line.played>0 }?.let { Triple(line,it,it.toDouble()/line.played) }
    }.let{ if(category=="against")it.sortedBy{r->r.third} else it.sortedByDescending{r->r.third} }
    TeamBox("أفضل الفرق") {
        LText(league,color=Ninety.subtle,fontSize=11.sp)
        TeamTopTabs(listOf("goals" to "أهداف","against" to "أهداف مستقبلة","diff" to "فارق الأهداف"),category){category=it}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)
        else if(rows.isEmpty()) LText("الإحصائيات غير متاحة من المصدر.",color=Ninety.subtle)
        else (if(compact)rows.take(3) else rows).forEachIndexed { index,(line,total,average)->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Ninety.scorePlate)
                .clickable(role=Role.Button){onTeam(line.ref)}.padding(7.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Text((index+1).toString(),color=Ninety.gold,fontSize=11.sp)
                AsyncImage(line.ref.crest,null,Modifier.size(25.dp))
                Column(Modifier.weight(1f)) {
                    Text(language.team(line.ref.name),color=Ninety.ink,fontSize=13.sp,fontWeight=FontWeight.Bold)
                    Text(language.text("الإجمالي")+": "+total,color=Ninety.subtle,fontSize=10.sp)
                }
                Text(String.format(language.locale,"%.2f",average),color=Ninety.gold,fontSize=14.sp,fontWeight=FontWeight.Bold)
            }
        }
        if(rows.isNotEmpty())LText("المعدل لكل مباراة",color=Ninety.subtle,fontSize=10.sp)
        if(more!=null && rows.isNotEmpty())TextButton(onClick=more){LText("كل الإحصائيات")}
    }
}

@Composable
private fun TeamTransfers(team:NativeTeamRef,entries:LeagueTeamMoves?,loading:Boolean,compact:Boolean,more:(()->Unit)?) {
    val ctx=LocalContext.current
    val lang=LocalNativeLanguage.current
    var incoming by rememberSaveable(team.name){mutableStateOf(true)}
    val selection=entries?.entries.orEmpty().filter{it.incoming==incoming}
    TeamBox("آخر الانتقالات") {
        TeamTopTabs(listOf("in" to "القادمون","out" to "المغادرون"),if(incoming)"in" else "out"){incoming=it=="in"}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=Ninety.gold)
        else if(selection.isEmpty()) LText("ما في انتقالات مؤكدة ظاهرة من المصدر.",color=Ninety.subtle,fontSize=12.sp)
        else (if(compact)selection.take(3) else selection).forEach { move ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Ninety.scorePlate).padding(7.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(lang.player(move.player),color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=12.sp)
                    Text(lang.team(move.otherClub)+" · "+move.date,color=Ninety.subtle,fontSize=10.sp)
                }
                LText(when(move.type.lowercase(java.util.Locale.ROOT)){"loan"->"إعارة";"free"->"انتقال مجاني";else->"انتقال"},
                    color=Ninety.gold,fontSize=10.sp)
            }
        }
        if(more!=null && selection.isNotEmpty())TextButton(onClick=more){LText("كل الانتقالات")}
        if(!compact || selection.isEmpty()) leagueTeamMarket(team)?.let{ url->
            TextButton(onClick={openTeamReference(ctx,url)}){LText("فتح سجل الانتقالات الرسمي")}
        }
    }
}


@Composable
private fun PersonalMatchPrediction(match:Match) {
    val ctx=LocalContext.current
    val key="vote:${match.code}:${match.id}"
    val prefs=remember(ctx){ctx.getSharedPreferences("native_local_team_predictions",Context.MODE_PRIVATE)}
    var vote by remember(key){mutableStateOf(prefs.getString(key,"").orEmpty())}
    val l=LocalNativeLanguage.current
    LText("من سيفوز؟",color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
        listOf("home" to l.team(match.home),"draw" to l.text("تعادل"),"away" to l.team(match.away)).forEach{(id,name)->
            FilterChip(selected=vote==id,onClick={
                // Private prediction, never report fabricated totals or percentages.
                if(prefs.all.size>=150 && vote.isBlank())prefs.edit().clear().apply()
                vote=if(vote==id)"" else id
                prefs.edit().putString(key,vote).apply()
            },label={Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=10.sp)},modifier=Modifier.weight(1f))
        }
    }
    LText("توقع شخصي محفوظ على جهازك.",color=Ninety.subtle,fontSize=10.sp)
}
