package com.korazol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.collect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

private val Gold:Color @Composable get()=Ninety.gold
private val Bg:Color @Composable get()=Ninety.bg
private val Card:Color @Composable get()=Ninety.surface


class NativeMainActivity : ComponentActivity() {
    private val matchLink=mutableStateOf<NativeMatchLink?>(null)
    private val cachedPreview=mutableStateOf<Match?>(null)
    private val introRequested=mutableStateOf(false)
    private fun capture(intent:android.content.Intent?) {
        val url=intent?.dataString ?: intent?.getStringExtra("url")
        val link=parseNativeMatchLink(url)
        cachedPreview.value=NativePinnedMatch.cached(this,intent,link) ?: PreviewMatchNotification.cached(this,intent,link)
            ?: if(intent?.action==OPEN_WATCH_WIDGET) NativeMultiWatch.cached(this,link) else null
        matchLink.value=link
    }
    override fun onNewIntent(intent:android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        introRequested.value=false
        capture(intent)
    }
    override fun onResume() {
        super.onResume()
        NativeNewsNotifications.reconcile(this)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationSounds.installChannels(this)
        // Registration remains off until this exact Android package is configured and the user opts in.
        capture(intent)
        applyAppearance(NinetyAppearance.restored(getSharedPreferences("kz",0).getString(NinetyAppearance.PREF_KEY,null)))
        val animationScale=runCatching {
            android.provider.Settings.Global.getFloat(contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        }.getOrDefault(1f)
        introRequested.value=showNinetyIntro(savedInstanceState!=null,
            intent?.action==android.content.Intent.ACTION_MAIN,matchLink.value!=null,animationScale)
        setContent { App(lifecycle, matchLink, cachedPreview, introRequested, ::applyAppearance) { finish() } }
    }

    @Suppress("DEPRECATION")
    private fun applyAppearance(appearance:NinetyAppearance) {
        val daylight=appearance==NinetyAppearance.DAYLIGHT
        val tint=0xFF000000.toInt() or appearance.palette.top
        if(android.os.Build.VERSION.SDK_INT<35) {
            window.statusBarColor=tint
            window.navigationBarColor=if(android.os.Build.VERSION.SDK_INT>=26 || !daylight) tint else 0xFF232D3A.toInt()
        }
        androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars=daylight
            isAppearanceLightNavigationBars=daylight
        }
    }
}

internal val boardLeagues = mapOf("eng.1" to "الدوري الإنجليزي","esp.1" to "الدوري الإسباني","ksa.1" to "الدوري السعودي","ksa.super_cup" to "كأس السوبر السعودي","sud.1" to "الدوري السوداني","uefa.champions" to "دوري أبطال أوروبا","qat.1" to "الدوري القطري","eng.2" to "التشامبيونشيب الإنجليزي","rwa.1" to "الدوري الرواندي","ger.1" to "الدوري الألماني","ita.1" to "الدوري الإيطالي","fra.1" to "الدوري الفرنسي","caf.champions" to "دوري أبطال أفريقيا","afc.champions" to "دوري أبطال آسيا","uefa.europa" to "الدوري الأوروبي","uefa.europa.conf" to "دوري المؤتمر الأوروبي","eng.fa" to "كأس إنجلترا","esp.copa_del_rey" to "كأس إسبانيا","ned.1" to "الدوري الهولندي","por.1" to "الدوري البرتغالي","bra.1" to "الدوري البرازيلي","usa.1" to "الدوري الأمريكي","caf.nations" to "كأس أمم أفريقيا","fifa.world" to "كأس العالم","fifa.friendly" to "وديات المنتخبات")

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
            val root=JSONObject(text)
            val leagueLogo=verifiedLeagueLogo(root,code)
            val events = root.optJSONArray("events") ?: throw IOException("Missing events")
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
                val progress=espnMatchProgress(e.optJSONObject("status") ?: comp.optJSONObject("status"),hs,aws,System.currentTimeMillis())
                    ?.takeIf { it.phase in setOf("live","finished","upcoming") } ?: continue
                val phase=progress.phase
                val id = e.optString("id")
                val date = e.optString("date")
                if (id.isBlank() || date.isBlank() || home.isBlank() || away.isBlank()) continue
                out.add(Match(id,name,code,home,away,hl,al,date,progress.state,progress.score.orEmpty(),phase,
                    sourceProgress=progress,leagueLogo=leagueLogo))
            }
    } finally { connection.disconnect() }
    return out.distinctBy { it.id }
}

private suspend fun loadBoard(onLeague: (String, List<Match>?) -> Unit): Int = coroutineScope {
    val gate = Semaphore(5)
    val date = boardDate(0)
    boardLeagues.filterKeys { it !in setOf("rwa.1","sud.1","ksa.super_cup") }.map { (code,name) ->
        async {
            val matches = try {
                gate.withPermit { withContext(Dispatchers.IO) { fetchLeague(code,name,date) } }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            onLeague(code,matches)
            matches==null
        }
    }.awaitAll().count { it }
}

// Read the web app's published fixture data, not its screens or scripts.
private val snapshotBase="https://fwadh486-lab.github.io/kora-.zool/data/"
private fun kickoff(m:Match): Date? = nativeInstant(m.date)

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
            val code=nativeWebLeagues[rawLeague] ?: rawLeague
            val name=boardLeagues[code] ?: continue
            val id=row.optString("id")
            val home=row.optString("home").trim()
            val away=row.optString("away").trim()
            val date=row.optString("date")
            val time=nativeInstant(date) ?: continue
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
                date,if (kind=="finished") "انتهت" else "لم تبدأ",score,kind,if(id.startsWith("ss:")) "sportscore" else "fixtures",
                row.optString("slug").takeIf{it.matches(Regex("[a-z0-9-]{1,200}"))}.orEmpty()))
        }
    }
}

// Public first-party API shared with the web UI; no account data or push enrollment.
private suspend fun fetchMatchData(path:String):String = withContext(Dispatchers.IO) {
    val c=URL(MATCH_DATA_ENDPOINT+path).openConnection() as HttpURLConnection
    c.connectTimeout=5500
    c.readTimeout=6500
    c.setRequestProperty("Origin",APP_ORIGIN)
    c.instanceFollowRedirects=false
    try {
        if(c.responseCode !in 200..299) throw IOException("Match data unavailable")
        c.inputStream.bufferedReader().use { reader ->
            val b=CharArray(4096)
            val data=StringBuilder()
            while(true) {
                val n=reader.read(b)
                if(n<0) break
                if(data.length+n>2_000_000) throw IOException("Match data too large")
                data.append(b,0,n)
            }
            data.toString()
        }
    } finally { c.disconnect() }
}

private fun matchIdentity(m:Match):String {
    fun key(name:String)=arTeam(name).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    val minute=kickoff(m)?.time?.div(60_000L) ?: return "id:${m.code}:${m.id}"
    return "${m.code}:$minute:"+listOf(key(m.home),key(m.away)).sorted().joinToString("|")
}
private fun mergeBoard(live: Collection<List<Match>>, snapshots: Collection<List<Match>>): List<Match> {
    val available=live.flatten()+snapshots.flatten()
    val logos=available.filter{it.leagueLogo.isNotBlank()}.groupBy{it.code}.mapValues{(_,rows)->rows.map{it.leagueLogo}.distinct().singleOrNull().orEmpty()}
    return available.distinctBy { "${it.code}:${it.id}" }.distinctBy(::matchIdentity)
        .map { it.copy(leagueLogo=logos[it.code].orEmpty()) }.sortedBy { kickoff(it)?.time ?: Long.MAX_VALUE }
}
private fun resolveMatch(link:NativeMatchLink, raw:List<Match>, displayed:List<Match>):Match? {
    val exact=raw.filter { link.matches(it.id,it.code,kickoff(it)?.let{date->utcFeedDay(date.time).replace("-","")}.orEmpty()) }
    val only=exact.distinctBy(::matchIdentity).singleOrNull() ?: return null
    return displayed.filter { matchIdentity(it)==matchIdentity(only) }.singleOrNull() ?: only
}

private fun parseMatchDetails(m:Match,data:JSONObject): MatchDetails? {
    val header=data.optJSONObject("header") ?: return null
    val event=header.optJSONArray("competitions")?.optJSONObject(0) ?: return null
    val matchTime=kickoff(m) ?: return null
    if (header.optString("id") != m.id || event.optString("id") != m.id ||
        nativeInstant(event.optString("date")) != matchTime) return null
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
    val verifiedGoals=verifiedEspnGoalEvents(m,data).associateBy{it.id}
    val moments=buildList {
        for (j in 0 until (rows?.length() ?: 0)) {
            val row=rows?.optJSONObject(j) ?: continue
            val id=row.optString("id")
            val minute=row.optJSONObject("clock")?.optString("displayValue").orEmpty()
            val kind=row.optJSONObject("type")?.optString("type").orEmpty().lowercase(Locale.ROOT)
            if(id.isBlank() || minute.isBlank() || row.optBoolean("shootout")) continue
            val type=when {
                row.optBoolean("scoringPlay") && kind.startsWith("goal") && !kind.contains("own") && !kind.contains("disallow") && !kind.contains("overturn") -> "هدف"
                kind=="yellow-card" -> "بطاقة صفراء"
                kind=="red-card" || kind=="yellow-red-card" -> "بطاقة حمراء"
                kind=="substitution" -> "تبديل"
                else -> continue
            }
            val team=row.optJSONObject("team")?.optString("id") ?: continue
            if(team!=homeId && team!=awayId) continue
            val athlete=row.optJSONArray("participants")?.optJSONObject(0)?.optJSONObject("athlete")
            val person=athlete?.optString("displayName").orEmpty()
            val goal=verifiedGoals[id]
            val period=row.optJSONObject("period")?.optInt("number")?.takeIf{it in 1..4}
            val note=when {
                type=="هدف" && kind.contains("free-kick") -> "free-kick"
                type=="هدف" && kind.contains("penalty") -> "penalty"
                else -> ""
            }
            val outgoing=if(type=="تبديل") row.optJSONArray("participants")?.optJSONObject(1)
                ?.optJSONObject("athlete")?.optString("displayName").orEmpty() else ""
            add(Moment(id,minute,type,person,team==homeId,goal?.assist.orEmpty(),period,
                goal?.let{ScoreSides(it.homeScore.toString(),it.awayScore.toString())},note,outgoing))
        }
    }.distinctBy { it.id } + espnVarMoments(m,data)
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
            Player(playerName,slot.optString("jersey"),jersey,slot.optJSONObject("position")?.optString("abbreviation").orEmpty(),
                slot.optString("formationPlace").toIntOrNull(),validPlayerId(a.optString("id")).orEmpty(),
                nativePortraitUrl(a.optJSONObject("headshot")?.optString("href").orEmpty(),a.optString("id")))
        }.takeIf { it.size==11 } ?: emptyList()
    }
    val statsTeams=data.optJSONObject("boxscore")?.optJSONArray("teams")
    val stats=buildList {
        for (i in 0 until (statsTeams?.length() ?: 0)) {
            val group=statsTeams?.optJSONObject(i) ?: continue
            val id=group.optJSONObject("team")?.optString("id") ?: continue
            if(id!=homeId && id!=awayId) continue
            val values=group.optJSONArray("statistics") ?: continue
            val labels=mapOf("possessionPct" to "الاستحواذ","totalShots" to "التسديدات","shotsOnTarget" to "على المرمى",
                "wonCorners" to "الركنيات","foulsCommitted" to "الأخطاء","yellowCards" to "البطاقات الصفراء")
            for (j in 0 until values.length()) {
                val value=values.optJSONObject(j) ?: continue
                val label=labels[value.optString("name")] ?: continue
                val shown=value.optString("displayValue").trim()
                if(shown.isNotBlank()) add(MatchStat(id==homeId,label,shown))
            }
        }
    }
    val hr=roster("home",homeId)
    val ar=roster("away",awayId)
    return MatchDetails(moments,eleven(hr),eleven(ar),hr?.optString("formation").orEmpty(),
        ar?.optString("formation").orEmpty(),stats,data.optJSONObject("gameInfo")?.optJSONObject("venue")?.optString("fullName").orEmpty(),
        espnMatchProgress(event.optJSONObject("status") ?: header.optJSONObject("status"),
            home.optString("score"),away.optString("score"),System.currentTimeMillis()),
        verifiedArchiveHalfScore(home,away),
        header.optJSONObject("week")?.optInt("number")?.takeIf{it in 1..99 && m.code.matches(Regex("[a-z]{3}\\.[12]"))})
}

internal suspend fun fetchMatchDetails(m:Match):MatchDetails? = withContext(Dispatchers.IO) {
    if(m.provider=="sportscore") {
        if(!m.id.matches(Regex("ss:[a-zA-Z0-9]{1,64}")) || !m.sourceSlug.matches(Regex("[a-z0-9-]{1,200}"))) return@withContext null
        return@withContext try {
            val raw=fetchMatchData("/match?id=${m.id}&slug=${m.sourceSlug}")
            parseNativeWebDetails(m,JSONObject(raw))
        } catch(e:CancellationException){throw e} catch(_:Exception){null}
    }
    if(m.provider!="espn" || !m.id.all { it.isDigit() }) return@withContext null
    val c=URL("https://site.api.espn.com/apis/site/v2/sports/soccer/${m.code}/summary?event=${m.id}")
        .openConnection() as HttpURLConnection
    c.connectTimeout=4500
    c.readTimeout=4500
    try { c.inputStream.bufferedReader().use { parseMatchDetails(m,JSONObject(it.readText())) } }
    catch (e:CancellationException) { throw e } catch (_:Exception) { null }
    finally { c.disconnect() }
}

internal val LocalNativeLanguage=staticCompositionLocalOf { NativeLanguage.AR }
private val LocalHideResults=staticCompositionLocalOf { false }

@Composable
internal fun LText(value:String, modifier:Modifier=Modifier, color:Color=Color.Unspecified,
    fontSize:androidx.compose.ui.unit.TextUnit=androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight:FontWeight?=null, textAlign:TextAlign?=null, maxLines:Int=Int.MAX_VALUE,
    overflow:androidx.compose.ui.text.style.TextOverflow=androidx.compose.ui.text.style.TextOverflow.Clip) {
    Text(LocalNativeLanguage.current.text(value),modifier=modifier,color=color,fontSize=fontSize,
        fontWeight=fontWeight,textAlign=textAlign,maxLines=maxLines,overflow=overflow)
}

private sealed interface NativeDetailRoute {
    data class MatchView(val match:Match):NativeDetailRoute
    data class TeamView(val team:NativeTeamRef):NativeDetailRoute
    data class CompetitionView(val code:String):NativeDetailRoute
    data class PlayerView(val ref:NativePlayerRef):NativeDetailRoute
    data class PlayerCompareView(val first:NativePlayerRef?):NativeDetailRoute
}

@Composable
private fun App(activityLifecycle: Lifecycle, matchLink: MutableState<NativeMatchLink?>, cache: MutableState<Match?>, introRequested:MutableState<Boolean>, applyAppearance:(NinetyAppearance)->Unit, finishApp:()->Unit) {
    var tab by remember { mutableStateOf(0) }
    var settingsFocus by remember { mutableIntStateOf(0) }
    fun openMenuSection(index:Int){
        settingsFocus=when(index){51->1;52->2;54->4;else->0}
        tab=if(index in setOf(51,52,54))5 else index
    }
    var detailTrail by remember { mutableStateOf<List<NativeDetailRoute>>(emptyList()) }
    fun closeDetail() { detailTrail=detailTrail.dropLast(1) }
    fun openMatch(match:Match) { detailTrail=detailTrail+NativeDetailRoute.MatchView(match) }
    fun openTeam(team:NativeTeamRef) {
        val current=(detailTrail.lastOrNull() as? NativeDetailRoute.TeamView)?.team
        if(current!=null && current.league==team.league &&
            (current.name.equals(team.name,true)||isNativeTeam(current,team.name,team.crest,team.league))) return
        detailTrail=detailTrail+NativeDetailRoute.TeamView(team)
    }
    fun openCompetition(code:String) {
        competitionRouteCode(code,boardLeagues.keys)?.let { detailTrail=detailTrail+NativeDetailRoute.CompetitionView(it) }
    }
    fun openPlayer(ref:NativePlayerRef) { detailTrail=detailTrail+NativeDetailRoute.PlayerView(ref) }
    val listState=androidx.compose.foundation.lazy.rememberLazyListState()
    val tabState=rememberSaveableStateHolder()
    var exitDialog by remember { mutableStateOf(false) }
    var linkMissing by remember { mutableStateOf(false) }
    BackHandler {
        when {
            detailTrail.isNotEmpty() -> closeDetail()
            matchLink.value!=null -> { matchLink.value=null; cache.value=null }
            tab!=0 -> tab=0
            else -> exitDialog=true
        }
    }
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    val stored=remember(ctx0) { ctx0.getSharedPreferences("kz",0) }
    var language by remember { mutableStateOf(NativeLanguage.fromStored(stored.getString("appLanguage","ar"))) }
    var appearance by remember { mutableStateOf(NinetyAppearance.restored(stored.getString(NinetyAppearance.PREF_KEY,null))) }
    fun setAppearance(next:NinetyAppearance) {
        if(next==appearance)return
        appearance=next
        stored.edit().putString(NinetyAppearance.PREF_KEY,next.key).apply()
    }
    LaunchedEffect(appearance) { applyAppearance(appearance) }
    var textSize by remember { mutableStateOf(NinetyTextSize.restored(stored.getString(NinetyTextSize.PREF_KEY,null))) }
    fun setTextSize(next:NinetyTextSize) {
        textSize=next
        stored.edit().putString(NinetyTextSize.PREF_KEY,next.key).apply()
    }
    val deviceDensity=LocalDensity.current
    val appDensity=remember(deviceDensity,textSize){Density(deviceDensity.density,deviceDensity.fontScale*textSize.factor)}

    var hideResults by remember { mutableStateOf(stored.getBoolean("hideResultsNative",false)) }
    fun setHidden(hidden:Boolean) {
        hideResults=hidden
        stored.edit().putBoolean("hideResultsNative",hidden).apply()
        NativePinnedMatch.presentationChanged(ctx0)
        NativeScoreWidget.refreshAll(ctx0)
    }
    fun setLanguage(next:NativeLanguage) {
        language=next
        stored.edit().putString("appLanguage",next.tag).apply()
        NativePinnedMatch.presentationChanged(ctx0)
        NativeScoreWidget.refreshAll(ctx0)
    }
    var favorites by remember { mutableStateOf(stored.getStringSet("favTeams",emptySet()).orEmpty().toSet()) }
    fun toggleTeam(team:String) {
        favorites=if(team in favorites) favorites-team else favorites+team
        stored.edit().putStringSet("favTeams",favorites.toSet()).apply()
    }
    var followedCompetitions by remember {
        mutableStateOf(stored.getStringSet("nativeFollowedCompetitions",emptySet()).orEmpty()
            .filterTo(linkedSetOf()) { it in boardLeagues }.toSet())
    }
    fun toggleCompetition(code:String) {
        val next=toggleCompetitionFollow(followedCompetitions,code,boardLeagues.keys)
        if(next==followedCompetitions) return
        followedCompetitions=next
        stored.edit().putStringSet("nativeFollowedCompetitions",next).apply()
    }
    LaunchedEffect(favorites,followedCompetitions,hideResults,language) {
        NativeNewsNotifications.reconcile(ctx0)
    }
    fun backupState()=NativeBackup(favorites,stored.getStringSet("nativePinnedLeagues",emptySet()).orEmpty(),
        language,hideResults)
    fun applyBackup(backup:NativeBackup,restoreAppearance:Boolean) {
        val merged=mergeNativeBackup(backupState(),backup,restoreAppearance,boardLeagues.keys)
        stored.edit().putStringSet("favTeams",merged.teams.toSet())
            .putStringSet("nativePinnedLeagues",merged.competitions.toSet()).putString("appLanguage",merged.language.tag)
            .putBoolean("hideResultsNative",merged.hideResults).apply()
        favorites=merged.teams
        language=merged.language
        hideResults=merged.hideResults
    }
    var onboarded by remember { mutableStateOf(ctx0.getSharedPreferences("kz",0).getBoolean("onboarded",false)) }
    var board by remember { mutableStateOf<Map<String,List<Match>>>(emptyMap()) }
    var refresh by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(true) }
    var failures by remember { mutableIntStateOf(0) }
    var snapshots by remember { mutableStateOf<Map<String,List<Match>>>(emptyMap()) }
    var publicBoard by remember { mutableStateOf<List<Match>>(emptyList()) }
    var feedQuality by remember { mutableStateOf(BoardFeedQuality.CHECKING) }
    var primaryFeedAt by remember { mutableStateOf<Long?>(null) }
    var lastBoardAt by remember { mutableStateOf<Long?>(null) }
    val pendingLink=matchLink.value
    val allMatches = remember(board,snapshots,publicBoard) { mergeBoard(board.values+listOf(publicBoard),snapshots.values) }
    val candidates=remember(board,snapshots,publicBoard) { board.values.flatten()+publicBoard+snapshots.values.flatten() }
    LaunchedEffect(allMatches) {
        NativeMultiWatch.updateBoard(ctx0,allMatches)
        NativeScoreWidget.onBoardMatches(ctx0,allMatches)
    }
    LaunchedEffect(language,hideResults) { NativeScoreWidget.refreshAll(ctx0) }
    val pushReady=remember(ctx0) { nativeGoalPushReady(ctx0) }
    var alertTypes by remember { mutableStateOf(stored.getStringSet("nativeEventTypes",NativeAlertEvent.default).orEmpty().toSet()) }
    var expandedAlerts by remember { mutableStateOf(stored.getBoolean("nativeExpandedAlerts",false)) }
    fun setAlertType(type:String,on:Boolean) {
        val proposed=if(on) alertTypes+type else alertTypes-type
        alertTypes=proposed.intersect(NativeAlertEvent.supported)
        stored.edit().putStringSet("nativeEventTypes",alertTypes).apply()
    }
    LaunchedEffect(pushReady) {
        if(pushReady) withContext(Dispatchers.IO) { expandedMatchAlertsAvailable() }?.let { confirmed ->
            expandedAlerts=confirmed
            stored.edit().putBoolean("nativeExpandedAlerts",confirmed).apply()
        }
    }
    val activeAlertTypes=alertTypes.filterTo(linkedSetOf()) { type ->
        NativeAlertEvent.find(type)?.let { it.deployed || expandedAlerts }==true
    }
    val syncPrefs=remember(favorites,allMatches,language,hideResults,activeAlertTypes,followedCompetitions) {
        if(pushReady) nativeGoalPreferences(favorites,allMatches,language,hideResults,activeAlertTypes,followedCompetitions) else null
    }
    LaunchedEffect(syncPrefs?.toString()) {
        if(syncPrefs!=null) {
            delay(550)
            val prefs=NativePush.prefs(ctx0)
            if(prefs.getBoolean("enabled",false) && prefs.getString("preferences","")!=syncPrefs.toString()) {
                NativePush.command(ctx0,"sync",syncPrefs) { }
            }
        }
    }
    LaunchedEffect(refresh) {
        activityLifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if(publicBoard.isEmpty()) {
                val cached=stored.getString("publicFixtureCache",null)
                val day=utcFeedDay(System.currentTimeMillis())
                try {
                    if(cached!=null) publicBoard=withContext(Dispatchers.Default) {
                        parseNativeWebBoard(JSONObject(cached),day,System.currentTimeMillis(),boardLeagues,false)?.rows.orEmpty()
                    }
                } catch(e:CancellationException) { throw e } catch(_:Exception) { }
            }
            while(true) {
                val now=System.currentTimeMillis()
                val day=utcFeedDay(now)
                val hour=Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.HOUR_OF_DAY)
                val days=if(hour<4) listOf(day,utcFeedDay(now-86_400_000)) else listOf(day)
                val results=coroutineScope {
                    days.map { date -> async {
                        try {
                            val raw=fetchMatchData("/fixtures?date=$date")
                            val parsed=withContext(Dispatchers.Default){
                                parseNativeWebBoard(JSONObject(raw),date,System.currentTimeMillis(),boardLeagues)
                            }
                            if(parsed!=null && parsed.fresh && !parsed.partial && date==day) stored.edit().putString("publicFixtureCache",raw).apply()
                            parsed
                        } catch(e:CancellationException) { throw e } catch(_:Exception) { null }
                    } }.awaitAll()
                }
                val primary=results.firstOrNull()
                feedQuality=classifyBoardFeed(primary?.fresh==true,primary?.partial==true,results.size>1 &&
                    results.drop(1).any{it==null || !it.fresh || it.partial})
                primaryFeedAt=primary?.takeIf{it.fresh}?.observedAt
                val polledAt=System.currentTimeMillis()
                val rows=results.filterNotNull().flatMap{it.rows}
                val trustedDays=days.zip(results).filter{(_,r)->r?.fresh==true && !r.partial}.map{it.first}.toSet()
                publicBoard=(rows+publicBoard.filter{old->
                    val time=kickoff(old)?.time ?: return@filter false
                    val day=utcFeedDay(time)
                    day in days && day !in trustedDays && (old.phase=="finished" ||
                        (old.phase=="upcoming" && time>polledAt) ||
                        (old.phase=="live" && old.sourceProgress?.observedAt?.let{polledAt-it in 0..MATCH_CLOCK_FRESH_MS}==true))
                }).distinctBy{it.id}
                delay(75_000)
            }
        }
    }
    LaunchedEffect(pendingLink,onboarded,allMatches,candidates,cache.value) {
        if(pendingLink!=null && onboarded) {
            val match=resolveMatch(pendingLink,candidates,allMatches) ?: cache.value
            if(match!=null) {
                tab=0; detailTrail=listOf(NativeDetailRoute.MatchView(match))
                cache.value=null
                matchLink.value=null
            }
        }
    }
    LaunchedEffect(pendingLink,onboarded) {
        val day=pendingLink?.day
        if(pendingLink!=null && day!=null && pendingLink.id.startsWith("ss:") && onboarded) {
            val iso=day.take(4)+"-"+day.substring(4,6)+"-"+day.takeLast(2)
            val target=runCatching{ nativeInstant(iso+"T00:00Z")?.time }.getOrNull()
            val now=System.currentTimeMillis()
            if(target!=null && now-target in -86_400_000L..7L*86_400_000L) try {
                val data=fetchMatchData("/fixtures?date=$iso")
                val rows=withContext(Dispatchers.Default) { parseNativeWebBoard(JSONObject(data),iso,now,boardLeagues)?.rows }
                val fixture=rows.orEmpty().singleOrNull{pendingLink.matches(it.id,it.code,day)}
                if(fixture!=null && matchLink.value==pendingLink) cache.value=fixture
            } catch(e:CancellationException){throw e}catch(_:Exception){}
        }
    }
    LaunchedEffect(pendingLink,onboarded) {
        if(pendingLink!=null && onboarded) {
            delay(16_000)
            if(matchLink.value==pendingLink) {
                linkMissing=true
                cache.value=null
                matchLink.value=null
            }
        }
    }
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
                failures = loadBoard { code, matches ->
                    val now=System.currentTimeMillis()
                    if(matches!=null) {
                        board=board+(code to matches)
                        lastBoardAt=now
                    } else {
                        // Preserve useful results/schedules on failure, not a stale ESPN live badge.
                        board=board+(code to board[code].orEmpty().filter{row->row.phase=="finished" ||
                            (row.phase=="upcoming" && (kickoff(row)?.time ?: 0L)>now) ||
                            (row.phase=="live" && row.sourceProgress?.observedAt?.let{now-it in 0..MATCH_CLOCK_FRESH_MS}==true)})
                    }
                }
                checking = false
                delay(60_000L)
            }
        }
    }
    CompositionLocalProvider(LocalNativeLanguage provides language, LocalHideResults provides hideResults,
        LocalNinetyAppearance provides appearance, LocalDensity provides appDensity,
        LocalLayoutDirection provides if(language.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    MaterialTheme(colorScheme=Ninety.colors, shapes=Ninety.shapes, typography=Ninety.typographyFor(language)) {
        NinetyBetaUpdates(activityLifecycle, eligibleToShow = onboarded && !introRequested.value &&
            !exitDialog && !linkMissing && matchLink.value == null && detailTrail.isEmpty() && tab == 0)
        if(linkMissing) AlertDialog(onDismissRequest={linkMissing=false},
            title={LText("فتح المباراة")},text={LText("ما لقينا المباراة في القائمة الحالية.")},
            confirmButton={TextButton(onClick={linkMissing=false}){LText("إغلاق")}})
        if(exitDialog) NinetyExitPrompt(
            keepWatching={exitDialog=false},
            exit={exitDialog=false;finishApp()}
        )
        Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                if(onboarded && detailTrail.isEmpty()) Surface(color=Ninety.appBar) {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min=50.dp).padding(horizontal=14.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) { NinetyBrand() }
                        IconButton(onClick={tab=9;detailTrail=emptyList()},modifier=Modifier.semantics{contentDescription=language.text("لوحة المتابعة")}) {
                            CompositionLocalProviderColor(Ninety.ink){NinetyNavIcon(17)}
                        }
                        IconButton(onClick={tab=3;detailTrail=emptyList()},modifier=Modifier.semantics{contentDescription=language.text("البحث")}) {
                            CompositionLocalProviderColor(Ninety.ink){NinetyNavIcon(3)}
                        }
                        IconButton(onClick={openMenuSection(52);detailTrail=emptyList()},modifier=Modifier.semantics{contentDescription=language.text("إشعارات المباريات")}) {
                            CompositionLocalProviderColor(Ninety.ink){NinetyNavIcon(16)}
                        }
                    }
                }
            },
            bottomBar = {
                val route=detailTrail.lastOrNull() as? NativeDetailRoute.MatchView
                val active=route?.match
                val compactRoute=active!=null && (allMatches.firstOrNull { matchIdentity(it)==matchIdentity(active) } ?: active).phase in setOf("live","finished")
                if(!compactRoute) NavigationBar(containerColor=Ninety.appBar,tonalElevation=0.dp) {
                    listOf(Triple(0,0,"المباريات"),Triple(4,15,"الأخبار"),Triple(2,2,"متابعتي"),Triple(11,19,"المزيد")).forEach { (index,icon,label) ->
                        NavigationBarItem(selected=tab==index||index==11&&tab in setOf(5,6,7,8,9,10),
                            onClick={tab=index;detailTrail=emptyList()},icon={NinetyNavIcon(icon)},
                            label={LText(label,fontSize=11.sp,maxLines=1)},
                            colors=NavigationBarItemDefaults.colors(selectedIconColor=Ninety.selectionInk,selectedTextColor=Ninety.selectionInk,
                                unselectedIconColor=Ninety.subtle,unselectedTextColor=Ninety.subtle,indicatorColor=Ninety.selectionFill))
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(Bg)) {
                if (onboarded && matchLink.value!=null) {
                    LText("جاري فتح المباراة…",modifier=Modifier.align(Alignment.Center))
                } else if (!onboarded) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        LanguagePicker(language,::setLanguage)
                        LText("اختر فرقك المفضلة", color=Ninety.ink, fontSize=24.sp, fontWeight=FontWeight.Black)
                        listOf("الهلال السوداني","المريخ","الهلال السعودي","النصر","الأهلي","الزمالك","ريال مدريد","برشلونة","مانشستر سيتي","ليفربول","أرسنال","بايرن ميونخ").forEach { team ->
                            val sel=team in favorites
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if(sel) Ninety.brandGold else Card).clickable{toggleTeam(team)}.padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
                                Text(language.favorite(team), color=if(sel) Ninety.goldInk else Ninety.ink, modifier=Modifier.weight(1f), fontWeight=FontWeight.Bold)
                                LText(if(sel) "✓" else "＋", color=if(sel) Ninety.goldInk else Gold, fontWeight=FontWeight.Black)
                            }
                        }
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ninety.brandGold).clickable{ ctx0.getSharedPreferences("kz",0).edit().putBoolean("onboarded",true).apply(); onboarded=true }.padding(16.dp), contentAlignment=Alignment.Center){ LText("ابدأ المتابعة", color=Ninety.goldInk, fontWeight=FontWeight.Black) }
                    }
                } else AnimatedContent(targetState = detailTrail.lastOrNull(), transitionSpec = {
                    slideInHorizontally { it/3 } + fadeIn() togetherWith slideOutHorizontally { -it/3 } + fadeOut()
                }, label="nav") { route ->
                    when(route) {
                        is NativeDetailRoute.MatchView -> {
                            val m=route.match
                            val previous=detailTrail.dropLast(1).lastOrNull()
                            tabState.SaveableStateProvider("match:${m.code}:${m.id}") {
                                MatchPage(allMatches.firstOrNull { matchIdentity(it)==matchIdentity(m) } ?: m,
                                    allMatches,favorites,::toggleTeam,activityLifecycle,::openTeam,::openPlayer,::closeDetail,
                                    when(previous) {
                                        is NativeDetailRoute.TeamView -> "رجوع للفريق"
                                        is NativeDetailRoute.CompetitionView -> "رجوع للبطولة"
                                        else -> "رجوع للمباريات"
                                    },activeRoute=detailTrail.lastOrNull()==route)
                            }
                        }
                        is NativeDetailRoute.TeamView -> tabState.SaveableStateProvider("team:${route.team.league}:${route.team.name}") {
                            NativeTeamPage(route.team,allMatches,favorites,::toggleTeam,::openMatch,::openPlayer,::openTeam,::openCompetition,
                                {tab=5;detailTrail=emptyList()},::closeDetail)
                        }
                        is NativeDetailRoute.CompetitionView -> tabState.SaveableStateProvider("competition-hub:${route.code}") {
                            CompetitionHub(route.code,allMatches,followedCompetitions,::toggleCompetition,::openMatch,::openTeam,
                                true,::closeDetail) { tab=5;detailTrail=emptyList() }
                        }
                        is NativeDetailRoute.PlayerView -> NativePlayerPage(route.ref,language,allMatches,::openMatch,::closeDetail) { ref ->
                            detailTrail=detailTrail+NativeDetailRoute.PlayerCompareView(ref)
                        }
                        is NativeDetailRoute.PlayerCompareView -> NativePlayerComparePage(route.first,language,allMatches,::closeDetail)
                        null -> when(tab) {
                            9 -> NativeMultiWatchPage(allMatches,language,hideResults,activityLifecycle,::openMatch){tab=0}
                            10 -> NativePlayerComparePage(null,language,allMatches){tab=0}
                            11 -> NinetySectionsPage(language,onOpen={index->openMenuSection(index);detailTrail=emptyList()})
                            5 -> SettingsPage(favorites, followedCompetitions, ::toggleTeam, language, ::setLanguage, appearance, ::setAppearance, textSize, ::setTextSize, settingsFocus, allMatches, hideResults, ::setHidden,
                                ::backupState,::applyBackup,activeAlertTypes,expandedAlerts,::setAlertType) { tab=2;detailTrail=emptyList() }
                            4 -> tabState.SaveableStateProvider("highlights-news") { NinetyHighlightsPage() }
                            6 -> StandingsPage()
                            7 -> tabState.SaveableStateProvider("competition-list") {
                                CompetitionsPage(followedCompetitions,::toggleCompetition,::openCompetition)
                            }
                            8 -> tabState.SaveableStateProvider("competition-sudan") {
                                CompetitionHub("sud.1",allMatches,followedCompetitions,::toggleCompetition,::openMatch,::openTeam,
                                    false,{tab=0;detailTrail=emptyList()}) {tab=5;detailTrail=emptyList()}
                            }
                            else -> tabState.SaveableStateProvider("board-$tab") {
                                Home(tab, allMatches, checking, failures, feedQuality, primaryFeedAt, lastBoardAt,
                                    if(tab==0)listState else null, favorites, ::toggleTeam, followedCompetitions, ::toggleCompetition, { refresh++ },
                                    { index->tab=index;detailTrail=emptyList() }, ::openMatch, ::openTeam, ::openCompetition)
                            }
                        }
                    }
                }
            }
        }
            if(introRequested.value && matchLink.value==null) {
                NinetyPitchIntro { introRequested.value=false }
            }
        }
    }
}
}

@Composable
private fun Home(tab:Int, matches:List<Match>, loading:Boolean, failures:Int, feed:BoardFeedQuality, primaryAt:Long?, refreshedAt:Long?,
    boardListState:androidx.compose.foundation.lazy.LazyListState?, favorites:Set<String>, toggleTeam:(String)->Unit,
    followedCompetitions:Set<String>, toggleCompetition:(String)->Unit,
    refresh:()->Unit, openSection:(Int)->Unit, open:(Match)->Unit, openTeam:(NativeTeamRef)->Unit,
    openCompetition:(String)->Unit) {
    var mode by rememberSaveable(tab) { mutableStateOf("upcoming") }
    var query by rememberSaveable(tab) { mutableStateOf("") }
    var filters by rememberSaveable(tab) { mutableStateOf(tab==3) }
    var league by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    var showAllHome by rememberSaveable(tab) { mutableStateOf(false) }
    val hasFollows=favorites.isNotEmpty() || followedCompetitions.isNotEmpty()
    val followingOnly=tab==0 && !showAllHome
    var healthNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(primaryAt) { while(true){ healthNow=System.currentTimeMillis();delay(15_000L) } }
    val health=boardFeedAt(feed,primaryAt,healthNow)
    val localFollows=tab==2 || followingOnly
    val baseMatches=remember(matches,localFollows,favorites,followedCompetitions) {
        if(localFollows) nativeMatchesInFollowScope(matches,favorites,followedCompetitions) else matches
    }
    val activeLeague=league.takeIf { selected -> selected!=null && tab==0 && baseMatches.any { it.code==selected } }
    val scoped=remember(baseMatches,activeLeague) {
        if(activeLeague==null) baseMatches else baseMatches.filter { it.code==activeLeague }
    }
    val scopeKey=if(followingOnly) "follow:"+favorites.hashCode()+":"+followedCompetitions.hashCode()+":"+activeLeague
        else "all:"+activeLeague
    val language=LocalNativeLanguage.current
    val bar = Ninety.bg
    val muted = Ninety.subtle
    val today = boardDate(0)
    val tomorrow = boardDate(1)
    val shown = remember(scoped, query, tab, mode, favorites, followedCompetitions, today,language) {
        scoped.filter { m ->
            val day = boardDay(m)
            val view = when (tab) {
                1 -> m.phase=="live"
                2 -> true
                3 -> query.isNotBlank()
                else -> when(mode) {
                    "finished" -> m.phase=="finished" && day.isNotBlank() && day<=today
                    "live" -> m.phase=="live"
                    else -> m.phase=="live" || m.phase=="upcoming" && day>=today
                }
            }
            view && (query.isBlank() || listOf(m.home,m.away,arTeam(m.home),arTeam(m.away),m.league,language.text(m.league)).any { it.contains(query.trim(),true) })
        }
    }
    val timelineMode=tab==0 && mode=="upcoming" && query.isBlank()
    val timeline=remember(scoped,today,timelineMode) {
        if(timelineMode) buildHomeTimeline(scoped,today,::boardDay,::matchIdentity) else null
    }
    val sections = remember(shown, mode) {
        val groups = shown.groupBy { if (it.phase=="live") "LIVE" else boardDay(it) }.entries
        groups.sortedWith(compareBy({ it.key!="LIVE" }, { if (mode=="finished") -(it.key.toIntOrNull() ?: 0) else it.key.toIntOrNull() ?: 0 }))
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(bar).padding(horizontal=14.dp,vertical=3.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                LText(listOf("المباريات","مباشر","متابعتي","البحث").getOrElse(tab) { "المباريات" },
                    color=Ninety.ink,fontSize=22.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if(tab==0 || tab==1) BoardUpdateLabel(health,refreshedAt,loading,refresh)
                else TextButton(onClick=refresh,enabled=!loading){LText("تحديث",fontSize=11.sp)}
            }
            if(tab==0) {
                HomeScopeSwitch(showAllHome,mode) { filter ->
                    when(filter) {
                        "following" -> {showAllHome=false;mode="upcoming";league=null}
                        "all" -> {showAllHome=true;mode="upcoming";league=null}
                        "live" -> {mode=if(mode=="live")"upcoming" else "live";if(!hasFollows)showAllHome=true}
                    }
                }
                if(!followingOnly || hasFollows) {
                    HomeQuickFilters(activeLeague,scoped,baseMatches,{league=it},openSection,followingOnly)
                }
            }
            if(tab==2) {
                Surface(onClick={openSection(9)},shape=RoundedCornerShape(12.dp),color=Ninety.panel,
                    border=androidx.compose.foundation.BorderStroke(1.dp,Ninety.line),modifier=Modifier.fillMaxWidth()){
                    Row(Modifier.padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(15)}
                        Text(if(language.rtl)"لوحة المتابعة" else "Watchboard",color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=13.sp,modifier=Modifier.weight(1f))
                        Text(if(language.rtl)"حتى ٤ مباريات" else "Up to 4 matches",color=Ninety.subtle,fontSize=10.sp)
                        CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(9)}
                    }
                }
            }
        }
        if (tab==1) TextButton(onClick={filters=!filters},modifier=Modifier.padding(horizontal=8.dp)) {
            LText(if(filters) "إخفاء البحث" else "البطولة والبحث")
        }
        if (filters) OutlinedTextField(value=query,onValueChange={query=it},
            placeholder={LText("ابحث عن فريق أو بطولة")},singleLine=true,
            modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp))
        if(followingOnly && !hasFollows) {
            Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                LText("اختار المباريات الداير تشوفها",color=Ninety.ink,fontSize=18.sp,fontWeight=FontWeight.Bold)
                LText("تابع بطولاتك وفرقك، ومبارياتها بتظهر هنا.",color=Ninety.subtle)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick={openSection(7)}){LText("اختار البطولات",fontSize=12.sp)}
                    OutlinedButton(onClick={openSection(3)}){LText("ابحث عن فريق",fontSize=12.sp)}
                }
            }
        } else if(timeline!=null && boardListState!=null) {
            HomeTimelineList(timeline,boardListState,today,boardDate(-1),tomorrow,loading,health,scopeKey,open,followingOnly,openCompetition){mode="finished"}
        } else if (shown.isEmpty() && loading && matches.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator(color=Gold) }
        } else {
            if(tab==0 && mode=="finished") TextButton(onClick={mode="upcoming"},modifier=Modifier.padding(horizontal=12.dp)) {
                LText("رجوع للآن",fontSize=12.sp)
            }
            if (failures>0 && !loading && tab !in 0..1) LText("بعض البطولات ما اتحدّثت",color=muted, modifier=Modifier.padding(horizontal=14.dp))
            // Dedicated scroll state for All results and search; don't overwrite the Home position.
            val state=androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(state=state,contentPadding=PaddingValues(12.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                if(tab==2) {
                    item(key="following-heading") {
                        Row(Modifier.fillMaxWidth().padding(start=2.dp),verticalAlignment=Alignment.CenterVertically) {
                            LText("فرقك المفضلة",Modifier.weight(1f),Ninety.gold,15.sp,FontWeight.Bold)
                            TextButton(onClick={openSection(3)}) { LText("ابحث عن فريق",fontSize=12.sp) }
                        }
                    }
                    if(favorites.isNotEmpty()) {
                        val entries=favorites.sorted()
                        items(entries,key={"favorite:$it"}) { name ->
                            val ref=remember(name,matches) { favoriteTeamRef(name,matches) }
                            FollowedTeamRow(name,ref,language,openTeam,toggleTeam)
                        }
                    }
                    item(key="following-competitions-heading") {
                        Row(Modifier.fillMaxWidth().padding(start=2.dp),verticalAlignment=Alignment.CenterVertically) {
                            LText("البطولات المتابَعة",Modifier.weight(1f),Ninety.gold,15.sp,FontWeight.Bold)
                            TextButton(onClick={openSection(7)}) { LText("كل البطولات",fontSize=12.sp) }
                        }
                    }
                    items(followedCompetitions.sortedBy { language.text(boardLeagues[it] ?: it) },key={"follow-league:$it"}) { code ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card)
                            .clickable(role=Role.Button){openCompetition(code)}.padding(horizontal=10.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            LText(boardLeagues[code] ?: code,Modifier.weight(1f),Ninety.competitionInk(Ninety.ink),14.sp,FontWeight.Bold)
                            TextButton(onClick={toggleCompetition(code)}) { LText("إلغاء المتابعة",fontSize=11.sp) }
                        }
                    }
                    if(favorites.isNotEmpty() || followedCompetitions.isNotEmpty()) item(key="following-matches-heading") {
                        LText("مباريات متابعتك",Modifier.padding(top=14.dp,bottom=4.dp),Ninety.gold,15.sp,FontWeight.Bold)
                    }
                }
                if (shown.isEmpty()) item {
                    LText(when {
                        loading -> "جاري تحميل المباريات…"
                        tab==3 && query.isBlank() -> "اكتب اسم الفريق أو البطولة"
                        tab==2 && favorites.isEmpty() && followedCompetitions.isEmpty() -> "تابع فريق أو بطولة عشان تظهر مبارياتها هنا."
                        (tab==0 || tab==1) && health != BoardFeedQuality.FRESH -> boardEmptyLabel(health,followingOnly,mode=="live" || tab==1)
                        followingOnly -> boardEmptyLabel(health,true,mode=="live")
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
                                SimpleDateFormat(if(language.rtl) "EEEE، d MMMM" else "EEEE, d MMMM", language.locale).format(it)
                            } ?: "المباريات"
                        }
                        Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=3.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(day=="LIVE") Box(Modifier.padding(end=6.dp).size(7.dp).background(Ninety.live,CircleShape))
                            Text(language.text(title),color=if(day=="LIVE")Ninety.live else Ninety.ink,fontWeight=FontWeight.Bold,fontSize=15.sp)
                            Spacer(Modifier.weight(1f))
                            Text(language.matchCount(list.size),color=Ninety.subtle,fontSize=11.sp)
                        }
                    }
                    list.groupBy { it.code }.forEach { (code, games) ->
                        item(key="league:$day:$code") {
                            LeagueBand(games.first().league,true,games.first().leagueLogo,code.takeIf { it in boardLeagues }?.let { leagueCode -> { openCompetition(leagueCode) } })
                        }
                        items(games,key={"${it.code}:${it.id}"}) { m -> MatchCard(m){open(m)} }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScopeSwitch(showAll:Boolean,mode:String,onPick:(String)->Unit) {
    val dark=Ninety.referenceDark
    Row(Modifier.fillMaxWidth().heightIn(min=40.dp).selectableGroup(),
        horizontalArrangement=Arrangement.spacedBy(if(dark) 5.dp else 7.dp),
        verticalAlignment=Alignment.CenterVertically) {
        listOf(Triple("following","متابعتي",!showAll && mode!="live"),Triple("all","كل المباريات",showAll && mode!="live"),
            Triple("live","مباشر",mode=="live")).forEach{(id,label,on)->
            val shape=RoundedCornerShape(10.dp)
            Box(Modifier.weight(1f).heightIn(min=44.dp).clip(shape)
                .background(if(on) Ninety.selectionFill else Ninety.appBar)
                .selectable(selected=on,role=Role.Tab,onClick={onPick(id)})
                .padding(horizontal=5.dp,vertical=2.dp),contentAlignment=Alignment.Center) {
                LText(label,color=if(on) Ninety.selectionInk else Ninety.subtle,fontSize=Ninety.readable(12),
                    maxLines=2,textAlign=TextAlign.Center,fontWeight=if(on) FontWeight.Bold else FontWeight.Medium)
                if(on) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.72f).height(2.dp)
                    .background(Ninety.selectionLine,RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun BoardUpdateLabel(health:BoardFeedQuality,last:Long?,loading:Boolean,onRefresh:()->Unit) {
    val label=when(health) {
        BoardFeedQuality.CHECKING -> "جاري التحديث"
        BoardFeedQuality.FRESH -> "البيانات محدّثة"
        BoardFeedQuality.PARTIAL -> "تحديث جزئي"
        BoardFeedQuality.STALE -> if(last==null)"المصدر غير متاح" else "بيانات غير محدثة"
    }
    val dot=when(health) {
        BoardFeedQuality.FRESH -> Ninety.sync
        BoardFeedQuality.PARTIAL,BoardFeedQuality.STALE -> Ninety.gold
        BoardFeedQuality.CHECKING -> Ninety.line
    }
    TextButton(onClick=onRefresh,enabled=!loading,contentPadding=PaddingValues(horizontal=4.dp)) {
        Box(Modifier.size(6.dp).background(dot,CircleShape))
        Spacer(Modifier.width(6.dp))
        LText(label,color=Ninety.subtle,fontSize=10.sp,maxLines=2)
    }
}

@Composable
private fun HomeQuickFilters(selected:String?,visible:List<Match>,all:List<Match>,onPick:(String?)->Unit,
    openSection:(Int)->Unit,followingOnly:Boolean) {
    val language=LocalNativeLanguage.current
    var expanded by remember {mutableStateOf(false)}
    val choices=remember(all,language) { all.distinctBy{it.code}.sortedBy{language.text(it.league)} }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f)){
            FilterChip(selected=true,onClick={expanded=true},modifier=Modifier.fillMaxWidth(),
                label={LText(selected?.let{boardLeagues[it]} ?: "البطولات",fontSize=10.sp,maxLines=1)},
                leadingIcon={NinetyNavIcon(11)})
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.heightIn(max=400.dp)){
                DropdownMenuItem(text={LText(if(followingOnly) "كل بطولات متابعتك" else "كل البطولات")},onClick={onPick(null);expanded=false})
                choices.forEach{m->DropdownMenuItem(text={LText(m.league,color=Ninety.competitionInk(Ninety.ink))},onClick={onPick(m.code);expanded=false})}
                if(visible.isEmpty()&&selected!=null) DropdownMenuItem(text={LText("فتح الأقسام")},onClick={expanded=false;openSection(7)})
            }
        }
        FilterChip(selected=false,onClick={openSection(8)},label={LText("كورة السودان",fontSize=10.sp,maxLines=1)})
        FilterChip(selected=false,onClick={openSection(2)},label={LText("المفضلة",fontSize=10.sp,maxLines=1)})
    }
}

@Composable
private fun HomeTimelineList(plan:HomeTimeline,state:androidx.compose.foundation.lazy.LazyListState,
    today:String,yesterday:String,tomorrow:String,loading:Boolean,health:BoardFeedQuality,filter:String?,
    open:(Match)->Unit,followingOnly:Boolean,openCompetition:(String)->Unit,openResults:()->Unit) {
    val language=LocalNativeLanguage.current
    var initiallyPositioned by rememberSaveable(filter) { mutableStateOf(false) }
    var deliberatelyScrolled by rememberSaveable(filter) { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val observeInput=remember(filter) {
        object:NestedScrollConnection {
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(source==NestedScrollSource.UserInput && available.y!=0f) deliberatelyScrolled=true
                return Offset.Zero
            }
        }
    }
    val ready=plan.currentMatches>0 || !loading
    LaunchedEffect(state,ready,plan,deliberatelyScrolled,filter) {
        if (!ready || deliberatelyScrolled) return@LaunchedEffect
        if (!initiallyPositioned) {
            state.scrollToItem(plan.anchor)
            initiallyPositioned=true
        }
        snapshotFlow {
            state.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index==state.firstVisibleItemIndex }?.key as? String
        }.collect { firstKey ->
            if (plan.needsCurrentReanchor(firstKey,deliberatelyScrolled)) state.scrollToItem(plan.anchor)
        }
    }
    Column(Modifier.fillMaxSize()) {
      Row(Modifier.fillMaxWidth().heightIn(min=33.dp).padding(horizontal=6.dp),
          horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
          if(plan.archivedMatches>0) Row(Modifier.padding(horizontal=12.dp).clip(RoundedCornerShape(7.dp)).clickable {
              deliberatelyScrolled=true
              scope.launch{state.animateScrollToItem((plan.anchor-3).coerceAtLeast(0))}
          }.padding(horizontal=4.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically){
              CompositionLocalProviderColor(Ninety.subtle){NinetyNavIcon(12)}
              Spacer(Modifier.width(4.dp))
              LText("النتائج السابقة فوق",color=Ninety.subtle,fontSize=10.sp)
          } else Spacer(Modifier.width(4.dp))
          TextButton(onClick=openResults,contentPadding=PaddingValues(horizontal=7.dp,vertical=2.dp),
              modifier=Modifier.heightIn(min=38.dp)){LText("جميع النتائج",fontSize=12.sp)}
      }
      BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val viewport=maxHeight
        LazyColumn(state=state,modifier=Modifier.fillMaxSize().nestedScroll(observeInput).alpha(if(initiallyPositioned)1f else 0f),
            contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=58.dp)) {
            items(plan.rows,key={it.key},contentType={ it.javaClass.simpleName }) { row ->
                when(row) {
                    is BoardRow.MatchRow -> Box(Modifier.heightIn(min=45.dp)) {
                        MatchCard(row.match,grouped=true,groupFirst=row.groupFirst,groupLast=row.groupLast){open(row.match)}
                    }
                    is BoardRow.LeagueRow -> LeagueBand(row.league,row.sectionFirst,row.logo,
                        row.code.takeIf { it in boardLeagues }?.let { code -> { openCompetition(code) } })
                    is BoardRow.DateRow -> {
                        if(row.phase==BoardTime.EMPTY) {
                            LText(boardEmptyLabel(health,followingOnly,false),color=Ninety.subtle,
                                modifier=Modifier.padding(vertical=10.dp),fontSize=13.sp)
                            if(plan.archivedMatches>0) LText("مرّر للأعلى للنتائج السابقة",color=Ninety.gold,fontSize=12.sp)
                        } else {
                            val dayLabel=when(row.day) {
                                "LIVE" -> language.text("شغّالة الآن")
                                today -> language.text("اليوم")
                                yesterday -> language.text("أمس")
                                tomorrow -> language.text("بكرة")
                                else -> row.sample?.let(::kickoff)?.let{
                                    SimpleDateFormat(if(language.rtl)"EEEE، d MMMM" else "EEEE, d MMMM",language.locale).format(it)
                                } ?: language.text("المباريات")
                            }
                            Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=5.dp),verticalAlignment=Alignment.CenterVertically) {
                                if(row.phase==BoardTime.LIVE) Box(Modifier.padding(end=6.dp).size(7.dp).background(Ninety.live,CircleShape))
                                val label=if(row.phase==BoardTime.ARCHIVE) dayLabel+" · "+language.text("النتائج السابقة") else dayLabel
                                val dark=Ninety.referenceDark
                                Text(label,color=if(row.phase==BoardTime.LIVE) Ninety.gold else Ninety.ink,
                                    fontWeight=FontWeight.Bold,fontSize=Ninety.readable(15,3),modifier=Modifier.weight(1f),maxLines=2)
                                Text(language.matchCount(row.count),color=Ninety.subtle,fontSize=11.sp,
                                    modifier=Modifier.padding(start=6.dp).let {
                                        if(dark) it.background(Ninety.appBar,RoundedCornerShape(20.dp))
                                            .padding(horizontal=8.dp,vertical=2.dp) else it
                                    })
                            }
                        }
                    }
                }
            }
            // If the list ends immediately after the anchor, reserve just enough height for it to sit at the top.
            val room=(viewport-(plan.currentMatches*42).dp).coerceAtLeast(0.dp)
            if(plan.archivedMatches>0 && room>0.dp) item(key="board:bottom-room") {
                Spacer(Modifier.height(room))
            }
        }
        if(!initiallyPositioned) Box(Modifier.fillMaxSize().background(Ninety.bg),contentAlignment=Alignment.Center) {
            CircularProgressIndicator(color=Ninety.gold)
        }
        val threshold=with(androidx.compose.ui.platform.LocalDensity.current){24.dp.roundToPx()}
        val away=deliberatelyScrolled && initiallyPositioned &&
            (state.firstVisibleItemIndex!=plan.anchor || state.firstVisibleItemScrollOffset>threshold)
        if(away) Surface(onClick={
            scope.launch {
                state.scrollToItem(plan.anchor)
                deliberatelyScrolled=false
            }
        },modifier=Modifier.align(Alignment.BottomStart).padding(13.dp),shape=RoundedCornerShape(12.dp),
            contentColor=Ninety.gold, color=Ninety.goldBg,shadowElevation=5.dp) {
            Row(Modifier.padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                NinetyNavIcon(if(state.firstVisibleItemIndex<plan.anchor)13 else 12)
                Spacer(Modifier.width(4.dp))
                LText("رجوع للآن",color=Ninety.gold,fontSize=11.sp,fontWeight=FontWeight.Bold)
            }
        }
      }
    }
}

@Composable
private fun LeagueBand(label:String,first:Boolean,logo:String="",open:(()->Unit)?=null) {
    val top=RoundedCornerShape(topStart=12.dp,topEnd=12.dp)
    val direction=Modifier.fillMaxWidth().padding(top=if(first)0.dp else if(Ninety.referenceDark) 10.dp else 7.dp).clip(top).background(Ninety.leaguePanel)
    val target=if(open==null) direction else direction.heightIn(min=40.dp).clickable(role=Role.Button,onClick=open)
    Row(target.padding(horizontal=9.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        NinetyCrest(logo,25.dp)
        LText(label,Modifier.weight(1f),Ninety.competitionInk(if(open==null) Ninety.subtle else Ninety.ink),Ninety.readable(12,3),FontWeight.Bold)
        if(open!=null) CompositionLocalProviderColor(Ninety.gold) { NinetyNavIcon(9) }
    }
}

@Composable
fun MatchCard(m:Match, grouped:Boolean=false,groupFirst:Boolean=true,groupLast:Boolean=true,onClick:()->Unit) {
    val language=LocalNativeLanguage.current
    val hidden=LocalHideResults.current
    val time=kickoff(m)?.let{SimpleDateFormat("HH:mm",language.locale).format(it)} ?: "—"
    val tile=when {
        !grouped -> RoundedCornerShape(14.dp)
        groupLast -> RoundedCornerShape(bottomStart=12.dp,bottomEnd=12.dp)
        else -> RoundedCornerShape(0.dp)
    }
    val dark=Ninety.referenceDark
    val frame=Modifier.fillMaxWidth().clip(tile).background(Ninety.panel).let {
        if(grouped)it else it.border(1.dp,Ninety.line,tile)
    }.clickable{onClick()}
    Column(frame) {
        if(grouped && (dark || !groupFirst)) HorizontalDivider(color=Ninety.line)
        Row(Modifier.fillMaxWidth().heightIn(min=83.dp).padding(horizontal=8.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            MatchBoardTeam(m.home,m.homeLogo,Modifier.weight(1f))
            Column(Modifier.widthIn(min=62.dp,max=88.dp).clip(RoundedCornerShape(9.dp)).background(Ninety.scorePlate).padding(vertical=4.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                if(m.phase=="upcoming") {
                    Text(time,color=Ninety.ink,fontWeight=FontWeight.Bold,fontSize=Ninety.readable(12))
                    LText("لم تبدأ",color=Ninety.subtle,fontSize=Ninety.readable(9,1),maxLines=1)
                } else {
                    if(hidden) Text("—",color=Ninety.subtle,fontSize=Ninety.readable(12))
                    else MatchScore(m,Ninety.ink,19)
                    val liveMinute=verifiedLiveClock(m,System.currentTimeMillis())
                    if(liveMinute!=null) ClockText(liveMinute,if(dark) 10 else 9,Ninety.live)
                    else LText(matchStateLabel(m),color=if(m.phase=="live")Ninety.live else Ninety.subtle,fontSize=Ninety.readable(9,1),maxLines=1)
                }
            }
            MatchBoardTeam(m.away,m.awayLogo,Modifier.weight(1f))
        }
    }
}

@Composable
private fun MatchBoardTeam(name:String,crest:String,modifier:Modifier) {
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        NinetyCrest(crest,30.dp)
        Text(LocalNativeLanguage.current.team(name),color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.SemiBold,
            maxLines=2,textAlign=TextAlign.Center,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun MatchScore(m:Match, color:Color, size:Int) {
    val scores=scoreSides(m.score)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(scores.home,color=color,fontSize=size.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Bold)
        Text("–",color=color,fontSize=size.sp,fontFamily=Ninety.font)
        Text(scores.away,color=color,fontSize=size.sp,fontFamily=Ninety.font,fontWeight=FontWeight.Bold)
    }
}

@Composable
private fun ClockText(value:String,size:Int,tint:Color) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(value,color=tint,fontSize=size.sp,fontWeight=FontWeight.Bold,fontFamily=FontFamily.Monospace,
            maxLines=1,softWrap=false,textAlign=TextAlign.Center)
    }
}

@Composable
private fun MatchHeaderTeam(m:Match,home:Boolean,favorites:Set<String>,openTeam:(NativeTeamRef)->Unit,
    toggleTeam:(String)->Unit,modifier:Modifier) {
    val language=LocalNativeLanguage.current
    val source=if(home)m.home else m.away
    val crest=if(home)m.homeLogo else m.awayLogo
    val team=arTeam(source)
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally) {
        val teamLabel=language.team(source)
        Column(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role=Role.Button,onClickLabel=language.text("افتح صفحة الفريق")) {
                openTeam(NativeTeamRef(source,crest,m.code))
            }.padding(horizontal=3.dp,vertical=6.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
            NinetyCrest(crest,62.dp)
            Text(teamLabel,color=Ninety.ink,fontSize=Ninety.readable(13),fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,
                maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        TextButton(onClick={toggleTeam(team)},contentPadding=PaddingValues(horizontal=3.dp,vertical=2.dp)) {
            LText(if(team in favorites) "متابَع" else "متابعة",fontSize=11.sp)
        }
    }
}

@Composable
private fun MatchHeaderClock(m:Match,scheduled:Long?,now:Long,hidden:Boolean,modifier:Modifier) {
    val language=LocalNativeLanguage.current
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val width=maxWidth.value
        val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
        val remaining=if(m.phase=="upcoming") matchStartsIn(scheduled,now) else null
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
            if(m.phase=="upcoming") {
                if(remaining!=null) {
                    val timeLabel=when {
                        boardDay(m)==boardDate(0) -> language.text("اليوم")
                        boardDay(m)==boardDate(1) -> language.text("بكرة")
                        else -> SimpleDateFormat("d MMM",language.locale).format(Date(scheduled!!))
                    }
                    Text(timeLabel,color=Ninety.subtle,fontSize=12.sp,textAlign=TextAlign.Center)
                    val size=(width/(remaining.length*.63f*scale)).toInt().coerceIn(10,29)
                    ClockText(remaining,size,Ninety.ink)
                } else LText(if(scheduled!=null) "بانتظار البداية" else "الموعد غير متاح",
                    color=Ninety.subtle,fontSize=12.sp,textAlign=TextAlign.Center)
                if(scheduled!=null) Text(SimpleDateFormat("HH:mm",language.locale).format(Date(scheduled)),
                    color=Ninety.gold,fontSize=13.sp,textAlign=TextAlign.Center)
            } else {
                if(m.phase!="other") {
                    if(hidden) Text("—",color=Ninety.subtle,fontSize=20.sp)
                    else MatchScore(m,Gold,(width/(3.3f*scale)).toInt().coerceIn(16,29))
                }
                val live=verifiedLiveClock(m,now)
                if(live!=null) ClockText(live,(width/(live.length*.66f*scale)).toInt().coerceIn(10,20),Ninety.live)
                LText(matchStateLabel(m),color=if(m.phase=="live")Ninety.live else Ninety.subtle,fontSize=12.sp,
                    textAlign=TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MatchPage(m:Match, board:List<Match>, favorites:Set<String>, toggleTeam:(String)->Unit, lifecycle:Lifecycle,
    openTeam:(NativeTeamRef)->Unit, openPlayer:(NativePlayerRef)->Unit, back:()->Unit, backLabel:String, activeRoute:Boolean) {
    val language=LocalNativeLanguage.current
    val commentFeatures=commentatorAvailable(androidx.compose.ui.platform.LocalContext.current.packageName)
    var commentGoal by remember(m.id,m.code) { mutableStateOf<CommentatorGoal?>(null) }
    var revealed by rememberSaveable(m.id) { mutableStateOf(false) }
    val hidden=LocalHideResults.current && !revealed
    var tab by rememberSaveable(m.id) { mutableIntStateOf(0) }
    var homeSide by rememberSaveable(m.id) { mutableStateOf(true) }
    var pitchWanted by rememberSaveable(m.id) { mutableStateOf(true) }
    var details by remember(m.id) { mutableStateOf<MatchDetails?>(null) }
    var loading by remember(m.id) { mutableStateOf(true) }
    val scheduled=kickoff(m)?.time
    var nowMs by remember(m.id,m.date) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle,m.id,m.phase,m.date,details?.progress?.phase) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true) {
                val now=System.currentTimeMillis()
                nowMs=now
                val upcoming=m.phase=="upcoming" && details?.progress?.phase !in setOf("finished","live","other")
                if(!upcoming && m.phase=="finished") break
                delay(if(upcoming && scheduled!=null && scheduled>now) (1000-now%1000) else 15_000L)
            }
        }
    }
    LaunchedEffect(m.code,m.id,m.phase,m.score,m.sourceSlug,m.date) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            loading=details==null
            while(true) {
                val next=fetchMatchDetails(m)
                if(next!=null) details=next
                loading=false
                val current=withVerifiedProgress(m,details?.progress,System.currentTimeMillis())
                val until=scheduled?.minus(System.currentTimeMillis())
                when {
                    current.phase=="live" -> delay(45_000L)
                    current.phase=="upcoming" && until!=null && until>=-15*60_000L ->
                        delay(if(until>120_000) (until-90_000).coerceAtLeast(45_000) else 45_000L)
                    else -> break
                }
            }
        }
    }
    val headerMatch=withVerifiedProgress(m,details?.progress,nowMs)
    val matchDetails=details
    val upcomingPreview=headerMatch.phase=="upcoming"
    val homeRef=NativeTeamRef(m.home,m.homeLogo,m.code)
    val awayRef=NativeTeamRef(m.away,m.awayLogo,m.code)
    var previewRanks by remember(m.id,m.code,m.date,homeRef,awayRef) {
        mutableStateOf<Pair<NativeTeamRank?,NativeTeamRank?>>(null to null)
    }
    LaunchedEffect(activeRoute,upcomingPreview,tab,m.id,m.code,m.date,homeRef,awayRef) {
        if(activeRoute && upcomingPreview && tab==0 && m.code.matches(Regex("[a-z]{3}\\.[12]"))) {
            val doc=requestPublicSoccerJson("site.api.espn.com","/apis/v2/sports/soccer/${m.code}/standings")
            previewRanks=nativeStandingIdentity(doc,homeRef)?.rank to nativeStandingIdentity(doc,awayRef)?.rank
        }
    }
    val pinContext=androidx.compose.ui.platform.LocalContext.current
    var pinned by remember(m.id,m.code,m.date) { mutableStateOf(NativePinnedMatch.isPinned(pinContext,headerMatch)) }
    var watched by remember(m.id,m.code,m.date) { mutableStateOf(NativeMultiWatch.contains(pinContext,headerMatch)) }
    var watchLimit by remember(m.id,m.code,m.date) { mutableStateOf(false) }
    var pinNotice by remember(m.id,m.code,m.date) { mutableStateOf<String?>(null) }
    var pinStandardIcon by remember(m.id,m.code,m.date) { mutableStateOf(NativePinnedMatch.standardIcon(pinContext)) }
    var pinDiagnostic by remember(m.id,m.code,m.date) { mutableStateOf<String?>(null) }
    val pinLanguage=LocalNativeLanguage.current
    fun flipPin() {
        pinDiagnostic=null
        val success=NativePinnedMatch.toggle(pinContext,headerMatch)
        pinned=NativePinnedMatch.isPinned(pinContext,headerMatch)
        pinNotice=if(success) (if(pinned) "المباراة مثبّتة؛ البار حسب دعم الجهاز" else null)
            else "ما قدرنا نثبّت المباراة. تأكد من إذن الإشعارات."
    }
    val pinPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted && activeRoute && NativePinnedMatch.eligible(headerMatch)) flipPin()
        else if(!granted) pinNotice="ما قدرنا نثبّت المباراة. تأكد من إذن الإشعارات."
    }
    LaunchedEffect(activeRoute,nowMs) {
        if(activeRoute) {
            val wasPinned=pinned
            pinned=NativePinnedMatch.isPinned(pinContext,headerMatch)
            if(wasPinned&&!pinned)pinNotice=null
        }
    }
    LaunchedEffect(activeRoute,headerMatch,matchDetails) {
        if(activeRoute && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            pinned=NativePinnedMatch.isPinned(pinContext,headerMatch)
            if(pinned) {
                NativePinnedMatch.refresh(pinContext,headerMatch,matchDetails)
                pinned=NativePinnedMatch.isPinned(pinContext,headerMatch)
                if(!pinned) pinNotice=null
            }
        }
    }

    val selectedTeam=if(homeSide) NativeTeamRef(m.home,m.homeLogo,m.code) else NativeTeamRef(m.away,m.awayLogo,m.code)
    val lineup=if(homeSide)matchDetails?.homeXI.orEmpty() else matchDetails?.awayXI.orEmpty()
    // An archived XI must not inherit a portrait from a present-day squad.
    val fixtureAge=kickoff(m)?.let { System.currentTimeMillis()-it.time }
    val needsRoster=tab==1 && lineup.size==11 && lineup.any{(it.portrait.isBlank() || verifiedWorkerPortrait(it.portrait).isNotBlank()) && nativeOpenPortrait(it,selectedTeam)==null} &&
        fixtureAge!=null && fixtureAge in -3L*86_400_000L..14L*86_400_000L
    val squads=remember(m.id,m.code) { mutableStateMapOf<NativeTeamRef,List<NativeSquadPlayer>>() }
    LaunchedEffect(m.id,selectedTeam,needsRoster) {
        if(needsRoster && selectedTeam !in squads) squads[selectedTeam]=fetchLineupSquad(selectedTeam)
    }
    val selectedSquad=squads[selectedTeam].orEmpty()
    val identifiedLineup=remember(lineup,selectedSquad,selectedTeam) {
        lineup.map { player ->
            val verified=enrichLineupPortrait(player,selectedSquad)
            val photo=nativeOpenPortrait(verified,selectedTeam)
            if(photo!=null) verified.copy(athleteId=photo.playerId,portrait=photo.uri) else verified
        }
    }
    val openCandidates=remember(identifiedLineup) { identifiedLineup.filter { p ->
        p.athleteId.isNotBlank() && !p.portrait.startsWith("file:///android_asset/open-portraits/")
    }}
    val catalogCredits=remember(openCandidates){openCandidates.mapNotNull{p->bundledPortrait(pinContext,p)?.let{p.athleteId to it}}.toMap()}
    var openCredits by remember(m.id,selectedTeam) { mutableStateOf(emptyMap<String,NativePortraitCredit>()) }
    LaunchedEffect(m.id,selectedTeam,tab,openCandidates) {
        if(tab==1 && openCandidates.isNotEmpty())openCredits=fetchCommonsPortraits(openCandidates,pinContext)
    }
    val shownLineup=remember(identifiedLineup,openCredits,catalogCredits){identifiedLineup.map{it.withCommonsPortrait(openCredits+catalogCredits)}}
    val muted=Ninety.subtle
    val stage=matchTimelineStage(headerMatch.phase,headerMatch.status)
    val compact=stage.hasStarted
    var timelineAll by rememberSaveable(m.code,m.id) { mutableStateOf(false) }
    val catchUp=rememberNativeCatchUp(headerMatch,matchDetails,hidden,tab==0,lifecycle,active=activeRoute)
    val matchListState=androidx.compose.foundation.lazy.rememberLazyListState()
    val matchScope=rememberCoroutineScope()

    if(!hidden) commentGoal?.let { NativeCommentatorSheet(it,lifecycle) { commentGoal=null } }
    Column(Modifier.fillMaxSize()) {
    if(compact) ArchiveMatchBar(headerMatch,hidden,tab,{tab=it},back,backLabel,openTeam,nowMs)
    LazyColumn(Modifier.weight(1f),state=matchListState,contentPadding=PaddingValues(if(compact) 8.dp else 14.dp),
        verticalArrangement=Arrangement.spacedBy(if(tab==0 && !hidden && !upcomingPreview) 0.dp else 8.dp)) {
        item {
            if(!compact) TextButton(onClick=back) { LText(backLabel) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Ninety.panel,Ninety.surface)))
                .border(1.dp,Ninety.line,RoundedCornerShape(18.dp)).padding(14.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                LText(m.league,color=Ninety.competitionInk(muted),fontSize=13.sp)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    MatchHeaderTeam(m,true,favorites,openTeam,toggleTeam,Modifier.weight(1f))
                    MatchHeaderClock(headerMatch,scheduled,nowMs,hidden,Modifier.weight(1.45f))
                    MatchHeaderTeam(m,false,favorites,openTeam,toggleTeam,Modifier.weight(1f))
                }
                if(pinned || NativePinnedMatch.eligible(headerMatch,nowMs)) {
                    OutlinedButton(onClick={
                        if(!pinned && PreviewMatchNotification.needsPermission(pinContext))
                            pinPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else flipPin()
                    }) { LText(if(pinned) "إيقاف التثبيت" else "ثبّت المباراة",fontSize=12.sp) }
                    if(pinned) {
                        if(android.os.Build.VERSION.SDK_INT>=36) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf(true to "أيقونة 90+",false to "البار المباشر").forEach{(standard,label)->
                                FilterChip(selected=pinStandardIcon==standard,onClick={
                                    if(NativePinnedMatch.selectStandardIcon(pinContext,standard)){
                                        pinStandardIcon=standard
                                        pinDiagnostic=null
                                    }else pinDiagnostic=NativePinnedMatch.diagnostic(pinContext,pinLanguage)
                                },label={LText(label,fontSize=11.sp)})
                            }
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            if(android.os.Build.VERSION.SDK_INT>=36) TextButton(onClick={NativePinnedMatch.promotionSettings(pinContext)}) { LText(if(pinStandardIcon)"إعدادات الأيقونة" else "إعدادات البار المباشر",fontSize=11.sp) }
                            TextButton(onClick={pinDiagnostic=NativePinnedMatch.diagnostic(pinContext,pinLanguage)}) { LText(if(pinStandardIcon)"فحص الأيقونة" else "فحص البار المباشر",fontSize=11.sp) }
                        }
                        pinDiagnostic?.let{Text(it,color=muted,fontSize=11.sp,textAlign=TextAlign.Center)}
                    }
                    pinNotice?.let{LText(it,color=muted,fontSize=11.sp,textAlign=TextAlign.Center)}
                }
                if(watched || NativeMultiWatch.available(headerMatch) && headerMatch.phase in setOf("live","upcoming")) {
                    TextButton(onClick={
                        watchLimit=!NativeMultiWatch.toggle(pinContext,headerMatch)
                        watched=NativeMultiWatch.contains(pinContext,headerMatch)
                        if(!watchLimit)NativeScoreWidget.refreshAll(pinContext)
                    }) {
                        Text(if(pinLanguage.rtl) {if(watched)"إزالة من لوحة المتابعة" else "إضافة إلى لوحة المتابعة"}
                            else {if(watched)"Remove from watchboard" else "Add to watchboard"},fontSize=12.sp,color=Ninety.gold)
                    }
                    if(watchLimit)Text(if(pinLanguage.rtl)"لوحة المتابعة تستوعب أربع مباريات فقط." else "The watchboard holds up to four matches.",color=muted,fontSize=11.sp)
                }
            }
        }
        if(!compact) item {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf(if(upcomingPreview) "التفاصيل" else "الأحداث","التشكيلة","الإحصائيات").forEachIndexed { i,label ->
                    FilterChip(selected=tab==i,onClick={tab=i},label={LText(label,fontSize=12.sp)})
                }
            }
        }
        if(upcomingPreview && tab==0) item("verified-prematch-details") {
            NativePrematchOverview(headerMatch,matchDetails,board,hidden,previewRanks.first,previewRanks.second)
        } else if(hidden && tab!=1) item {
            Button(onClick={revealed=true}) { LText("إظهار النتيجة والأحداث") }
        } else when (tab) {
            0 -> {
                item("timeline-gap") { Spacer(Modifier.height(12.dp)) }
                if(catchUp!=null) item("match-catch-up") {
                    NativeCatchUpCard(catchUp) {
                        timelineAll=true
                        // Header and timeline gap come first, followed by the summary.
                        matchScope.launch { matchListState.animateScrollToItem(if(compact) 3 else 4) }
                    }
                }
                archiveMatchEvents(headerMatch,matchDetails,loading,timelineAll,{timelineAll=it},language,stage,
                    if(commentFeatures && stage.hasStarted) { goal:CommentatorGoal -> commentGoal=goal } else null)
            }
            1 -> {
                val players=shownLineup
                val ref=selectedTeam
                val formation=if(homeSide)matchDetails?.homeFormation.orEmpty() else matchDetails?.awayFormation.orEmpty()
                item {
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected=homeSide,onClick={homeSide=true},label={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                if(m.homeLogo.isNotBlank()) AsyncImage(m.homeLogo,null,Modifier.size(18.dp))
                                Text(language.team(m.home),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }},
                            modifier=Modifier.weight(1f))
                        FilterChip(selected=!homeSide,onClick={homeSide=false},label={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                if(m.awayLogo.isNotBlank()) AsyncImage(m.awayLogo,null,Modifier.size(18.dp))
                                Text(language.team(m.away),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }},
                            modifier=Modifier.weight(1f))
                    }
                }
                if(players.size==11) {
                    val exactRows=formationRows(players,formation)
                    val pitchRows=exactRows.ifEmpty { approximateFormationRows(players,formation) }
                    if(formation.isNotBlank()) item {
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            LText("الخطة",color=muted,fontSize=13.sp)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(formation,color=muted,fontSize=13.sp)
                            }
                        }
                    }
                    if(pitchRows.isNotEmpty()) item {
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected=pitchWanted,onClick={pitchWanted=true},label={LText("الملعب")})
                            FilterChip(selected=!pitchWanted,onClick={pitchWanted=false},label={LText("قائمة اللاعبين")})
                        }
                    }
                    if(pitchWanted && pitchRows.isNotEmpty()) item {
                        if(exactRows.isEmpty()) LText("المراكز تقريبية بحسب بيانات المصدر",color=muted,fontSize=12.sp)
                        NativePitch(pitchRows) { openPlayer(NativePlayerRef(it,ref)) }
                    } else items(players) { player ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card)
                            .clickable { openPlayer(NativePlayerRef(player,ref)) }.padding(8.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            NativeLineupAvatar(player.portrait,shirt=player.number,diameter=38.dp)
                            Text(language.player(player.name),color=Ninety.ink,fontSize=13.sp,modifier=Modifier.weight(1f))
                            Text(prettyPlayerRole(player.pos,language),color=muted,fontSize=11.sp)
                        }
                    }
                } else item { LText(if(loading) "جاري تحميل التشكيلة…" else "التشكيلة المؤكدة لسه ما متاحة.",color=muted) }
            }
            2 -> {
                val stats=matchDetails?.stats.orEmpty()
                if(stats.isEmpty()) item { LText(if(loading) "جاري تحميل الإحصائيات…" else "الإحصائيات غير متاحة من المصدر.",color=muted) }
                if(stats.isNotEmpty()) item("paired-match-stats") { NinetyMatchStats(headerMatch,stats) }
            }
        }
        if(m.provider=="sportscore") item("match-source-credit") {
            val sourceLink=androidx.compose.ui.platform.LocalUriHandler.current
            TextButton(onClick={ sourceLink.openUri("https://sportscore.com/") }) {
                Text("Powered by SportScore",color=muted,fontSize=10.sp)
            }
        }
    }
    }
}

@Composable
private fun NativePitch(rows:List<List<Player>>,onPlayer:(Player)->Unit) {
    val language=LocalNativeLanguage.current
    // The physical pitch stays oriented the same way under Arabic and English UI.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().height(maxOf(335,rows.size*81+12).dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF25504A),Color(0xFF1A3533))))) {
            Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                val w=size.width; val h=size.height
                val ink=Color(0xFFC2DBD6).copy(alpha=.52f)
                for(i in 0..7 step 2) drawRect(Color.White.copy(alpha=.035f),Offset(0f,i*h/8),Size(w,h/8))
                val stroke=1.2.dp.toPx()
                drawRect(ink,topLeft=Offset(stroke,stroke),size=Size(w-2*stroke,h-2*stroke),style=Stroke(stroke))
                drawLine(ink,Offset(stroke,h/2),Offset(w-stroke,h/2),stroke)
                drawCircle(ink,w*.15f,Offset(w/2,h/2),style=Stroke(stroke))
                drawCircle(ink,stroke*1.8f,Offset(w/2,h/2))
                for(top in listOf(0f,h*.86f)) drawRect(ink,Offset(w*.25f,top),Size(w*.5f,h*.14f),style=Stroke(stroke))
            }
            Column(Modifier.fillMaxSize().padding(vertical=6.dp,horizontal=4.dp),verticalArrangement=Arrangement.SpaceEvenly) {
                rows.asReversed().forEach { line ->
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val cellWidth=maxWidth/maxOf(line.size,3)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            line.forEach { player ->
                                key(player.athleteId.ifBlank{player.name}) {
                                    Column(Modifier.width(cellWidth).height(78.dp).clip(RoundedCornerShape(10.dp))
                                        .clickable{onPlayer(player)}.padding(horizontal=2.dp),
                                        horizontalAlignment=Alignment.CenterHorizontally,
                                        verticalArrangement=Arrangement.Center) {
                                        NativeLineupAvatar(player.portrait,shirt=player.number,diameter=if(line.size>=5) 41.dp else 47.dp)
                                        Text(language.player(player.name),color=Color.White,fontSize=10.sp,lineHeight=13.sp,
                                            textAlign=TextAlign.Center,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            modifier=Modifier.height(29.dp).padding(top=3.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(favorites:Set<String>, followedCompetitions:Set<String>, toggleTeam:(String)->Unit, language:NativeLanguage, setLanguage:(NativeLanguage)->Unit,
    appearance:NinetyAppearance,setAppearance:(NinetyAppearance)->Unit,textSize:NinetyTextSize,setTextSize:(NinetyTextSize)->Unit,initialSection:Int,matches:List<Match>,
    hideResults:Boolean, setHidden:(Boolean)->Unit, backupState:()->NativeBackup, restoreBackup:(NativeBackup,Boolean)->Unit, alertTypes:Set<String>, expandedAlerts:Boolean,
    setAlertType:(String,Boolean)->Unit,openFollowing:()->Unit) {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    var betaPrivacy by rememberSaveable { mutableStateOf(false) }
    if(betaPrivacy) AlertDialog(onDismissRequest={betaPrivacy=false}, title={
        Text(if(language.rtl) "خصوصية النسخة التجريبية" else "Beta privacy")
    }, text={
        Text(if(language.rtl)
            "النسخة دي من غير حساب أو إعلانات. متابعتك وإعداداتك بتتخزن في جوالك، وملف النسخة الاحتياطية ما بنرفعو. عند تحميل النتائج والصور، التطبيق بيتصل بمصادر كرة القدم عبر الإنترنت. الإشعارات ما بتتفعّل إلا بطلبك وعلى نسخة مربوطة بخدمة التنبيهات."
            else "This beta has no accounts or ads. Favorites and preferences stay on your phone; backup files are not uploaded. The app contacts football and image providers to load content. Push alerts require your opt-in and a build connected to the alert service.")
    }, confirmButton={TextButton(onClick={betaPrivacy=false}){LText("إغلاق")}})
    var requested by remember { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    var pushBusy by remember { mutableStateOf(false) }
    val registrationReady=remember(ctx) { nativeGoalPushReady(ctx) }
    var subscribed by remember(ctx) { mutableStateOf(NativePush.prefs(ctx).getBoolean("enabled",false)) }
    var testRequestedAt by rememberSaveable { mutableStateOf(0L) }
    var testTools by rememberSaveable { mutableStateOf(false) }
    var audioTestList by rememberSaveable { mutableStateOf(false) }
    var displayTestList by rememberSaveable { mutableStateOf(false) }
    var eventTypesOpen by rememberSaveable { mutableStateOf(false) }
    val matchPrefs=remember(ctx) { ctx.getSharedPreferences("kz",0) }
    LaunchedEffect(testRequestedAt) {
        if(testRequestedAt>0) {
            var n=0
            while(n<45 && matchPrefs.getLong("nativeGoalTestReceivedAt",0L)<testRequestedAt) {
                delay(2_000); n++
            }
            result=if(matchPrefs.getLong("nativeGoalTestReceivedAt",0L)>=testRequestedAt)
                "اتأكد استلام إشعار السيرفر على جهازك."
                else "لسه ما اتأكد وصول إشعار السيرفر. راجع إذن التنبيهات أو جرّب بعد دقيقة."
            testRequestedAt=0L
        }
    }
    val rule=nativeGoalPreferences(favorites,matches,language,hideResults,alertTypes,followedCompetitions)
    val hasSelection=hasPushFollowSelection(favorites,followedCompetitions)
    fun previewEventSound(event:NativeAlertEvent,unavailable:Boolean=false) {
        result=if(NotificationSounds.preview(ctx,event.sound)) {
            if(unavailable) "دي معاينة للصوت؛ التنبيه الحي لسه ما اتفعّل." else ""
        } else "ما قدرنا نشغّل صوت التنبيه."
    }
    fun showLocalAlert(event:NativeAlertEvent=NativeAlertEvent.GOAL) {
        result=if(NativeGoalNotification.postEventDemo(ctx,language,hideResults,event)) "التنبيه التجريبي وصل للوحة الإشعارات."
            else "ما قدرنا نعرض التنبيه. تأكد من إذن الإشعارات."
    }
    fun changePush(action:String) {
        if(!registrationReady || pushBusy) return
        pushBusy=true
        NativePush.command(ctx,action,rule) {
            response -> android.os.Handler(android.os.Looper.getMainLooper()).post {
                pushBusy=false
                subscribed=NativePush.prefs(ctx).getBoolean("enabled",false)
                result=if(!response.optBoolean("ok")) "ما اتأكد اتصال التنبيهات بالسيرفر."
                    else if(subscribed) "تنبيهات الفرق والبطولات المتابَعة شغّالة."
                    else "وقفت تنبيهات المباريات على الجهاز."
            }
        }
    }
    fun requestServerTest() {
        if(!registrationReady || !subscribed || pushBusy || testRequestedAt>0L) return
        pushBusy=true
        val started=System.currentTimeMillis()
        NativePush.command(ctx,"test",null) { response ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                pushBusy=false
                if(response.optBoolean("ok")) {
                    result="طلبنا اختبار من السيرفر؛ بننتظر وصوله لجهازك."
                    testRequestedAt=started
                } else result=if(response.optString("error")=="test_rate_limited")
                    "انتظر دقيقة قبل ما تعيد اختبار السيرفر."
                    else "ما اتأكد اتصال التنبيهات بالسيرفر."
            }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action=requested
        requested=""
        if(!granted) result="ما قدرنا نعرض التنبيه. تأكد من إذن الإشعارات."
        else if(action=="demo") showLocalAlert() else if(action.startsWith("demo:"))
            NativeAlertEvent.find(action.substringAfter(':'))?.let { showLocalAlert(it) }
        else if(action=="enable") changePush("enable")
    }
    fun requestAlert(action:String) {
        if(PreviewMatchNotification.needsPermission(ctx)) {
            requested=action
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else if(action=="demo") showLocalAlert() else if(action.startsWith("demo:"))
            NativeAlertEvent.find(action.substringAfter(':'))?.let { showLocalAlert(it) }
        else if(action=="enable") changePush("enable")
    }
    val settingsListState=androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex=initialSection)
    LaunchedEffect(initialSection){settingsListState.scrollToItem(initialSection)}
    LazyColumn(state=settingsListState,contentPadding=PaddingValues(start=16.dp,end=16.dp,top=10.dp,bottom=22.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item(key="settings-intro") {
            Column(Modifier.padding(horizontal=2.dp,vertical=3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                LText("الإعدادات",color=Ninety.ink,fontSize=23.sp,fontWeight=FontWeight.Bold)
                LText("خصّص تجربتك في 90+ SCORE",color=Ninety.subtle,fontSize=13.sp)
            }
        }
        item(key="settings-display") {
            PreferenceGroup("العرض") {
                AppearancePicker(appearance,setAppearance)
                PreferenceDivider()
                Column(Modifier.padding(horizontal=13.dp,vertical=8.dp)) {
                    LText("حجم الخط",color=Ninety.ink,fontSize=15.sp,fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        NinetyTextSize.entries.forEach { size ->
                            FilterChip(selected=textSize==size,onClick={setTextSize(size)},modifier=Modifier.weight(1f),
                                colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Ninety.selectionFill,selectedLabelColor=Ninety.selectionInk),
                                label={LText(size.label,fontSize=12.sp,maxLines=2,textAlign=TextAlign.Center)})
                        }
                    }
                }
                PreferenceDivider()
                Column(Modifier.padding(start=13.dp,end=13.dp,top=8.dp,bottom=8.dp)) { LanguagePicker(language,setLanguage) }
                PreferenceDivider()
                PreferenceRow(icon=1,title="إخفاء النتائج",hint=language.text("أظهر النتائج عند الطلب فقط")) {
                    Switch(checked=hideResults,onCheckedChange=setHidden,
                        modifier=Modifier.semantics { contentDescription=language.text("إخفاء النتائج") })
                }
            }
        }
        item(key="settings-follow") {
            PreferenceGroup("المتابعة والتنبيهات") {
                PreferenceRow(icon=2,title="فرقك المفضلة",
                    hint=if(language.rtl) "عدد الفرق المتابَعة: ${favorites.size}" else "Followed teams: ${favorites.size}",
                    onClick=openFollowing) { PreferenceIcon(9,Ninety.subtle) }
                PreferenceDivider()
                PreferenceRow(icon=1,title="إشعارات المباريات",
                    hint=language.text(when {
                        !registrationReady -> "تنبيهات المباريات الحية لسه ما اتربطت بالنسخة التجريبية."
                        subscribed && alertTypes.isEmpty() -> "اختر نوع تنبيه واحد على الأقل"
                        subscribed -> "مفعّلة للفرق والبطولات المتابَعة"
                        !hasSelection -> "تابع فريق أو بطولة أول عشان تفعّل التنبيهات."
                        else -> "متوقفة على هذا الجهاز"
                    })) {
                    Switch(checked=subscribed,enabled=registrationReady && !pushBusy && (subscribed||hasSelection),
                        modifier=Modifier.semantics { contentDescription=language.text("إشعارات المباريات") },
                        onCheckedChange={if(it) requestAlert("enable") else changePush("disable")})
                }
                PreferenceDivider()
                NativeNewsSettingsRow(hasSelection,hideResults)
                PreferenceDivider()
                PreferenceRow(icon=11,title="أنواع التنبيهات",onClick={eventTypesOpen=!eventTypesOpen}) {
                    PreferenceIcon(if(eventTypesOpen) 12 else 13,Ninety.subtle)
                }
                if(eventTypesOpen) NativeAlertEvent.settings.forEach { event ->
                    val canUse=event.deployed || expandedAlerts
                    PreferenceDivider()
                    val previewAction:(()->Unit)?=if(canUse) null else ({ previewEventSound(event,true) })
                    PreferenceRow(icon=1,title=event.ar,symbol=event.symbol,
                        hint=when {
                            !canUse -> language.text("التنبيه الحي غير مفعّل • معاينة فقط")
                            event==NativeAlertEvent.KICKOFF -> if(language.rtl) "بداية المباراة والشوط الثاني" else "Kickoff and second-half start"
                            else -> null
                        },
                        onClick=previewAction) {
                        if(canUse) Switch(checked=event.type in alertTypes,
                            modifier=Modifier.semantics { contentDescription=event.label(language) },
                            onCheckedChange={setAlertType(event.type,it)})
                        else LText("اسمع",color=Ninety.gold,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    }
                }
                PreferenceDivider()
                PreferenceRow(icon=8,title="اختبار الإشعارات",onClick={testTools=!testTools}) {
                    PreferenceIcon(if(testTools) 12 else 13,Ninety.subtle)
                }
                if(testTools) {
                    PreferenceDivider()
                    PreferenceRow(icon=1,title="جرّب إشعار هدف",hint=language.text("معاينة على جهازك"),onClick={requestAlert("demo")}) {
                        PreferenceIcon(9,Ninety.subtle)
                    }
                    PreferenceDivider()
                    PreferenceRow(icon=14,title="جرّب أشكال باقي التنبيهات",hint=language.text("معاينة على جهازك"),
                        onClick={displayTestList=!displayTestList}) {
                        PreferenceIcon(if(displayTestList) 12 else 13,Ninety.subtle)
                    }
                    if(displayTestList) NativeAlertEvent.entries.filterNot { it==NativeAlertEvent.GOAL }.forEach { event ->
                        PreferenceDivider()
                        PreferenceRow(icon=1,title=event.ar,symbol=event.symbol,onClick={requestAlert("demo:"+event.type)}) {
                            PreferenceIcon(9,Ninety.subtle)
                        }
                    }
                    PreferenceDivider()
                    PreferenceRow(icon=1,title="اسمع صوت الهدف",hint=language.text("نفس صوت تنبيه نسخة الويب"),onClick={
                        result=if(NotificationSounds.preview(ctx,"goal")) "جاري تشغيل صوت الهدف."
                            else "ما قدرنا نشغّل صوت الهدف."
                    }) { PreferenceIcon(9,Ninety.subtle) }
                    PreferenceDivider()
                    PreferenceRow(icon=7,title="أصوات الأحداث",hint=language.text("معاينة من غير إرسال إشعار"),
                        onClick={audioTestList=!audioTestList}) {
                        PreferenceIcon(if(audioTestList) 12 else 13,Ninety.subtle)
                    }
                    if(audioTestList) NativeAlertEvent.entries.filterNot { it==NativeAlertEvent.GOAL }.forEach { event ->
                        PreferenceDivider()
                        PreferenceRow(icon=1,title=event.ar,symbol=event.symbol,onClick={previewEventSound(event)}) { PreferenceIcon(9,Ninety.subtle) }
                    }
                    if(subscribed) {
                        PreferenceDivider()
                        PreferenceRow(icon=6,title="اختبر إشعار من السيرفر",enabled=!pushBusy && testRequestedAt==0L,
                            onClick={requestServerTest()}) { PreferenceIcon(9,Ninety.subtle) }
                    }
                }
                if(result.isNotBlank()) {
                    PreferenceDivider()
                    LText(result,Modifier.padding(horizontal=14.dp,vertical=11.dp),Ninety.subtle,13.sp)
                }
            }
        }
        item(key="settings-backup") { NativeBackupPanel(backupState,restoreBackup) }
        item(key="settings-about") {
            PreferenceGroup("عن التطبيق") {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    NinetyBrand()
                    LText("المؤسس والمالك: حاتم فؤاد",color=Ninety.ink,fontSize=14.sp)
                    LText("المفضّلات محفوظة على الجهاز. مزامنة الحساب غير متاحة حالياً.",color=Ninety.subtle,fontSize=12.sp)
                }
                PreferenceDivider()
                PreferenceRow(icon=6,title="سياسة الخصوصية",onClick={
                    if(ctx.packageName=="com.ninetyplusscore.beta") betaPrivacy=true else {
                    val intent=android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://fwadh486-lab.github.io/kora-.zool/privacy.html"))
                    try { ctx.startActivity(intent) } catch (_:android.content.ActivityNotFoundException) {}
                    }
                }) { PreferenceIcon(9,Ninety.subtle) }
            }
        }
    }
}

@Composable
private fun NativeBackupPanel(current:()->NativeBackup, restore:(NativeBackup,Boolean)->Unit) {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val scope=rememberCoroutineScope()
    val language=LocalNativeLanguage.current
    var pending by remember { mutableStateOf<LocalBackupImport?>(null) }
    var appearance by remember { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf("") }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) {
            val copy=current()
            scope.launch {
                val ok=withContext(Dispatchers.IO) {
                    try {
                        val data=encodeNativeBackup(copy)
                        val output=ctx.contentResolver.openOutputStream(uri,"w")
                        output?.use { it.write(data) }
                        output!=null
                    } catch(e:CancellationException) { throw e } catch(_:Exception) {false}
                }
                status=if(ok) "حُفظ ملف المفضلة والإعدادات." else "ما قدرنا نحفظ الملف."
            }
        }
    }
    val importFile=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            val parsed=withContext(Dispatchers.IO) {
                try { ctx.contentResolver.openInputStream(uri)?.use(::readLocalBackupImport) }
                catch(e:CancellationException){throw e} catch(_:Exception){null}
            }
            if(parsed==null){status="الملف ما صالح. ما اتغيّر أي شي."}
            else {appearance=false;pending=parsed}
        }
    }
    PreferenceGroup("نسخة احتياطية محلية") {
        PreferenceRow(icon=13,title="حفظ ملف",hint=language.text("احفظ مفضلتك وإعداداتك في ملف، من غير حساب."),
            onClick={export.launch("90PlusScore-settings.json")}) { PreferenceIcon(9,Ninety.subtle) }
        PreferenceDivider()
        PreferenceRow(icon=12,title="استيراد ملف",hint=language.text("ادمج مفضّلاتك بدون حذف الموجود"),
            onClick={importFile.launch(arrayOf("application/json","text/plain","application/octet-stream"))}) {
            PreferenceIcon(9,Ninety.subtle)
        }
        if(status.isNotBlank()) LText(status,Modifier.padding(13.dp),Ninety.subtle,12.sp)
    }
    (pending as? LocalBackupImport.Native)?.backup?.let { parsed ->
        AlertDialog(onDismissRequest={pending=null},title={LText("دمج المفضلة؟")},text={
            Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(if(language.rtl) "الملف فيه ${parsed.teams.size} فرق و${parsed.competitions.size} بطولات."
                    else "The file contains ${parsed.teams.size} teams and ${parsed.competitions.size} competitions.")
                LText("حتنضاف المفضلة الجديدة من غير حذف الحاجات الموجودة.")
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked=appearance,onCheckedChange={appearance=it})
                    LText("استرجع لغة التطبيق وإخفاء النتائج كمان")
                }
            }
        },confirmButton={Button(onClick={restore(parsed,appearance);pending=null;status="اتدمجت المفضلة من غير حذف الموجود."}){LText("دمج")}},
            dismissButton={TextButton(onClick={pending=null}){LText("إلغاء")}})
    }
    (pending as? LocalBackupImport.Legacy)?.let { parsed ->
        val plan=planLegacyFollowMerge(current().teams,parsed)
        AlertDialog(onDismissRequest={pending=null},title={Text(if(language.rtl) "استيراد من النسخة القديمة؟" else "Import from the old version?")},text={
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(if(language.rtl) "فرق جديدة: ${plan.teams.size} · موجودة أصلاً: ${plan.alreadyFollowed} · متخطّاة: ${plan.skippedTeams}"
                    else "New teams: ${plan.teams.size} · Already followed: ${plan.alreadyFollowed} · Teams skipped: ${plan.skippedTeams}")
                if(plan.teams.isNotEmpty()) Text(plan.teams.take(6).joinToString(if(language.rtl) "، " else ", ") + if(plan.teams.size>6) "…" else "")
                Text(if(language.rtl) "المباريات المحفوظة غير المنقولة: ${plan.skippedMatches}. الإعدادات الحالية ما بتتغيّر."
                    else "Starred matches not imported: ${plan.skippedMatches}. Current settings are unchanged.")
            }
        },confirmButton={Button(onClick={
            val snapshot=current()
            val latest=planLegacyFollowMerge(snapshot.teams,parsed)
            if(latest.teams.isNotEmpty()) restore(snapshot.copy(teams=latest.teams,competitions=emptySet()),false)
            pending=null
            status=if(language.rtl) "فرق مضافة: ${latest.teams.size} · مباريات لم تُنقل: ${latest.skippedMatches}"
                else "Teams added: ${latest.teams.size} · Starred matches not imported: ${latest.skippedMatches}"
        }){if(plan.teams.isEmpty()) Text(if(language.rtl) "تم" else "Done") else LText("دمج")}},
            dismissButton={TextButton(onClick={pending=null}){LText("إلغاء")}})
    }

}

private data class Standing(val rank:String,val name:String,val crest:String,val played:String,val diff:String,val points:String)
private data class StandingsGroup(val name:String,val rows:List<Standing>)
private fun parseStandings(data:JSONObject):List<StandingsGroup> = buildList {
    val groups=data.optJSONArray("children")
    for(i in 0 until (groups?.length() ?: 0)) {
        val group=groups?.optJSONObject(i) ?: continue
        val entries=group.optJSONObject("standings")?.optJSONArray("entries") ?: continue
        val rows=buildList {
            for(j in 0 until entries.length()) {
                val entry=entries.optJSONObject(j) ?: continue
                val team=entry.optJSONObject("team") ?: continue
                val name=team.optString("displayName")
                if(name.isBlank()) continue
                val data=entry.optJSONArray("stats")
                val stats=(0 until (data?.length() ?: 0)).mapNotNull { data?.optJSONObject(it) }
                    .associate { it.optString("name") to it.optString("displayValue") }
                add(Standing(stats["rank"]?.takeIf{it.isNotBlank()} ?: (j+1).toString(),name,
                    team.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty(),
                    stats["gamesPlayed"] ?: "—",stats["pointDifferential"] ?: "—",stats["points"] ?: "—"))
            }
        }
        if(rows.isNotEmpty()) add(StandingsGroup(group.optString("name"),rows))
    }
}

private suspend fun nativeStandings(league:String):List<StandingsGroup> = withContext(Dispatchers.IO) {
    if(league !in boardLeagues || league=="ksa.super_cup") return@withContext emptyList()
    val c=URL("https://site.api.espn.com/apis/v2/sports/soccer/$league/standings").openConnection() as HttpURLConnection
    c.connectTimeout=4500; c.readTimeout=4500
    try { c.inputStream.bufferedReader().use { parseStandings(JSONObject(it.readText())) } }
    catch(e:CancellationException) { throw e } catch(_:Exception) { emptyList() }
    finally { c.disconnect() }
}

@Composable
private fun StandingsPage(initial:String="eng.1", chooser:Boolean=true, openTeam:((NativeTeamRef)->Unit)?=null) {
    val language=LocalNativeLanguage.current
    var league by rememberSaveable(initial) { mutableStateOf(initial) }
    var results by remember { mutableStateOf<List<StandingsGroup>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(league,refresh) {
        loading=true
        results=emptyList()
        results=nativeStandings(league)
        loading=false
    }
    LazyColumn(contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        if(chooser) item {
            LText("جدول الترتيب",color=Ninety.ink,fontSize=22.sp,fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                listOf("eng.1" to "إنجليزي","esp.1" to "إسباني","ksa.1" to "سعودي","sud.1" to "سوداني").forEach {(code,label) ->
                    FilterChip(selected=league==code,onClick={league=code},label={LText(label,fontSize=11.sp)})
                }
            }
        }
        if(loading) item { Box(Modifier.fillMaxWidth().height(90.dp),contentAlignment=Alignment.Center){CircularProgressIndicator(color=Gold)} }
        if(!loading && results.isEmpty()) item {
            LText("الترتيب غير متاح من المصدر حالياً.",color=Ninety.subtle)
            TextButton(onClick={refresh++}) { LText("إعادة المحاولة") }
        }
        results.forEach { group ->
            item {
                if(results.size>1 && group.name.isNotBlank()) Text(group.name,color=Gold,fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(horizontal=7.dp,vertical=5.dp)) {
                    Text("#",color=Gold,modifier=Modifier.width(24.dp))
                    LText("الفريق",color=Gold,modifier=Modifier.weight(1f),fontSize=11.sp)
                    LText("لعب",color=Gold,modifier=Modifier.width(42.dp),textAlign=TextAlign.Center,fontSize=10.sp)
                    LText("الفارق",color=Gold,modifier=Modifier.width(43.dp),textAlign=TextAlign.Center,fontSize=10.sp)
                    LText("النقاط",color=Gold,modifier=Modifier.width(46.dp),textAlign=TextAlign.Center,fontSize=10.sp)
                }
            }
            items(group.rows) { row ->
                val frame=Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card)
                val target=if(openTeam==null) frame else frame.clickable(role=Role.Button) {
                    openTeam(NativeTeamRef(row.name,row.crest,league))
                }
                Row(target.padding(7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(row.rank,color=Gold,modifier=Modifier.width(24.dp),fontSize=12.sp)
                    Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                        AsyncImage(row.crest,null,Modifier.size(20.dp))
                        Text(language.team(row.name),color=Ninety.ink,fontSize=12.sp,maxLines=2,
                            modifier=Modifier.weight(1f).padding(start=5.dp),
                            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Text(row.played,color=Ninety.ink,modifier=Modifier.width(42.dp),textAlign=TextAlign.Center,fontSize=12.sp)
                    Text(row.diff,color=Ninety.ink,modifier=Modifier.width(43.dp),textAlign=TextAlign.Center,fontSize=12.sp)
                    Text(row.points,color=Gold,modifier=Modifier.width(46.dp),textAlign=TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=13.sp)
                }
            }
        }
    }
}

@Composable
private fun CompetitionsPage(followedCompetitions:Set<String>,toggleCompetition:(String)->Unit,openCompetition:(String)->Unit) {
    val language=LocalNativeLanguage.current
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val prefs=remember(ctx){ctx.getSharedPreferences("kz",0)}
    var pins by remember {mutableStateOf(prefs.getStringSet("nativePinnedLeagues",emptySet()).orEmpty().toSet())}
    fun pin(code:String) {
        pins=if(code in pins)pins-code else pins+code
        prefs.edit().putStringSet("nativePinnedLeagues",pins.toSet()).apply()
    }
        val names=boardLeagues.entries.sortedWith(compareBy({it.key !in pins},{it.key !in followedCompetitions},{language.text(it.value)}))
        LazyColumn(contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            item { LText("البطولات",color=Ninety.ink,fontSize=22.sp,fontWeight=FontWeight.Bold) }
            items(names,key={it.key}){(key,name) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card)
                    .clickable(role=Role.Button){openCompetition(key)}.padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical=5.dp)) {
                        LText(name,color=Ninety.competitionInk(Ninety.ink),fontWeight=FontWeight.Bold,fontSize=14.sp)
                        if(key in followedCompetitions) LText("متابَعة",color=Ninety.gold,fontSize=11.sp)
                    }
                    TextButton(onClick={pin(key)},contentPadding=PaddingValues(horizontal=6.dp)) {
                        LText(if(key in pins) "إلغاء التثبيت" else "تثبيت",fontSize=11.sp)
                    }
                    val following=key in followedCompetitions
                    if(following) OutlinedButton(onClick={toggleCompetition(key)},contentPadding=PaddingValues(horizontal=9.dp)) {
                        LText("متابَع",fontSize=11.sp)
                    } else Button(onClick={toggleCompetition(key)},contentPadding=PaddingValues(horizontal=9.dp)) {
                        LText("تابع",fontSize=11.sp)
                    }
                }
            }
        }
}

@Composable
private fun CompetitionHub(code:String,matches:List<Match>,followedCompetitions:Set<String>,toggleCompetition:(String)->Unit,
    open:(Match)->Unit,openTeam:(NativeTeamRef)->Unit,topInset:Boolean,goBack:()->Unit,openAlertSettings:()->Unit) {
    var pane by rememberSaveable(code){mutableStateOf("matches")}
    val competitionMatches=remember(matches,code){matches.filter{it.code==code}}
    Column(Modifier.fillMaxSize()) {
        Surface(color=Ninety.appBar) {
            val header=if(topInset) Modifier.fillMaxWidth().statusBarsPadding() else Modifier.fillMaxWidth()
            Column(header.padding(horizontal=14.dp,vertical=6.dp),
                verticalArrangement=Arrangement.spacedBy(5.dp)) {
                TextButton(onClick=goBack,contentPadding=PaddingValues(horizontal=5.dp)) {
                    LText("رجوع",fontSize=12.sp)
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(5)}
                    LText(boardLeagues[code] ?: "البطولات",Modifier.weight(1f),Ninety.competitionInk(Ninety.ink),21.sp,FontWeight.Black)
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(code in followedCompetitions) OutlinedButton(onClick={toggleCompetition(code)}) { LText("إلغاء المتابعة",fontSize=12.sp) }
                    else Button(onClick={toggleCompetition(code)}) { LText("تابع البطولة",fontSize=12.sp) }
                    if(code in nativeCompetitionPushCodes) TextButton(onClick=openAlertSettings) {
                        LText("إعدادات التنبيهات",fontSize=11.sp)
                    }
                }
                if(code !in nativeCompetitionPushCodes) LText("المباريات تظهر في متابعتك؛ التنبيهات غير متاحة للبطولة دي.",
                    color=Ninety.subtle,fontSize=11.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("matches" to "المباريات","standings" to "الترتيب","teams" to "الفرق").filterNot{code=="ksa.super_cup" && it.first=="standings"}.forEach { (key,label) ->
                        FilterChip(selected=pane==key,onClick={pane=key},label={LText(label,fontSize=12.sp)})
                    }
                }
            }
        }
        when(pane) {
            "standings" -> Box(Modifier.weight(1f)){StandingsPage(initial=code,chooser=false,openTeam=openTeam)}
            "teams" -> Box(Modifier.weight(1f)){CompetitionTeamsPane(code,competitionMatches,openTeam)}
            else -> {
                val buckets=remember(competitionMatches) {
                    val grouped=competitionMatches.groupBy{it.phase}
                    listOf("live" to grouped["live"].orEmpty(),"upcoming" to grouped["upcoming"].orEmpty(),
                        "finished" to grouped["finished"].orEmpty().asReversed())
                }
                LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    if(buckets.all{it.second.isEmpty()}) item {
                        LText("ما في مباريات مطابقة من المصادر المتاحة",color=Ninety.subtle)
                    }
                    buckets.forEach{(type,rows) ->
                        if(rows.isNotEmpty()) {
                            item{LText(when(type){"live"->"شغّالة الآن";"upcoming"->"المباريات القادمة";else->"جميع النتائج"},
                                color=Gold,fontWeight=FontWeight.Bold)}
                            items(rows,key={it.code+":"+it.id}) { m -> MatchCard(m){open(m)} }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompetitionTeamsPane(code:String,fixtures:List<Match>,openTeam:(NativeTeamRef)->Unit) {
    val language=LocalNativeLanguage.current
    var official by remember(code){mutableStateOf<List<NativeTeamRef>?>(null)}
    var retry by remember{mutableIntStateOf(0)}
    LaunchedEffect(code,retry) {
        official=null
        official=nativeStandings(code).flatMap { group ->
            group.rows.map{NativeTeamRef(it.name,it.crest,code)}
        }
    }
    val teams=remember(official,code,fixtures,language){
        competitionHubTeams(code,official.orEmpty(),fixtures).sortedBy{language.team(it.name)}
    }
    LazyColumn(contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        if(official==null && teams.isEmpty()) item {
            Box(Modifier.fillMaxWidth().height(85.dp),contentAlignment=Alignment.Center){CircularProgressIndicator(color=Gold)}
        }
        if(official!=null && teams.isEmpty()) item {
            LText("الفرق غير متاحة من المصدر حالياً.",color=Ninety.subtle)
            TextButton(onClick={retry++}){LText("إعادة المحاولة")}
        }
        if(teams.isNotEmpty() && official.orEmpty().isEmpty()) item {
            LText("الفرق الظاهرة في المباريات المتاحة",color=Ninety.subtle,fontSize=12.sp)
        }
        items(teams,key={it.name}) { team ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card)
                .clickable(role=Role.Button){openTeam(team)}.padding(10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                AsyncImage(team.crest,null,Modifier.size(29.dp))
                Text(language.team(team.name),color=Ninety.ink,modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold)
                CompositionLocalProviderColor(Ninety.gold){NinetyNavIcon(9)}
            }
        }
    }
}

private fun matchStateLabel(m: Match): String =
    when(m.phase) {
        "live" -> clockPauseLabel(m.status) ?: "مباشر"
        "finished" -> "انتهت"
        "cached" -> "آخر بيانات محفوظة"
        "other" -> clockPauseLabel(m.status) ?: "بانتظار البداية"
        else -> "لم تبدأ"
    }

@Composable
private fun AppearancePicker(current:NinetyAppearance,onSelect:(NinetyAppearance)->Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=8.dp)) {
        LText("مظهر التطبيق",color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            NinetyAppearance.entries.forEach { option ->
                FilterChip(selected=option==current,onClick={onSelect(option)},modifier=Modifier.weight(1f),
                    colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Ninety.goldBg,
                        selectedLabelColor=Ninety.gold,labelColor=Ninety.ink),
                    label={LText(option.label,fontSize=12.sp,textAlign=TextAlign.Center)})
            }
        }
    }
}

@Composable
private fun LanguagePicker(language:NativeLanguage, choose:(NativeLanguage)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
        LText("لغة التطبيق",color=Ninety.ink,fontSize=14.sp,fontWeight=FontWeight.Bold)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=language==NativeLanguage.AR,onClick={choose(NativeLanguage.AR)},label={Text("العربية")})
            FilterChip(selected=language==NativeLanguage.EN,onClick={choose(NativeLanguage.EN)},label={Text("English")})
        }
    }
}
