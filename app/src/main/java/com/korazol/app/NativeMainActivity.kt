package com.korazol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

data class Match(val id:String,val league:String,val home:String,val away:String,val homeLogo:String,val awayLogo:String,val date:String,val status:String,val score:String)

class NativeMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationSounds.installChannels(this)
        setContent { App() }
    }
}

suspend fun fetchMatches(): List<Match> = withContext(Dispatchers.IO) {
    val leagues = mapOf("eng.1" to "الدوري الإنجليزي","esp.1" to "الدوري الإسباني","ksa.1" to "الدوري السعودي","sud.1" to "الدوري السوداني","uefa.champions" to "دوري أبطال أوروبا")
    val out = mutableListOf<Match>()
    for ((code,name) in leagues) {
        try {
            val text = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/$code/scoreboard").readText()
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
                out.add(Match(e.optString("id"),name,home,away,hl,al,e.optString("date"),st,if(hs.isEmpty()) "" else "$hs - $aws"))
            }
        } catch (_: Exception) {}
    }
    out.sortedBy { it.date }
}

@Composable
fun App() {
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<Match?>(null) }
    MaterialTheme(colorScheme = darkColorScheme(primary=Gold, background=Bg, surface=Card)) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF171717)) {
                    listOf("اليوم" to "📅","مباشر" to "📡","متابعتي" to "⭐","أخبار" to "📰","الإعدادات" to "⚙️").forEachIndexed { i,(label,icon) ->
                        NavigationBarItem(selected=tab==i, onClick={tab=i;selected=null},
                            icon={Text(icon)}, label={Text(label,fontSize=11.sp)},
                            colors=NavigationBarItemDefaults.colors(selectedIconColor=Gold,selectedTextColor=Gold,indicatorColor=Color(0xFF2A2110)))
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(Bg)) {
                AnimatedContent(targetState = selected, transitionSpec = {
                    slideInHorizontally { it/3 } + fadeIn() togetherWith slideOutHorizontally { -it/3 } + fadeOut()
                }, label="nav") { m ->
                    if (m==null) Home(tab) { selected=it } else MatchPage(m) { selected=null }
                }
            }
        }
    }
}

@Composable
fun Home(tab:Int, open:(Match)->Unit) {
    var matches by remember { mutableStateOf<List<Match>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tab) { loading=true; matches=fetchMatches(); loading=false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("90+", color=Gold, fontSize=26.sp, fontWeight=FontWeight.Black)
            Text(" SCORE", color=Color.White, fontSize=22.sp, fontWeight=FontWeight.Black)
            Spacer(Modifier.weight(1f)); Text("🔔", fontSize=20.sp)
        }
        if (loading) Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator(color=Gold) }
        else LazyColumn(contentPadding=PaddingValues(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(matches.groupBy{it.league}.entries.toList()) { (league,list) ->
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
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).clickable{onClick()}.padding(14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(m.home, color=Color.White, modifier=Modifier.weight(1f), textAlign=TextAlign.End, fontSize=14.sp)
        AsyncImage(m.homeLogo,null,Modifier.size(34.dp).padding(horizontal=6.dp))
        Text(if(m.score.isEmpty()||m.status.contains(":")) time else m.score, color=Gold, fontWeight=FontWeight.Black, fontSize=17.sp,
            modifier=Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black).padding(horizontal=12.dp,vertical=5.dp))
        AsyncImage(m.awayLogo,null,Modifier.size(34.dp).padding(horizontal=6.dp))
        Text(m.away, color=Color.White, modifier=Modifier.weight(1f), fontSize=14.sp)
    }
}

@Composable
fun MatchPage(m:Match, back:()->Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { Text("› رجوع", color=Gold, modifier=Modifier.clickable{back()}.padding(8.dp)) }
        Text(m.league, color=Color.Gray)
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.weight(1f)) {
                AsyncImage(m.homeLogo,null,Modifier.size(80.dp)); Text(m.home,color=Color.White,textAlign=TextAlign.Center)
            }
            Text(if(m.score.isEmpty()) "VS" else m.score, color=Color.White, fontSize=34.sp, fontWeight=FontWeight.Black)
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.weight(1f)) {
                AsyncImage(m.awayLogo,null,Modifier.size(80.dp)); Text(m.away,color=Color.White,textAlign=TextAlign.Center)
            }
        }
        Spacer(Modifier.height(20.dp)); Text(m.status, color=Gold)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2E7D32)), contentAlignment=Alignment.Center) {
            Text("👥 التشكيلة على الملعب\n(الدفعة الجاية)", color=Color.White, textAlign=TextAlign.Center, fontSize=18.sp)
        }
    }
}
