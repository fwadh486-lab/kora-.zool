package com.korazol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.HttpURLConnection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

val Gold = Color(0xFFE8B93E)
val Bg = Color(0xFF0D0D0D)
val Card = Color(0xFF171717)
val Card2 = Color(0xFF1F1F1F)

data class Player(val name:String,val number:String,val photo:String,val pos:String)
data class Match(val id:String,val league:String,val code:String,val home:String,val away:String,val homeLogo:String,val awayLogo:String,val date:String,val status:String,val score:String,val phase:String,val provider:String="espn")

class NativeMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationSounds.installChannels(this)
        try { com.google.firebase.FirebaseApp.initializeApp(this, com.google.firebase.FirebaseOptions.Builder().setApiKey("AIzaSyABiNQQvqOQryKL-WklHSRGMHx9nSTtAzs").setApplicationId("1:177027984448:android:130d933a771ebe6a2343a5").setProjectId("kora-zol").setGcmSenderId("177027984448").build()) } catch (_: Exception) {}
        if (android.os.Build.VERSION.SDK_INT>=33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),7)
        val fav = getSharedPreferences("kz",0).getStringSet("favTeams",emptySet()) ?: emptySet()
        val prefs = org.json.JSONObject().put("teams", org.json.JSONArray(fav.toList())).put("matches", org.json.JSONArray()).put("leagues", org.json.JSONArray(listOf("sd","sa","en","es","cl","cafcl"))).put("selectionRule","any").put("favoriteMatchesEnabled",true).put("types", org.json.JSONArray(listOf("goal","kickoff","halftime","fulltime","yellow","red"))).put("allLive",false).put("language","ar")
        NativePush.command(this,"enable",prefs) { }
        setContent { App(lifecycle) }
    }
}

private val boardLeagues = mapOf("eng.1" to "الدوري الإنجليزي","esp.1" to "الدوري الإسباني","ksa.1" to "الدوري السعودي","sud.1" to "الدوري السوداني","uefa.champions" to "دوري أبطال أوروبا","qat.1" to "الدوري القطري","eng.2" to "التشامبيونشيب الإنجليزي","rwa.1" to "الدوري الرواندي","ger.1" to "الدوري الألماني","ita.1" to "الدوري الإيطالي","fra.1" to "الدوري الفرنسي","caf.champions" to "دوري أبطال أفريقيا","afc.champions" to "دوري أبطال آسيا","uefa.europa" to "الدوري الأوروبي","uefa.europa.conf" to "دوري المؤتمر الأوروبي","eng.fa" to "كأس إنجلترا","esp.copa_del_rey" to "كأس إسبانيا","ned.1" to "الدوري الهولندي","por.1" to "الدوري البرتغالي","bra.1" to "الدوري البرازيلي","usa.1" to "الدوري الأمريكي")

private fun boardDate(offset: Int): String {
    val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
    return SimpleDateFormat("yyyyMMdd", Locale.US).format(day.time)
}

private fun fetchLeague(code:String, name:String, range:String): List<Match> {
    val out = mutableListOf<Match>()
    val connection = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/$code/scoreboard?dates=$range")
        .openConnection() as HttpURLConnection
    connection.connectTimeout = 4500
    connection.readTimeout = 4500
    try {
        val text = connection.inputStream.bufferedReader().use { it.readText() }
            val events = JSONObject(text).optJSONArray("events") ?: throw IOException("Missing events")
            for (i in 0 until events.length()) {
                val e = events.getJSONObject(i)
                val comp = e.optJSONArray("competitions")?.optJSONObject(0) ?: continue
                val teams = comp.optJSONArray("competitors") ?: continue
                var home=""; var away=""; var hl=""; var al=""; var hs=""; var aws=""
                for (j in 0 until teams.length()) {
                    val t = teams.getJSONObject(j); val team = t.optJSONObject("team") ?: continue
                    when (t.optString("homeAway")) {
                        "home" -> { home=team.optString("displayName"); hl=team.optString("logo"); hs=t.optString("score") }
                        "away" -> { away=team.optString("displayName"); al=team.optString("logo"); aws=t.optString("score") }
                    }
                }
                val type = e.optJSONObject("status")?.optJSONObject("type") ?: continue
                val st = type.optString("shortDetail")
                val phase = when (type.optString("state")) {
                    "in" -> "live"
                    "post" -> if (type.optBoolean("completed") && !type.optString("name").contains("CANCEL")) "finished" else continue
                    "pre" -> if (type.optString("name") == "STATUS_SCHEDULED") "upcoming" else continue
                    else -> continue
                }
                val id = e.optString("id")
                val date = e.optString("date")
                if (id.isBlank() || date.isBlank() || home.isBlank() || away.isBlank()) continue
                out.add(Match(id,name,code,home,away,hl,al,date,st,if(phase=="upcoming" || hs.toIntOrNull()==null || aws.toIntOrNull()==null) "" else "$hs - $aws",phase))
            }
    } finally { connection.disconnect() }
    return out.distinctBy { it.id }
}

private suspend fun loadBoard(onLeague: (String, List<Match>) -> Unit): Int = coroutineScope {
    val gate = Semaphore(5)
    val date = boardDate(0)
    boardLeagues.map { (code,name) ->
        async {
            val matches = try {
                gate.withPermit { withContext(Dispatchers.IO) { fetchLeague(code,name,date) } }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            onLeague(code,matches.orEmpty())
            matches==null
        }
    }.awaitAll().count { it }
}

// Read the web app's published fixture data, not its screens or scripts.
private val snapshotBase="https://fwadh486-lab.github.io/kora-.zool/data/"
private val webLeagues=mapOf("en" to "eng.1", "es" to "esp.1", "sa" to "ksa.1", "sd" to "sud.1",
    "cl" to "uefa.champions", "it" to "ita.1", "de" to "ger.1", "fr" to "fra.1",
    "br" to "bra.1", "nl" to "ned.1", "pt" to "por.1", "cafcl" to "caf.champions",
    "afccl" to "afc.champions", "uel" to "uefa.europa", "qa" to "qat.1", "eng2" to "eng.2", "rw" to "rwa.1")

private fun parseInstant(value:String): Date? {
    val iso=value.replace(Regex("\\.(\\d+)(?=Z|[+-]\\d{2}:?\\d{2}$)"),"")
        .replace(Regex("([+-]\\d{2}):(\\d{2})$"),"$1$2")
        .replace(Regex("Z$"),"+0000")
    return listOf("yyyy-MM-dd'T'HH:mm:ssZ","yyyy-MM-dd'T'HH:mmZ").firstNotNullOfOrNull { pattern ->
        val parser=SimpleDateFormat(pattern,Locale.US).apply { isLenient=false }
        val pos=java.text.ParsePosition(0)
        parser.parse(iso,pos)?.takeIf { pos.index==iso.length }
    }
}

private fun kickoff(m:Match): Date? = parseInstant(m.date)

private fun boardDay(m:Match): String =
    kickoff(m)?.let { SimpleDateFormat("yyyyMMdd", Locale.US).format(it) } ?: ""

private fun readSnapshot(file:String): List<Match> {
    val connection=(URL(snapshotBase+file).openConnection() as HttpURLConnection).apply {
        connectTimeout=5000; readTimeout=5000
    }
    val rows=try {
        connection.inputStream.bufferedReader().use { JSONObject(it.readText()).getJSONArray("matches") }
    } finally { connection.disconnect() }
    val earliest=boardDate(-14)
    val latest=boardDate(14)
    val now=System.currentTimeMillis()
    return buildList {
        for (i in 0 until rows.length()) {
            val row=rows.optJSONObject(i) ?: continue
            val rawLeague=row.optString("league")
            val code=webLeagues[rawLeague] ?: rawLeague
            val name=boardLeagues[code] ?: continue
            val id=row.optString("id")
            val home=row.optString("home").trim()
            val away=row.optString("away").trim()
            val date=row.optString("date")
            val time=parseInstant(date) ?: continue
            val day=SimpleDateFormat("yyyyMMdd",Locale.US).format(time)
            if (day<earliest || day>latest || id.isBlank() || home.isBlank() || away.isBlank()) continue
            val phase=row.optString("phase").lowercase(Locale.ROOT)
            val state=row.optString("status").trim().uppercase(Locale.ROOT)
            // Snapshots can be minutes old. Only the live feed may mark a match live.
            val kind=when {
                phase=="finished" || state in setOf("FINISHED","FT","AET","PEN") -> "finished"
                (phase=="upcoming" || state in setOf("SCHEDULED","TIMED","UPCOMING","NS")) && time.time>now -> "upcoming"
                else -> continue
            }
            val score=if (kind=="finished") {
                Regex("^(\\d+)\\s*[-:]\\s*(\\d+)$").matchEntire(row.optString("score").trim())
                    ?.let { "${it.groupValues[1]} - ${it.groupValues[2]}" }.orEmpty()
            } else ""
            add(Match(id,name,code,home,away,row.optString("homeLogo"),row.optString("awayLogo"),
                date,if (kind=="finished") "انتهت" else "لم تبدأ",score,kind,if(id.startsWith("ss:")) "sportscore" else "fixtures"))
        }
    }
}

private fun mergeBoard(live: Collection<List<Match>>, snapshots: Collection<List<Match>>): List<Match> {
    fun team(name:String)=arTeam(name).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    fun identity(m:Match)=Triple(m.code,kickoff(m)?.time?.div(60_000L),listOf(team(m.home),team(m.away)).sorted())
    val current=live.flatten()
    val extra=snapshots.flatten()
    // Prefer source identifiers and the direct live feed. Dedupe only strict identity and time matches.
    return (current+extra).distinctBy { "${it.code}:${it.id}" }
        .distinctBy(::identity).sortedBy { kickoff(it)?.time ?: Long.MAX_VALUE }
}

private data class Moment(val id:String,val minute:String,val type:String,val person:String,val home:Boolean)
private data class MatchDetails(
    val moments:List<Moment>, val homeXI:List<Player>,val awayXI:List<Player>,
    val homeFormation:String,val awayFormation:String,val stats:List<String>,val venue:String
)

private fun parseMatchDetails(m:Match,data:JSONObject): MatchDetails? {
    val header=data.optJSONObject("header") ?: return null
    val event=header.optJSONArray("competitions")?.optJSONObject(0) ?: return null
    val matchTime=kickoff(m) ?: return null
    if (header.optString("id") != m.id || event.optString("id") != m.id ||
        parseInstant(event.optString("date")) != matchTime) return null
    val teams=event.optJSONArray("competitors") ?: return null
    val bySide=(0 until teams.length()).mapNotNull(teams::optJSONObject).associateBy { it.optString("homeAway") }
    val home=bySide["home"] ?: return null
    val away=bySide["away"] ?: return null
    fun name(row:JSONObject)=row.optJSONObject("team")?.optString("displayName").orEmpty()
    if (arTeam(name(home)) != arTeam(m.home) || arTeam(name(away)) != arTeam(m.away)) return null
    val homeId=home.optString("id")
    val awayId=away.optString("id")
    if(homeId.isBlank() || awayId.isBlank() || homeId==awayId) return null
    val rows=data.optJSONArray("keyEvents")
    val moments=buildList {
        for (j in 0 until (rows?.length() ?: 0)) {
            val row=rows?.optJSONObject(j) ?: continue
            val id=row.optString("id")
            val minute=row.optJSONObject("clock")?.optString("displayValue").orEmpty()
            val kind=row.optJSONObject("type")?.optString("type").orEmpty().lowercase(Locale.ROOT)
            if(id.isBlank() || minute.isBlank() || row.optBoolean("shootout")) continue
            val type=when {
                row.optBoolean("scoringPlay") && kind.startsWith("goal") && !kind.contains("own") -> "هدف"
                kind=="yellow-card" -> "بطاقة صفراء"
                kind=="red-card" || kind=="yellow-red-card" -> "بطاقة حمراء"
                kind=="substitution" -> "تبديل"
                else -> continue
            }
            val team=row.optJSONObject("team")?.optString("id") ?: continue
            if(team!=homeId && team!=awayId) continue
            val athlete=row.optJSONArray("participants")?.optJSONObject(0)?.optJSONObject("athlete")
            val person=athlete?.optString("displayName").orEmpty()
            add(Moment(id,minute,type,person,team==homeId))
        }
    }.distinctBy { it.id }
    val rosters=data.optJSONArray("rosters")
    fun roster(side:String,id:String):JSONObject? =
        (0 until (rosters?.length() ?: 0)).mapNotNull { rosters?.optJSONObject(it) }.firstOrNull {
            it.optString("homeAway")==side && it.optJSONObject("team")?.optString("id")==id
        }
    fun eleven(r:JSONObject?):List<Player> {
        val list=r?.optJSONArray("roster") ?: return emptyList()
        return (0 until list.length()).mapNotNull { index ->
            val slot=list.optJSONObject(index) ?: return@mapNotNull null
            if (!slot.optBoolean("starter")) return@mapNotNull null
            val a=slot.optJSONObject("athlete") ?: return@mapNotNull null
            val playerName=a.optString("displayName").trim()
            if(playerName.isBlank()) return@mapNotNull null
            // Prefer the jersey asset for this exact fixture; otherwise display the shirt number.
            val jersey=a.optJSONArray("jerseyImages")?.optJSONObject(0)?.optString("href").orEmpty()
                .takeIf { it.startsWith("https://stitcher.espn.com/") && it.contains("/events/${m.id}/athletes/${a.optString("id")}/") }.orEmpty()
            Player(playerName,slot.optString("jersey"),jersey,slot.optJSONObject("position")?.optString("abbreviation").orEmpty())
        }.takeIf { it.size==11 } ?: emptyList()
    }
    val statsTeams=data.optJSONObject("boxscore")?.optJSONArray("teams")
    val stats=buildList {
        for (i in 0 until (statsTeams?.length() ?: 0)) {
            val group=statsTeams?.optJSONObject(i) ?: continue
            val id=group.optJSONObject("team")?.optString("id") ?: continue
            val name=when(id){homeId->arTeam(m.home);awayId->arTeam(m.away);else->continue}
            val values=group.optJSONArray("statistics") ?: continue
            val labels=mapOf("possessionPct" to "الاستحواذ","totalShots" to "التسديدات","shotsOnTarget" to "على المرمى",
                "wonCorners" to "الركنيات","foulsCommitted" to "الأخطاء","yellowCards" to "البطاقات الصفراء")
            for (j in 0 until values.length()) {
                val value=values.optJSONObject(j) ?: continue
                val label=labels[value.optString("name")] ?: continue
                val shown=value.optString("displayValue").trim()
                if(shown.isNotBlank()) add("$name · $label: $shown")
            }
        }
    }
    val hr=roster("home",homeId)
    val ar=roster("away",awayId)
    return MatchDetails(moments,eleven(hr),eleven(ar),hr?.optString("formation").orEmpty(),
        ar?.optString("formation").orEmpty(),stats,data.optJSONObject("gameInfo")?.optJSONObject("venue")?.optString("fullName").orEmpty())
}

private suspend fun fetchMatchDetails(m:Match):MatchDetails? = withContext(Dispatchers.IO) {
    if(m.provider!="espn" || !m.id.all { it.isDigit() }) return@withContext null
    val c=URL("https://site.api.espn.com/apis/site/v2/sports/soccer/${m.code}/summary?event=${m.id}")
        .openConnection() as HttpURLConnection
    c.connectTimeout=4500
    c.readTimeout=4500
    try { c.inputStream.bufferedReader().use { parseMatchDetails(m,JSONObject(it.readText())) } }
    catch (e:CancellationException) { throw e } catch (_:Exception) { null }
    finally { c.disconnect() }
}

@Composable
fun App(activityLifecycle: Lifecycle) {
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<Match?>(null) }
    val listState=androidx.compose.foundation.lazy.rememberLazyListState()
    val tabState=rememberSaveableStateHolder()
    BackHandler(enabled=selected!=null) { selected=null }
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    var onboarded by remember { mutableStateOf(ctx0.getSharedPreferences("kz",0).getBoolean("onboarded",false)) }
    var board by remember { mutableStateOf<Map<String,List<Match>>>(emptyMap()) }
    var refresh by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(true) }
    var failures by remember { mutableIntStateOf(0) }
    var snapshots by remember { mutableStateOf<Map<String,List<Match>>>(emptyMap()) }
    val allMatches = remember(board,snapshots) { mergeBoard(board.values,snapshots.values) }
    LaunchedEffect(refresh) {
        coroutineScope {
            listOf("fixtures.json","sportscore-fixtures.json").forEach { file ->
                launch {
                    try {
                        val rows=withContext(Dispatchers.IO) { readSnapshot(file) }
                        snapshots=snapshots+(file to rows)
                    } catch(e:CancellationException) { throw e } catch(_:Exception) { }
                }
            }
        }
    }
    LaunchedEffect(refresh) {
        activityLifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                checking = true
                failures = loadBoard { code, matches -> board = board + (code to matches) }
                checking = false
                delay(60_000L)
            }
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialTheme(colorScheme = darkColorScheme(primary=Gold, background=Bg, surface=Card)) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF171717)) {
                    listOf("اليوم" to "📅","مباشر" to "📡","متابعتي" to "⭐","البحث" to "🔍","أخبار وملخصات" to "📰","الإعدادات" to "⚙️").forEachIndexed { i,(label,icon) ->
                        NavigationBarItem(selected=tab==i, onClick={if(tab!=i) tab=i;selected=null},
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
                    if (m!=null) MatchPage(allMatches.firstOrNull { it.code==m.code && it.id==m.id } ?: m) { selected=null }
                    else when(tab) {
                        5 -> SettingsPage()
                        4 -> NewsPage()
                        else -> tabState.SaveableStateProvider("board-$tab") {
                            Home(tab, allMatches, checking, failures, if(tab==0)listState else null, { refresh++ }) { selected=it }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
fun Home(tab:Int, matches:List<Match>, loading:Boolean, failures:Int, boardListState:androidx.compose.foundation.lazy.LazyListState?, refresh:()->Unit, open:(Match)->Unit) {
    var mode by rememberSaveable(tab) { mutableStateOf("upcoming") }
    var query by rememberSaveable(tab) { mutableStateOf("") }
    var filters by rememberSaveable(tab) { mutableStateOf(tab==3) }
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("kz",0)
    val favorites = prefs.getStringSet("favTeams", emptySet()).orEmpty()
    val bar = Color(0xFF2C2517)
    val muted = Color(0xFFC5CDDD)
    val today = boardDate(0)
    val tomorrow = boardDate(1)
    val shown = remember(matches, query, tab, mode, favorites, today) {
        matches.filter { m ->
            val day = boardDay(m)
            val view = when (tab) {
                1 -> m.phase=="live"
                2 -> favorites.any { f -> listOf(m.home,m.away,arTeam(m.home),arTeam(m.away)).any { it.equals(f,true) } }
                3 -> query.isNotBlank()
                else -> if (mode=="finished") m.phase=="finished" && day.isNotBlank() && day<=today
                    else m.phase=="live" || m.phase=="upcoming" && day>=today
            }
            view && (query.isBlank() || listOf(m.home,m.away,arTeam(m.home),arTeam(m.away),m.league).any { it.contains(query.trim(),true) })
        }
    }
    val sections = remember(shown, mode) {
        val groups = shown.groupBy { if (it.phase=="live") "LIVE" else boardDay(it) }.entries
        groups.sortedWith(compareBy({ it.key!="LIVE" }, { if (mode=="finished") -(it.key.toIntOrNull() ?: 0) else it.key.toIntOrNull() ?: 0 }))
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(bar).padding(horizontal=14.dp,vertical=8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("90+ SCORE", color=Gold, fontSize=19.sp, fontWeight=FontWeight.Black,
                    style=androidx.compose.ui.text.TextStyle(textDirection=androidx.compose.ui.text.style.TextDirection.Ltr))
                Spacer(Modifier.weight(1f))
                TextButton(onClick=refresh, enabled=!loading) { Text("تحديث") }
            }
            Text(listOf("المباريات","مباشر","متابعتي","البحث").getOrElse(tab) { "المباريات" },
                color=Color.White, fontSize=21.sp, fontWeight=FontWeight.Bold)
            if (tab==0) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                FilterChip(selected=mode=="upcoming", onClick={mode="upcoming"}, label={Text("المباريات القادمة")})
                FilterChip(selected=mode=="finished", onClick={mode="finished"}, label={Text("جميع النتائج")})
            }
        }
        if (tab!=3) TextButton(onClick={filters=!filters},modifier=Modifier.padding(horizontal=8.dp)) {
            Text(if(filters) "إخفاء البحث" else "البطولة والبحث")
        }
        if (filters) OutlinedTextField(value=query,onValueChange={query=it},
            placeholder={Text("ابحث عن فريق أو بطولة")},singleLine=true,
            modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp))
        if (shown.isEmpty() && loading && matches.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator(color=Gold) }
        } else {
            if (failures>0 && !loading) Text(if(failures==boardLeagues.size) "المباشر ما اتحدّث؛ النتائج والمواعيد من آخر بيانات متاحة" else "بعض البطولات ما اتحدّثت",color=muted, modifier=Modifier.padding(horizontal=14.dp))
            val state=boardListState ?: androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(state=state,contentPadding=PaddingValues(12.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                if (shown.isEmpty()) item {
                    Text(when {
                        loading -> "جاري تحميل المباريات…"
                        tab==3 && query.isBlank() -> "اكتب اسم الفريق أو البطولة"
                        tab==2 && favorites.isEmpty() -> "لسه ما اخترت فرق مفضلة"
                        tab==1 -> "ما في مباريات مباشرة من المصادر المتاحة"
                        else -> "ما في مباريات مطابقة من المصادر المتاحة"
                    }, color=muted,modifier=Modifier.padding(8.dp))
                }
                sections.forEach { (day, list) ->
                    item(key="date:$day") {
                        val title=when(day) {
                            "LIVE" -> "شغّالة الآن"
                            today -> "اليوم"
                            tomorrow -> "بكرة"
                            else -> kickoff(list.first())?.let{
                                SimpleDateFormat("EEEE، d MMMM", Locale.forLanguageTag("ar")).format(it)
                            } ?: "المباريات"
                        }
                        Text("$title · ${list.size} مباراة", color=if(day=="LIVE") Color(0xFFFF858B) else Gold,
                            fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=6.dp))
                    }
                    list.groupBy { it.league }.forEach { (league, games) ->
                        item(key="league:$day:$league") { Text(league,color=muted,fontSize=12.sp) }
                        items(games,key={"${it.code}:${it.id}"}) { m -> MatchCard(m){open(m)} }
                    }
                }
            }
        }
    }
}

@Composable
fun MatchCard(m:Match, onClick:()->Unit) {
    val time = kickoff(m)?.let { SimpleDateFormat("HH:mm",Locale.getDefault()).format(it) } ?: "—"
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card2).clickable{onClick()}
        .padding(horizontal=8.dp,vertical=12.dp), verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment=Alignment.CenterVertically) {
            AsyncImage(m.homeLogo,null,Modifier.size(25.dp))
            Text(arTeam(m.home), color=Color.White, modifier=Modifier.weight(1f).padding(start=4.dp),
                fontSize=13.sp,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Column(Modifier.width(60.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            if (m.phase=="upcoming") Text(time,color=Gold,fontWeight=FontWeight.Bold,fontSize=14.sp)
            else MatchScore(m,Gold,14)
            if(m.phase!="upcoming") Text(if(m.phase=="live") "مباشر" else "انتهت",
                color=if(m.phase=="live") Color(0xFFFF858B) else Color(0xFFC5CDDD), fontSize=10.sp)
        }
        Row(Modifier.weight(1f), verticalAlignment=Alignment.CenterVertically) {
            Text(arTeam(m.away), color=Color.White, modifier=Modifier.weight(1f).padding(end=4.dp),
                textAlign=TextAlign.End,fontSize=13.sp,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            AsyncImage(m.awayLogo,null,Modifier.size(25.dp))
        }
    }
}

@Composable
private fun MatchScore(m:Match, color:Color, size:Int) {
    val parts=m.score.split(" - ")
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(parts.getOrNull(0).orEmpty().ifBlank{"—"},color=color,fontSize=size.sp,fontWeight=FontWeight.Bold)
        Text(":",color=color,fontSize=size.sp)
        Text(parts.getOrNull(1) ?: "—",color=color,fontSize=size.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable
fun MatchPage(m:Match, back:()->Unit) {
    var tab by remember(m.id) { mutableIntStateOf(0) }
    var homeSide by remember(m.id) { mutableStateOf(true) }
    var details by remember(m.id) { mutableStateOf<MatchDetails?>(null) }
    var loading by remember(m.id) { mutableStateOf(true) }
    LaunchedEffect(m.code,m.id,m.phase,m.score) {
        loading=true
        val next=fetchMatchDetails(m)
        if(next!=null) details=next
        loading=false
    }
    val matchDetails=details
    val muted=Color(0xFFC5CDDD)
    LazyColumn(contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            TextButton(onClick=back) { Text("رجوع للمباريات") }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card2).padding(14.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(m.league,color=muted,fontSize=13.sp)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    listOf(true,false).forEach { home ->
                        if(!home) {
                            if(m.phase=="upcoming") Text(kickoff(m)?.let { SimpleDateFormat("HH:mm",Locale.getDefault()).format(it) }.orEmpty(),
                                color=Gold,fontSize=18.sp,fontWeight=FontWeight.Bold)
                            else MatchScore(m,Gold,24)
                        }
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                            AsyncImage(if(home)m.homeLogo else m.awayLogo,null,Modifier.size(44.dp))
                            Text(arTeam(if(home)m.home else m.away),color=Color.White,fontSize=14.sp,textAlign=TextAlign.Center)
                        }
                    }
                }
                Text(when(m.phase){"live"->"مباشر";"finished"->"انتهت";else->"لم تبدأ"},
                    color=if(m.phase=="live")Color(0xFFFF858B) else muted,fontSize=12.sp)
            }
        }
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("الأحداث","التشكيلة","الإحصائيات").forEachIndexed { i,label ->
                    FilterChip(selected=tab==i,onClick={tab=i},label={Text(label,fontSize=12.sp)})
                }
            }
        }
        when (tab) {
            0 -> {
                if(matchDetails?.venue?.isNotBlank()==true) item { Text("الملعب: "+matchDetails.venue,color=muted,fontSize=13.sp) }
                val moments=matchDetails?.moments.orEmpty()
                items(moments.asReversed(),key={it.id}) { moment ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card).padding(11.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(moment.minute,color=Gold,fontWeight=FontWeight.Bold,modifier=Modifier.width(44.dp))
                        Column(Modifier.weight(1f)) {
                            Text(moment.type + when {
                                moment.person.isNotBlank() -> " · "+moment.person
                                moment.type=="هدف" -> " · اسم المسجّل غير متاح"
                                else -> ""
                            },color=Color.White,fontSize=13.sp)
                            Text(arTeam(if(moment.home)m.home else m.away),color=muted,fontSize=11.sp)
                        }
                    }
                }
                val count=m.score.split(" - ").mapNotNull{it.toIntOrNull()}.takeIf{it.size==2}?.sum()
                val scored=moments.count{it.type=="هدف"}
                if(moments.isEmpty() || (count!=null && count>scored)) item {
                    Text(when {
                        loading && moments.isEmpty() -> "جاري تحميل الأحداث…"
                        m.phase=="upcoming" -> "الأحداث بتظهر بعد بداية المباراة"
                        moments.isNotEmpty() -> "المصدر ما نشر تفاصيل كل الأهداف."
                        else -> "تفاصيل الأحداث غير متاحة من المصدر."
                    },color=muted,fontSize=13.sp)
                }
            }
            1 -> {
                val players=if(homeSide)matchDetails?.homeXI.orEmpty() else matchDetails?.awayXI.orEmpty()
                val formation=if(homeSide)matchDetails?.homeFormation.orEmpty() else matchDetails?.awayFormation.orEmpty()
                item {
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected=homeSide,onClick={homeSide=true},label={Text(arTeam(m.home),maxLines=1)},
                            modifier=Modifier.weight(1f))
                        FilterChip(selected=!homeSide,onClick={homeSide=false},label={Text(arTeam(m.away),maxLines=1)},
                            modifier=Modifier.weight(1f))
                    }
                }
                if(players.size==11) {
                    if(formation.isNotBlank()) item { Text("الخطة: "+formation,color=muted,fontSize=13.sp) }
                    items(players) { player ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card).padding(8.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            if(player.photo.isNotBlank())
                                AsyncImage(player.photo,null,Modifier.size(34.dp))
                            Text(player.number,color=Gold,modifier=Modifier.width(25.dp))
                            Text(player.name,color=Color.White,fontSize=13.sp)
                        }
                    }
                } else item { Text(if(loading) "جاري تحميل التشكيلة…" else "التشكيلة المؤكدة لسه ما متاحة.",color=muted) }
            }
            2 -> {
                val stats=matchDetails?.stats.orEmpty()
                if(stats.isEmpty()) item { Text(if(loading) "جاري تحميل الإحصائيات…" else "الإحصائيات غير متاحة من المصدر.",color=muted) }
                items(stats) { value -> Text(value,color=Color.White,fontSize=13.sp,
                    modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card).padding(10.dp)) }
            }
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
