package com.korazol.app

import java.net.HttpURLConnection
import java.net.URI
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class CoachDirectoryEntry(val english:String,val arabic:String,val appointment:String,val source:String)

internal const val PREMIER_COACH_DIRECTORY="https://www.premierleague.com/en/news/4325264/list-of-202627-premier-league-club-managers"
private const val SAUDI_CLUBS="https://www.spl.com.sa/en/teams/"
private val tr=Regex("<tr\\b[^>]*>(.*?)</tr>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL))
private val cell=Regex("<(th|td)\\b[^>]*>(.*?)</\\1>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL))
private val personPattern=Regex("[\\p{L}][\\p{L}\\p{M} .'’\\-]{2,78}")
private fun shortHtmlText(s:String)=s.replace(Regex("<[^<>]*>"),"")
    .replace("&amp;","&").replace("&nbsp;"," ").replace("&#39;","'").replace("&#x27;","'")
    .replace("&rsquo;","’").replace(Regex("\\s+")," ").trim()
private fun key(s:String)=playerNameKey(s)

private val englishAliases=mapOf(
    "arsenal" to listOf("Arsenal","أرسنال","ارسنال"),
    "astonvilla" to listOf("Aston Villa","أستون فيلا","استون فيلا"),
    "bournemouth" to listOf("Bournemouth","AFC Bournemouth","بورنموث"),
    "brentford" to listOf("Brentford","برينتفورد","برنتفورد"),
    "brighton" to listOf("Brighton","Brighton & Hove Albion","Brighton and Hove Albion","برايتون"),
    "chelsea" to listOf("Chelsea","تشيلسي"),
    "coventry" to listOf("Coventry","Coventry City","كوفنتري سيتي","كوفنتري"),
    "crystalpalace" to listOf("Crystal Palace","كريستال بالاس"),
    "everton" to listOf("Everton","إيفرتون","ايفرتون"),
    "fulham" to listOf("Fulham","فولهام"),
    "hull" to listOf("Hull","Hull City","هال سيتي"),
    "ipswich" to listOf("Ipswich","Ipswich Town","إيبسويتش تاون","إبسويتش تاون"),
    "leeds" to listOf("Leeds","Leeds United","ليدز يونايتد","ليدز"),
    "liverpool" to listOf("Liverpool","ليفربول"),
    "mancity" to listOf("Man City","Manchester City","مانشستر سيتي"),
    "manutd" to listOf("Man Utd","Man United","Manchester United","مانشستر يونايتد"),
    "newcastle" to listOf("Newcastle","Newcastle United","نيوكاسل","نيوكاسل يونايتد"),
    "nottmforest" to listOf("Nott'm Forest","Nottingham Forest","نوتنغهام فورست","نوتنجهام فورست"),
    "sunderland" to listOf("Sunderland","سندرلاند"),
    "spurs" to listOf("Spurs","Tottenham","Tottenham Hotspur","توتنهام هوتسبير","توتنهام")
).flatMap{(k,v)->v.map{key(it) to k}}.toMap()

private val saudiTeams=mapOf(
    "al-nassr" to listOf("Al Nassr","Al Nassr FC","Al Nasr Riyadh","النصر","النصر السعودي"),
    "al-hilal" to listOf("Al Hilal","Al Hilal SFC","Al Hilal Saudi","الهلال","الهلال السعودي"),
    "al-ittihad" to listOf("Al Ittihad","Al Ittihad Club","Al Ittihad Saudi","الاتحاد","الاتحاد السعودي"),
    "al-ahli" to listOf("Al Ahli","Al Ahli Saudi","Al Ahli Jeddah","الأهلي السعودي","اهلي جدة"),
    "al-qadsiah" to listOf("Al Qadsiah","Al Qadisiya Saudi","القادسية","القادسية السعودي"),
    "al-ettifaq" to listOf("Al Ettifaq","Al Ittifaq","الاتفاق"),
    "al-shabab" to listOf("Al Shabab","الشباب","الشباب السعودي"),
    "al-taawoun" to listOf("Al Taawoun","التعاون"),
    "al-fateh" to listOf("Al Fateh","الفتح"),
    "al-fayha" to listOf("Al Fayha","الفيحاء"),
    "al-khaleej" to listOf("Al Khaleej","الخليج"),
    "al-riyadh" to listOf("Al Riyadh","الرياض"),
    "al-hazem" to listOf("Al Hazem","الحزم"),
    "al-faisaly" to listOf("Al Faisaly","الفيصلي"),
    "al-kholood" to listOf("Al Kholood","الخلود"),
    "neom" to listOf("NEOM","NEOM SC","نيوم"),
    "abha" to listOf("Abha","Abha Club","أبها","ابها"),
    "diriyah" to listOf("Diriyah","Diriyah Club","Al Diriyah","الدرعية")
).flatMap { (k,v)->v.map{key(it) to k} }.toMap()

private val translatedCoachNames=mapOf(
    "mikelarteta" to "ميكيل أرتيتا","unaiemery" to "أوناي إيمري","marcorose" to "ماركو روزه",
    "keithandrews" to "كيث أندروز","fabianhurzeler" to "فابيان هورتسلر","xabialonso" to "تشابي ألونسو",
    "franklampard" to "فرانك لامبارد","pierresage" to "بيير ساج","davidmoyes" to "ديفيد مويس",
    "alvaroarbeloa" to "ألفارو أربيلوا","sergejjakirovic" to "سيرغي ياكيروفيتش","garyoneil" to "غاري أونيل",
    "danielfarke" to "دانييل فاركه","andoniiraola" to "أندوني إيراولا","enzomaresca" to "إنزو ماريسكا",
    "michaelcarrick" to "مايكل كاريك","matthiasjaissle" to "ماتياس يايسله","oliverglasner" to "أوليفر غلاسنر",
    "regislebris" to "ريجيس لو بري","robertodezerbi" to "روبرتو دي زيربي",
    "simoneinzaghi" to "سيموني إنزاغي","angepostecoglou" to "أنجي بوستيكوغلو",
    "angelospostecoglou" to "أنجي بوستيكوغلو","brendanrodgers" to "بريندان رودجرز",
    "christophegaltier" to "كريستوف غالتييه","marinopusic" to "مارينو بوسيتش","brunolage" to "برونو لاج"
)
private fun transliteratedCoach(name:String)=translatedCoachNames[key(name)] ?: name

internal fun premierCoachClub(team:NativeTeamRef):String? {
    if(team.league !in setOf("eng.1","uefa.champions","uefa.europa","uefa.europa.conf","eng.fa"))return null
    return englishAliases[key(team.name)] ?: englishAliases[key(arTeam(team.name))]
}
internal fun saudiCoachClub(team:NativeTeamRef):String? {
    if(team.league !in setOf("ksa.1","afc.champions"))return null
    if(team.league=="ksa.1" && key(team.name) in setOf("alahli","الاهلي")) return "al-ahli"
    return saudiTeams[key(team.name)] ?: saudiTeams[key(arTeam(team.name))]
}

internal fun parsePremierCoaches(html:String,now:Long):Map<String,CoachDirectoryEntry> {
    if(html.length>1_200_000 || !html.contains("Manager / Head Coach",true))return emptyMap()
    val formatter=SimpleDateFormat("d MMM yyyy",Locale.UK).apply {
        isLenient=false; timeZone=TimeZone.getTimeZone("UTC")
    }
    val candidates=tr.findAll(html).take(150).mapNotNull { row->
        val cols=cell.findAll(row.groupValues[1]).map{shortHtmlText(it.groupValues[2])}.toList()
        if(cols.size!=3)return@mapNotNull null
        val name=cols[0].takeIf(personPattern::matches) ?: return@mapNotNull null
        val club=englishAliases[key(cols[1])] ?:return@mapNotNull null
        val pos=ParsePosition(0)
        val date=formatter.parse(cols[2],pos)?.takeIf{it.time<=now && pos.index==cols[2].length}
            ?: return@mapNotNull null
        club to CoachDirectoryEntry(name,transliteratedCoach(name),utcFeedDay(date.time),PREMIER_COACH_DIRECTORY)
    }.toList()
    return candidates.groupBy{it.first}.mapNotNull { (club,group)->group.map{it.second}.distinct()
        .singleOrNull()?.let{club to it} }.toMap()
}

internal fun parseSaudiCoach(html:String,slug:String):CoachDirectoryEntry? {
    if(html.length>1_900_000 || slug !in saudiTeams.values)return null
    // Bind the coach field to a matching club page title, never an editorial headline.
    val title=Regex("<title[^>]*>(.*?)</title>",RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.let(::shortHtmlText)
        ?.substringBefore('|')?.trim() ?:return null
    if(saudiTeams[key(title)]!=slug && !(slug=="al-ahli" && key(title)=="alahli"))return null
    val label=Regex(">\\s*Coach\\s*</span>\\s*<span(?:\\s+[^<>]*)?>\\s*([^<>]+?)\\s*</span>",RegexOption.IGNORE_CASE)
    val name=label.findAll(html).map{shortHtmlText(it.groupValues[1])}.filter(personPattern::matches).distinct().singleOrNull()
        ?:return null
    return CoachDirectoryEntry(name,transliteratedCoach(name),"",SAUDI_CLUBS+slug)
}

private data class CoachHtmlCache(val text:String,val expires:Long)
private val coachLock=Mutex()
private val coachCaches=mutableMapOf<String,CoachHtmlCache>()
private suspend fun publicCoachPage(url:String,ceiling:Int):String? {
    val now=System.currentTimeMillis()
    val cached=coachLock.withLock{coachCaches[url]?.takeIf{it.expires>now}?.text}
    if(cached!=null)return cached
    val page=withContext(Dispatchers.IO) {
        val c=try{URI(url).toURL().openConnection() as HttpURLConnection}catch(_:Exception){return@withContext null}
        try {
            c.instanceFollowRedirects=false;c.connectTimeout=5000;c.readTimeout=6500
            c.setRequestProperty("Accept","text/html")
            if(c.responseCode!=200)return@withContext null
            c.inputStream.bufferedReader(Charsets.UTF_8).use{r->
                val chars=CharArray(8192);val data=StringBuilder()
                while(true){val n=r.read(chars);if(n<0)break;if(data.length+n>ceiling)return@withContext null;data.append(chars,0,n)}
                data.toString()
            }
        } catch(e:CancellationException){throw e} catch(_:Exception){null} finally{c.disconnect()}
    }
    if(page!=null)coachLock.withLock{
        if(coachCaches.size>=24)coachCaches.clear()
        coachCaches[url]=CoachHtmlCache(page,now+30*60*1000L)
    }
    return page
}

internal suspend fun fetchCoachDirectoryEntry(team:NativeTeamRef):CoachDirectoryEntry? {
    premierCoachClub(team)?.let { k ->
        return publicCoachPage(PREMIER_COACH_DIRECTORY,1_200_000)?.let{parsePremierCoaches(it,System.currentTimeMillis())[k]}
    }
    saudiCoachClub(team)?.let { slug ->
        return publicCoachPage(SAUDI_CLUBS+slug,1_900_000)?.let{parseSaudiCoach(it,slug)}
    }
    return null
}
