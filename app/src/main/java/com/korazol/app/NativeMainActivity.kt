package com.korazol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

val Gold = Color(0xFFE8B93E)
val Bg = Color(0xFF0D0D0D)
val Card = Color(0xFF1C262B)
val Card2 = Color(0xFF232D33)

data class Player(val name:String,val number:String,val photo:String,val pos:String)
data class Match(val id:String,val league:String,val code:String,val home:String,val away:String,val homeLogo:String,val awayLogo:String,val date:String,val status:String,val score:String)

class NativeMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationSounds.installChannels(this)
        try { com.google.firebase.FirebaseApp.initializeApp(this, com.google.firebase.FirebaseOptions.Builder().setApiKey("AIzaSyABiNQQvqOQryKL-WklHSRGMHx9nSTtAzs").setApplicationId("1:177027984448:android:130d933a771ebe6a2343a5").setProjectId("kora-zol").setGcmSenderId("177027984448").build()) } catch (_: Exception) {}
        if (android.os.Build.VERSION.SDK_INT>=33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),7)
        val fav = getSharedPreferences("kz",0).getStringSet("favTeams",emptySet()) ?: emptySet()
        val prefs = org.json.JSONObject().put("teams", org.json.JSONArray(fav.toList())).put("matches", org.json.JSONArray()).put("leagues", org.json.JSONArray(listOf("sd","sa","en","es","cl","cafcl"))).put("selectionRule","any").put("favoriteMatchesEnabled",true).put("types", org.json.JSONArray(listOf("goal","kickoff","halftime","fulltime","yellow","red"))).put("allLive",false).put("language","ar")
        NativePush.command(this,"enable",prefs) { }
        setContent { App() }
    }
}

suspend fun fetchMatches(): List<Match> = withContext(Dispatchers.IO) {
    val leagues = mapOf("eng.1" to "الدوري الإنجليزي","esp.1" to "الدوري الإسباني","ksa.1" to "الدوري السعودي","sud.1" to "الدوري السوداني","uefa.champions" to "دوري أبطال أوروبا","qat.1" to "الدوري القطري","ger.1" to "الدوري الألماني","ita.1" to "الدوري الإيطالي","fra.1" to "الدوري الفرنسي","caf.champions" to "دوري أبطال أفريقيا","afc.champions" to "دوري أبطال آسيا","uefa.europa" to "الدوري الأوروبي","uefa.europa.conf" to "دوري المؤتمر الأوروبي","eng.fa" to "كأس إنجلترا","esp.copa_del_rey" to "كأس إسبانيا","ned.1" to "الدوري الهولندي","por.1" to "الدوري البرتغالي","bra.1" to "الدوري البرازيلي","usa.1" to "الدوري الأمريكي")
    val out = mutableListOf<Match>()
    for ((code,name) in leagues) {
        try {
            val cal = java.util.Calendar.getInstance()
            for (offset in -3..1) {
            val c2 = cal.clone() as java.util.Calendar; c2.add(java.util.Calendar.DAY_OF_YEAR, offset)
            val ds = SimpleDateFormat("yyyyMMdd",Locale.US).format(c2.time)
            val text = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/$code/scoreboard?dates="+ds).readText()
            val events = JSONObject(text).optJSONArray("events") ?: continue
            for (i in 0 until events.length()) {
                val e = events.getJSONObject(i)
                val comp = e.optJSONArray("competitions")?.optJSONObject(0) ?: continue
                val teams = comp.optJSONArray("competitors") ?: continue
                var home=""; var away=""; var hl=""; var al=""; var hs=""; var aws=""
                for (j in 0 until teams.length()) {
                    val t = teams.getJSONObject(j); val team = t.optJSONObject("team") ?: continue
                    if (t.optString("homeAway")=="home") { home=team.optString("displayName"); hl=team.optString("logo"); hs=t.optString("score") }
                    else { away=team.optString("displayName"); al=team.optString("logo"); aws=t.optString("score") }
                }
                val st = e.optJSONObject("status")?.optJSONObject("type")?.optString("shortDetail") ?: ""
                out.add(Match(e.optString("id"),name,code,home,away,hl,al,e.optString("date"),st,if(hs.isEmpty()) "" else "$hs - $aws"))
            }
            }
        } catch (_: Exception) {}
    }
    out.distinctBy { it.id }.sortedBy { it.date }
}

suspend fun fetchLineup(m:Match, homeSide:Boolean): List<Player> = withContext(Dispatchers.IO) {
    try {
        val text = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/"+m.code+"/summary?event="+m.id).readText()
        val rosters = JSONObject(text).optJSONArray("rosters") ?: return@withContext emptyList()
        for (i in 0 until rosters.length()) {
            val r = rosters.getJSONObject(i)
            if ((r.optString("homeAway")=="home") != homeSide) continue
            val list = r.optJSONArray("roster") ?: continue
            val out = mutableListOf<Player>()
            for (j in 0 until list.length()) {
                val p = list.getJSONObject(j); if (!p.optBoolean("starter")) continue
                val a = p.optJSONObject("athlete") ?: continue
                out.add(Player(a.optString("displayName"), p.optString("jersey"), a.optJSONObject("headshot")?.optString("href") ?: "", p.optJSONObject("position")?.optString("abbreviation") ?: ""))
            }
            if (out.size>=10) return@withContext out
        }
    } catch (_: Exception) {}
    emptyList()
}

suspend fun fetchStats(m:Match): List<String> = withContext(Dispatchers.IO) {
    try {
        val text = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/"+m.code+"/summary?event="+m.id).readText()
        val teams = JSONObject(text).optJSONObject("boxscore")?.optJSONArray("teams") ?: return@withContext emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until teams.length()) {
            val t = teams.getJSONObject(i)
            val name = t.optJSONObject("team")?.optString("displayName") ?: ""
            val stats = t.optJSONArray("statistics") ?: continue
            for (j in 0 until minOf(stats.length(),6)) {
                val st = stats.getJSONObject(j)
                out.add(name+": "+st.optString("label")+" "+st.optString("displayValue"))
            }
        }
        out
    } catch (_: Exception) { emptyList() }
}

@Composable
fun App() {
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<Match?>(null) }
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    var onboarded by remember { mutableStateOf(ctx0.getSharedPreferences("kz",0).getBoolean("onboarded",false)) }
    MaterialTheme(colorScheme = darkColorScheme(primary=Gold, background=Bg, surface=Card)) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF171717)) {
                    listOf("اليوم" to "📅","مباشر" to "📡","متابعتي" to "⭐","أخبار" to "📰","الترتيب" to "🏆","الإعدادات" to "⚙️").forEachIndexed { i,(label,icon) ->
                        NavigationBarItem(selected=tab==i, onClick={tab=i;selected=null},
                            icon={Text(icon)}, label={Text(label,fontSize=11.sp)},
                            colors=NavigationBarItemDefaults.colors(selectedIconColor=Gold,selectedTextColor=Gold,indicatorColor=Color(0xFF2A2110)))
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(Bg)) {
                if (!onboarded) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("اختر فرقك المفضلة", color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Black)
                        listOf("الهلال السوداني","المريخ","الهلال السعودي","النصر","الأهلي","الزمالك","ريال مدريد","برشلونة","مانشستر سيتي","ليفربول","أرسنال","بايرن ميونخ").forEach { team ->
                            var sel by remember { mutableStateOf(ctx0.getSharedPreferences("kz",0).getStringSet("favTeams",emptySet())?.contains(team)==true) }
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if(sel) Gold else Card).clickable{sel=!sel; val prefs=ctx0.getSharedPreferences("kz",0); val cur=(prefs.getStringSet("favTeams",emptySet())?:emptySet()).toMutableSet(); if(sel) cur.add(team) else cur.remove(team); prefs.edit().putStringSet("favTeams",cur).apply()}.padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                                Text(team, color=if(sel) Color.Black else Color.White, modifier=Modifier.weight(1f), fontWeight=FontWeight.Bold)
                                Text(if(sel) "✓" else "＋", color=if(sel) Color.Black else Gold, fontWeight=FontWeight.Black)
                            }
                        }
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gold).clickable{ ctx0.getSharedPreferences("kz",0).edit().putBoolean("onboarded",true).apply(); onboarded=true }.padding(16.dp), contentAlignment=Alignment.Center){ Text("ابدأ المتابعة", color=Color.Black, fontWeight=FontWeight.Black) }
                    }
                } else
                AnimatedContent(targetState = selected, transitionSpec = {
                    slideInHorizontally { it/3 } + fadeIn() togetherWith slideOutHorizontally { -it/3 } + fadeOut()
                }, label="nav") { m ->
                    if (m!=null) MatchPage(m) { selected=null } else when(tab){5->SettingsPage();4->StandingsPage();3->NewsPage();else->Home(tab){selected=it}}
                }
            }
        }
    }
}

@Composable
fun Home(tab:Int, open:(Match)->Unit) {
    var matches by remember { mutableStateOf<List<Match>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf<String?>(null) }
    val hctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(tab) { loading=true; matches=fetchMatches(); loading=false }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF151515)).padding(16.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Gold).padding(horizontal=10.dp,vertical=6.dp)){ Text("90+", color=Color.Black, fontSize=22.sp, fontWeight=FontWeight.Black) }
                Spacer(Modifier.width(8.dp)); Text("SCORE", color=Color.White, fontSize=22.sp, fontWeight=FontWeight.Black)
                Spacer(Modifier.weight(1f)); Text("🔔", fontSize=20.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("⚽ مباريات اليوم", color=Color.White, fontSize=20.sp, fontWeight=FontWeight.Black)
            Text(matches.size.toString()+" مباراة · شغالة الآن أولاً", color=Color.Gray, fontSize=12.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value=query,onValueChange={query=it},placeholder={Text("ابحث عن فريق أو بطولة")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("كورة السودان" to "الدوري السوداني","المفضلة" to "","جدول المباريات" to "","البطولات" to "","الأقسام" to "").forEach { (label,q) ->
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if(section==label) Gold else Card).clickable{section=label; query=q}.padding(horizontal=12.dp,vertical=8.dp)){ Text(label,color=if(section==label) Color.Black else Gold,fontSize=12.sp,fontWeight=FontWeight.Bold) }
                }
            }
        }
        if (section!=null && section!="كورة السودان") {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("› رجوع", color=Gold, modifier=Modifier.clickable{section=null;query=""}.padding(8.dp))
                Text(section ?: "", color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Black)
                if (section=="المفضلة") {
                    val fav = hctx.getSharedPreferences("kz",0).getStringSet("favTeams",emptySet()) ?: emptySet()
                    if (fav.isEmpty()) Text("لسة ما اخترت فرق مفضلة. اخترها من أول فتح أو الإعدادات.", color=Color.Gray)
                    fav.forEach { Text("⭐ "+it, color=Color.White, modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).padding(16.dp)) }
                    matches.filter { m -> fav.any { f -> m.home.contains(f,true)||m.away.contains(f,true) } }.forEach { m -> MatchCard(m){open(m)} }
                }
                if (section=="البطولات" || section=="الأقسام") {
                    matches.map{it.league}.distinct().forEach { league ->
                        Text("🏆 "+league, color=Color.White, modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).clickable{query=league;section=null}.padding(16.dp))
                    }
                }
                if (section=="جدول المباريات") {
                    matches.forEach { m -> MatchCard(m){open(m)} }
                }
            }
        }
        else if (loading) Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator(color=Gold) }
        else LazyColumn(contentPadding=PaddingValues(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(matches.filter{ (query.isEmpty()||it.home.contains(query,true)||it.away.contains(query,true)||it.league.contains(query)) && (tab!=1||it.status.contains("'")||it.status.contains("HT")||it.status.contains("LIVE",true)) && (tab!=2||it.code=="ksa.1"||it.code=="sud.1") }.groupBy{ m -> (when { m.status.contains("'")||m.status.contains("HT")||m.status.contains("LIVE",true) -> "🔴 مباريات اليوم · شغالة الآن"; m.status.contains("FT")||m.status.contains("Full",true) -> "نتائج سابقة"; else -> "مباريات اليوم · لسة ما بدت" }) + " · " + m.league }.entries.sortedBy{ when { it.key.startsWith("نتائج") -> 0; it.key.contains("شغالة") -> 1; else -> 2 } }) { (league,list) ->
                Column {
                    Text(league, color=Gold, fontWeight=FontWeight.Bold, modifier=Modifier.padding(vertical=6.dp))
                    list.forEach { m -> MatchCard(m){open(m)}; Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

@Composable
fun MatchCard(m:Match, onClick:()->Unit) {
    val time = try { SimpleDateFormat("HH:mm",Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'",Locale.US).apply{timeZone=TimeZone.getTimeZone("UTC")}.parse(m.date)!!) } catch(_:Exception){ m.status }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card2).clickable{onClick()}.padding(16.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(arTeam(m.home), color=Color.White, modifier=Modifier.weight(1f), textAlign=TextAlign.End, fontSize=14.sp)
        AsyncImage(m.homeLogo,null,Modifier.size(42.dp).padding(horizontal=6.dp))
        Text(if(m.score.isEmpty()||m.status.contains(":")) time else m.score, color=Gold, fontWeight=FontWeight.Black, fontSize=17.sp,
            modifier=Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black).padding(horizontal=12.dp,vertical=5.dp))
        AsyncImage(m.awayLogo,null,Modifier.size(42.dp).padding(horizontal=6.dp))
        Text(arTeam(m.away), color=Color.White, modifier=Modifier.weight(1f), fontSize=14.sp)
    }
}

@Composable
fun MatchPage(m:Match, back:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { Text("› رجوع", color=Gold, modifier=Modifier.clickable{back()}.padding(8.dp)) }
        Text(m.league, color=Gold, fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.weight(1f)) {
                AsyncImage(m.homeLogo,null,Modifier.size(80.dp)); Text(arTeam(m.home),color=Color.White,textAlign=TextAlign.Center)
            }
            Text(if(m.score.isEmpty()) "VS" else m.score, color=Color.White, fontSize=34.sp, fontWeight=FontWeight.Black)
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.weight(1f)) {
                AsyncImage(m.awayLogo,null,Modifier.size(80.dp)); Text(arTeam(m.away),color=Color.White,textAlign=TextAlign.Center)
            }
        }
        Spacer(Modifier.height(20.dp)); Text(m.status, color=Gold)
                Spacer(Modifier.height(30.dp))
        var mtab by remember { mutableStateOf(1) }
        var side by remember { mutableStateOf(true) }
        var players by remember { mutableStateOf<List<Player>>(emptyList()) }
        LaunchedEffect(m,side) { players = fetchLineup(m,side) }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(4.dp)) {
            listOf("التفاصيل","التشكيلة","الإحصائيات","وجهاً لوجه").forEachIndexed { i,label ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if(mtab==i) Gold else Color.Transparent).clickable{mtab=i}.padding(vertical=10.dp), contentAlignment=Alignment.Center) {
                    Text(label, color=if(mtab==i) Color.Black else Color.Gray, fontSize=12.sp, fontWeight=FontWeight.Bold, textAlign=TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (mtab==0) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("معلومات حول المباراة", color=Color.White, fontWeight=FontWeight.Bold, fontSize=17.sp)
                Text("البطولة: "+m.league, color=Color.Gray)
                Text("الحالة: "+m.status, color=Color.Gray)
                val watch = when(m.code){"ksa.1"->"ثمانية";"sud.1"->"التلفزيون القومي / sfa.sd";"ger.1"->"شاهد";"ita.1"->"STARZPLAY";else->"beIN SPORTS / TOD"}
                Text("القناة الناقلة: "+watch, color=Color.Gray)
                val ctx2 = androidx.compose.ui.platform.LocalContext.current
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gold).clickable{ ctx2.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(when(m.code){"ksa.1"->"https://thmanyah.com";"sud.1"->"https://sfa.sd";else->"https://www.tod.tv"}))) }.padding(13.dp), contentAlignment=Alignment.Center) {
                    Text("📺 شاهد على "+watch, color=Color.Black, fontWeight=FontWeight.Black)
                }
            }
        }
        if (mtab==2) {
            var stats by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(m) { stats = fetchStats(m) }
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if (stats.isEmpty()) Text("الإحصائيات تظهر أثناء المباراة من المصدر.", color=Color.Gray)
                stats.forEach { Text(it, color=Color.White, fontSize=13.sp) }
            }
        }
        if (mtab==3) Text("وجهاً لوجه: "+m.home+" × "+m.away, color=Gold, fontWeight=FontWeight.Bold)
        if (mtab==1) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Card).padding(4.dp)) {
            listOf(true to m.home, false to m.away).forEach { (isHome,label) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if(side==isHome) Gold else Color.Transparent).clickable{side=isHome}.padding(12.dp), contentAlignment=Alignment.Center) {
                    Text(label, color=if(side==isHome) Color.Black else Color.Gray, fontWeight=FontWeight.Bold, fontSize=13.sp, textAlign=TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Pitch(players)
        }
    }
}

@Composable
fun Pitch(players:List<Player>) {
    val rows = if (players.size>=11) listOf(players.subList(10,11),players.subList(7,10),players.subList(4,7),players.subList(1,4),players.subList(0,1)) else emptyList()
    Box(Modifier.fillMaxWidth().height(470.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2E7D32)).padding(10.dp)) {
        if (rows.isEmpty()) Text("التشكيلة الرسمية لم تنزل بعد", color=Color.White, modifier=Modifier.align(Alignment.Center))
        else Column(Modifier.fillMaxSize(), verticalArrangement=Arrangement.SpaceEvenly) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceEvenly) {
                    row.forEach { p ->
                        Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.width(76.dp)) {
                            Box(contentAlignment=Alignment.TopEnd) {
                                if (p.photo.isEmpty()) Box(Modifier.size(46.dp).clip(CircleShape).background(Gold), contentAlignment=Alignment.Center){ Text(p.name.take(1), color=Color.Black, fontWeight=FontWeight.Black) } else AsyncImage(p.photo,null,Modifier.size(46.dp).clip(CircleShape).background(Color.White))
                                Text(p.number, color=Color.White, fontSize=10.sp, modifier=Modifier.clip(CircleShape).background(Color.Black).padding(horizontal=5.dp,vertical=2.dp))
                            }
                            Text(p.name.substringAfterLast(" "), color=Color.White, fontSize=11.sp, textAlign=TextAlign.Center, maxLines=1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPage() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    val rows = listOf("البطولات المثبتة","تنبيهات الأهداف","الحساب والمزامنة","تخصيص التنبيهات","إشعارات الجوال","النسخ الاحتياطي","عن التطبيق")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("الإعدادات", color=Color.White, fontSize=26.sp, fontWeight=FontWeight.Black)
        if (open==null) {
            rows.forEach { label ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable{open=label}.padding(18.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text(label, color=Color.White, fontSize=16.sp, modifier=Modifier.weight(1f))
                    Text("›", color=Gold, fontSize=20.sp)
                }
            }
        } else {
            Text("› رجوع للإعدادات", color=Gold, modifier=Modifier.clickable{open=null}.padding(8.dp))
            Text(open ?: "", color=Color.White, fontSize=20.sp, fontWeight=FontWeight.Bold)
            if (open=="إشعارات الجوال") {
                listOf("goal" to "⚽ اسمع الهدف","lineup" to "👥 نزول التشكيلة","kickoff" to "⏱ بداية المباراة","halftime" to "⏸ نهاية الشوط","fulltime" to "🏁 نهاية المباراة","yellow" to "🟨 كرت أصفر","red" to "🟥 كرت أحمر","penalty" to "🎯 ركلة جزاء","disallowed" to "🚫 هدف ملغي","missed" to "😞 جزاء ضائعة").forEach { (type,label) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable{ NotificationSounds.preview(ctx,type) }.padding(16.dp)) {
                        Text(label, color=Color.White, fontSize=15.sp)
                    }
                }
            } else if (open=="عن التطبيق") {
                Text("90+ SCORE · النسخة الأصلية\nمتابعة كرة القدم لحظة بلحظة", color=Color.Gray)
            } else {
                Text(when(open){
                    "البطولات المثبتة"->"السوداني • السعودي • القطري • الإنجليزي • الإسباني • الألماني • الإيطالي • الفرنسي • أبطال أوروبا • أبطال آسيا • أبطال أفريقيا • كأس العالم"
                    "تنبيهات الأهداف"->"اختر فرقك وبطولاتك، وإشعار الهدف بيجيك بالجرس الذهبي."
                    "الحساب والمزامنة"->"سجل دخولك عشان مفضلتك تتزامن بين أجهزتك."
                    "تخصيص التنبيهات"->"هدف • تشكيلة رسمية • بداية ونهاية المباراة • كروت • جزاء"
                    "النسخ الاحتياطي"->"صدّر مفضلتك وإعداداتك واستوردها في أي وقت."
                    else->"90+ SCORE"
                }, color=Color.Gray)
                val items = when(open){
                    "البطولات المثبتة"->listOf("الدوري السوداني","الدوري السعودي","الدوري الإنجليزي","الدوري الإسباني","دوري أبطال أوروبا","دوري أبطال أفريقيا")
                    "تنبيهات الأهداف"->listOf("إشعارات الأهداف","إشعارات التشكيلة الرسمية","بداية المباراة","نهاية المباراة")
                    "الحساب والمزامنة"->listOf("تسجيل الدخول","إنشاء حساب","مزامنة المفضلة","حذف الحساب")
                    "تخصيص التنبيهات"->listOf("هدف","كرت أحمر","ركلة جزاء","هدف ملغي","جزاء ضائعة")
                    "النسخ الاحتياطي"->listOf("تصدير النسخة الاحتياطية","استيراد نسخة احتياطية")
                    else->listOf("الإصدار","سياسة الخصوصية","تواصل معنا")
                }
                items.forEach { item ->
                    var on by remember { mutableStateOf(ctx.getSharedPreferences("kz",0).getBoolean(item,true)) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable{on=!on}.padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                        Text(item, color=Color.White, modifier=Modifier.weight(1f))
                        Switch(checked=on,onCheckedChange={on=it; ctx.getSharedPreferences("kz",0).edit().putBoolean(item,it).apply()})
                    }
                }
            }
        }
    }
}

@Composable
fun NewsPage() {
    var items by remember { mutableStateOf<List<Pair<String,String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) {
            try {
                val text = URL("https://api.rss2json.com/v1/api.json?rss_url="+java.net.URLEncoder.encode("https://feeds.bbci.co.uk/arabic/sport/rss.xml","UTF-8")).readText()
                val arr = JSONObject(text).optJSONArray("items")
                val kw = Regex("كرة|مباراة|هدف|الدوري|الهلال|المريخ|ريال|برشلونة|منتخب")
                buildList { if(arr!=null) for(i in 0 until arr.length()){ val o=arr.getJSONObject(i); val t=o.optString("title"); if(kw.containsMatchIn(t)) add(t to o.optString("link")) } }
            } catch(_:Exception){ emptyList() }
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("أخبار وملخصات", color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Black)
        Spacer(Modifier.height(12.dp))
        if(items.isEmpty()) CircularProgressIndicator(color=Gold)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(items) { (title,link) ->
                val nctx = androidx.compose.ui.platform.LocalContext.current
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable{ if(link.isNotEmpty()) nctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) }.padding(12.dp), verticalAlignment=Alignment.CenterVertically) {
                    Spacer(Modifier.width(10.dp)); Text(title,color=Color.White,fontSize=15.sp)
                }
            }
        }
    }
}

@Composable
fun StandingsPage() {
    var rows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var league by remember { mutableStateOf("eng.1") }
    LaunchedEffect(league) {
        rows = withContext(Dispatchers.IO) {
            try {
                val text = URL("https://site.api.espn.com/apis/v2/sports/soccer/"+league+"/standings").readText()
                val entries = JSONObject(text).optJSONArray("children")?.optJSONObject(0)?.optJSONObject("standings")?.optJSONArray("entries")
                val out = mutableListOf<List<String>>()
                if (entries!=null) for (i in 0 until entries.length()) {
                    val e = entries.getJSONObject(i)
                    val teamObj = e.optJSONObject("team")
                    val team = teamObj?.optString("displayName") ?: ""
                    val logo = teamObj?.optJSONArray("logos")?.optJSONObject(0)?.optString("href") ?: ""
                    var pts=""; var played=""; var gd=""; var wins=""; var draws=""; var losses=""
                    val stats = e.optJSONArray("stats")
                    if (stats!=null) for (j in 0 until stats.length()) { val st=stats.getJSONObject(j); when(st.optString("name")){"points"->pts=st.optString("displayValue");"gamesPlayed"->played=st.optString("displayValue");"pointDifferential"->gd=st.optString("displayValue");"wins"->wins=st.optString("displayValue");"ties"->draws=st.optString("displayValue");"losses"->losses=st.optString("displayValue")} }
                    out.add(listOf((i+1).toString(),logo,team,played,wins,draws,losses,gd,pts))
                }
                out
            } catch(_:Exception){ emptyList() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("جدول الترتيب", color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Black)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("eng.1" to "إنجليزي","esp.1" to "إسباني","ksa.1" to "سعودي","sud.1" to "سوداني").forEach { (code,label) ->
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if(league==code) Gold else Card).clickable{league=code}.padding(horizontal=14.dp,vertical=8.dp)){ Text(label,color=if(league==code) Color.Black else Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp) }
            }
        }
                if (rows.isEmpty()) CircularProgressIndicator(color=Gold)
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).padding(horizontal=10.dp,vertical=12.dp), verticalAlignment=Alignment.CenterVertically) {
                Text(r[0],color=Gold,modifier=Modifier.width(28.dp),fontWeight=FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text(r[2],color=Color.White,modifier=Modifier.weight(1f),fontSize=14.sp,maxLines=1)
                Text(r[3],color=Color.Gray,modifier=Modifier.width(36.dp),textAlign=TextAlign.Center)
                Text(r[7],color=Color.Gray,modifier=Modifier.width(44.dp),textAlign=TextAlign.Center)
                Text(r[8],color=Gold,modifier=Modifier.width(44.dp),textAlign=TextAlign.Center,fontWeight=FontWeight.Black)
            }
        }
    }
}
