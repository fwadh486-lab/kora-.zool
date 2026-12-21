package com.korazol.app

import org.xml.sax.InputSource
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

internal data class NativeNewsArticle(
    val title: String,
    val url: String,
    val summary: String,
    val published: Long
)

internal const val NEWS_FRESH_MS = 24L * 60 * 60 * 1000
internal const val NEWS_SPACING_MS = 8L * 60 * 60 * 1000
private const val MAX_FEED_ITEMS = 60
private val articleToken = Regex("[^\\p{L}\\p{Nd}]+")
private val diacritics = Regex("[\\p{Mn}\\p{Me}\\p{Cf}ـ]")
private val newsMarkup = Regex("<[^>]{1,400}>")
private val newsWhitespace = Regex("[\\p{Z}\\p{Cc}\\p{Cf}]+")
private val bareAmbiguousClubs = setOf(
    "الهلال","النصر","الاتحاد","الاهلي","الشباب","الاتفاق","الرياض","الوحده","العين","النجمه","الموج","الروضه",
    "الفتح","الخليج","الرائد","القادسيه","النهضه","النادي","المنتخب","السعوديه","السودان",
    "مصر","برشلونة ب","united","city","sporting","national","inter","villa","riyadh","qatar","saudi arabia","sudan"
)
private val knownUniqueWords = setOf(
    "arsenal","barcelona","chelsea","liverpool","everton","bournemouth","brighton","brentford",
    "sunderland","tottenham","valencia","villarreal","sevilla","juventus","atalanta","fiorentina",
    "napoli","monaco","marseille","dortmund","leverkusen","celtic","benfica","galatasaray",
    "برشلونه","ليفربول","تشيلسي","ارسنال","ايفرتون","برايتون","برينتفورد","بورنموث",
    "نيوكاسل","توتنهام","اتلتيكو","فالنسيا","اشبيليه","فياريال","يوفنتوس","نابولي","اتالانتا",
    "فيورنتينا","دورتموند","ليفركوزن","مارسيليا","بنفيكا","جلطه سراي","الزمالك"
)
private val extraTeamNames = mapOf(
    "الهلال السوداني" to setOf("هلال أم درمان","Al Hilal Omdurman"),
    "المريخ" to setOf("المريخ السوداني","Al Merrikh"),
    "الهلال السعودي" to setOf("الهلال السعودي","Al Hilal Saudi","Al Hilal SFC"),
    "النصر" to setOf("النصر السعودي","Al Nassr","Al Nassr FC"),
    "الاتحاد" to setOf("الاتحاد السعودي","اتحاد جدة","Al Ittihad Saudi"),
    "الأهلي" to emptySet(), // Never assume Cairo or Jeddah from a bare "Al Ahli".
    "الأهلي المصري" to setOf("الأهلي المصري","Al Ahly","Al Ahly SC"),
    "الأهلي السعودي" to setOf("الأهلي السعودي","أهلي جدة","Al Ahli Saudi"),
    "مانشستر يونايتد" to setOf("Manchester United"),
    "مانشستر سيتي" to setOf("Manchester City"),
    "ريال مدريد" to setOf("Real Madrid"),
    "بايرن ميونخ" to setOf("Bayern Munich"),
    "إنتر ميلان" to setOf("Inter Milan"),
    "ميلان" to setOf("AC Milan","إيه سي ميلان"),
    "باريس سان جيرمان" to setOf("Paris Saint-Germain","PSG")
)
private val competitionNewsPhrases = mapOf(
    "eng.1" to setOf("الدوري الإنجليزي الممتاز","الدوري الإنجليزي","البريميرليغ","البريميرليج","English Premier League"),
    "eng.2" to setOf("التشامبيونشيب","EFL Championship","English Championship"),
    "esp.1" to setOf("الدوري الإسباني","الليغا","La Liga","Spanish league"),
    "ksa.1" to setOf("الدوري السعودي","دوري روشن","Roshn Saudi League","Saudi Pro League"),
    "ksa.super_cup" to setOf("كأس السوبر السعودي","Saudi Super Cup"),
    "sud.1" to setOf("الدوري السوداني","الدوري السوداني الممتاز","Sudan Premier League"),
    "uefa.champions" to setOf("دوري أبطال أوروبا","UEFA Champions League"),
    "afc.champions" to setOf("دوري أبطال آسيا","AFC Champions League","AFC Champions League Elite"),
    "caf.champions" to setOf("دوري أبطال أفريقيا","دوري أبطال إفريقيا","CAF Champions League"),
    "uefa.europa" to setOf("الدوري الأوروبي","UEFA Europa League","Europa League"),
    "uefa.europa.conf" to setOf("دوري المؤتمر الأوروبي","UEFA Conference League","Europa Conference League"),
    "ita.1" to setOf("الدوري الإيطالي","سيري آ","Italian Serie A","Serie A"),
    "ger.1" to setOf("الدوري الألماني","البوندسليغا","German Bundesliga","Bundesliga"),
    "fra.1" to setOf("الدوري الفرنسي","French Ligue 1","Ligue 1"),
    "eng.fa" to setOf("كأس الاتحاد الإنجليزي","FA Cup"),
    "esp.copa_del_rey" to setOf("كأس ملك إسبانيا","Copa del Rey"),
    "fifa.world" to setOf("كأس العالم لكرة القدم","FIFA World Cup"),
    "caf.nations" to setOf("كأس أمم أفريقيا","كأس أمم إفريقيا","AFCON","Africa Cup of Nations"),
    "ned.1" to setOf("الدوري الهولندي","Eredivisie"),
    "por.1" to setOf("الدوري البرتغالي","Primeira Liga"),
    "bra.1" to setOf("الدوري البرازيلي","Brasileirão","Brazilian Serie A"),
    "usa.1" to setOf("الدوري الأمريكي لكرة القدم","Major League Soccer","MLS"),
    "qat.1" to setOf("الدوري القطري","دوري نجوم قطر","Qatar Stars League"),
    "rwa.1" to setOf("الدوري الرواندي","Rwanda Premier League")
)
private val broadCompetitions = setOf("fifa.friendly")
private fun newsPhrase(value: String): String = diacritics.replace(
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).lowercase(Locale.ROOT),""
).replace('ى','ي').replace('ة','ه').replace('ؤ','و').replace('ئ','ي')
    .replace(articleToken," ").trim()

internal fun newsFollowPhrases(teams: Set<String>, competitions: Set<String>): Set<String> = buildSet {
    for (team in teams.take(60)) {
        val entered = newsPhrase(team)
        val canonical = newsPhrase(arTeam(team))
        val equivalentNames = setOf(entered,canonical)
        val aliases = extraTeamNames.entries.filter { newsPhrase(it.key) in equivalentNames }.flatMap { it.value } +
            nativeFollowTeamKeys(team).filter { newsPhrase(it) in equivalentNames } + team
        // Prefer explicit club aliases from the user's selection. One-word names must be unambiguous;
        // never broaden e.g. "Al Hilal Omdurman" to a generic "Al Hilal".
        for (candidate in aliases) {
            val key = newsPhrase(candidate)
            if (key in knownUniqueWords && key !in bareAmbiguousClubs) add(key)
            else if (' ' in key && key.length >= 7 && key !in bareAmbiguousClubs &&
                key !in setOf("al hilal","al ahli","al ittihad","al shabab")) add(key)
        }
    }
    for (code in competitions) {
        if (code in broadCompetitions) continue
        val names = competitionNewsPhrases[code] ?: listOfNotNull(boardLeagues[code]).toSet()
        names.map(::newsPhrase).filter { it.length >= 4 }.forEach(::add)
    }
}

internal fun freshestFollowedNews(
    articles: List<NativeNewsArticle>,
    keywords: Set<String>,
    seen: Set<String>,
    enabledSince: Long,
    now: Long,
    noSpoilers: Boolean
): NativeNewsArticle? {
    if (noSpoilers || keywords.isEmpty() || enabledSince <= 0L) return null
    return articles.asSequence().take(MAX_FEED_ITEMS)
        .filter { it.published in maxOf(enabledSince, now - NEWS_FRESH_MS)..now && it.url !in seen }
        .filter { entry ->
            val title = " " + newsPhrase(entry.title) + " "
            keywords.any { phrase -> (" " + phrase + " ") in title }
        }.maxByOrNull { it.published }
}

private fun cleanNews(value: String, max: Int): String = value
    .replace(newsMarkup," ")
    .replace("&nbsp;"," ",ignoreCase=true).replace("&amp;","&",ignoreCase=true)
    .replace(newsWhitespace," ").trim().take(max)

internal fun canonicalNativeNewsArticleUrl(value:String, source:FootballNewsSource):String? {
    val clean=source.articleUrl(value)?.substringBefore('?')?.substringBefore('#') ?: return null
    val url=runCatching { java.net.URI(clean) }.getOrNull() ?: return null
    val path=url.path ?: return null
    if(clean.length>400 || path.any{it.code==92 || it.isISOControl()} ||
        path.split('/').any{it==".." || it=="."} || url.rawPath.contains(Regex("%(?:2f|5c)",RegexOption.IGNORE_CASE))) return null
    return clean
}

private fun rssNewsDate(value: String): Long? {
    for (pattern in listOf("EEE, dd MMM yyyy HH:mm:ss Z","dd MMM yyyy HH:mm:ss Z","EEE, dd MMM yyyy HH:mm:ss z")) {
        val formatter = SimpleDateFormat(pattern,Locale.US).also { it.isLenient=false }
        val pos = ParsePosition(0)
        val date = formatter.parse(value,pos)
        if (date!=null && pos.index==value.length) return date.time
    }
    return null
}

internal fun parseNativeNewsAlerts(xml: String, source: FootballNewsSource): List<NativeNewsArticle> {
    val reader=mediaXmlReader(xml)
    val entries=linkedMapOf<String,NativeNewsArticle>()
    reader.contentHandler=object: DefaultHandler() {
        var depth=0
        var item=0
        var root=false
        var field=""
        var title=""
        var url=""
        var description=""
        var date=""
        val value=StringBuilder()
        override fun startElement(uri:String?,localName:String?,qName:String?,attributes:Attributes?) {
            depth++
            if(depth==1) root=qName=="rss"
            if(root && depth==3 && qName=="item") {
                item=depth; title="";url="";description="";date=""
            } else if (item>0 && depth==item+1 && qName in setOf("title","link","description","pubDate")) {
                field=qName.orEmpty()
                value.setLength(0)
            }
        }
        override fun characters(ch:CharArray,start:Int,length:Int) {
            if(field.isNotEmpty() && value.length+length<=4096) value.append(ch,start,length)
        }
        override fun endElement(uri:String?,localName:String?,qName:String?) {
            if (item>0 && depth==item+1 && field==qName) {
                when(field) {
                    "title" -> title=cleanNews(value.toString(),180)
                    "link" -> url=value.toString().trim()
                    "description" -> description=cleanNews(value.toString(),210)
                    "pubDate" -> date=value.toString().trim()
                }
                field=""
            } else if (depth==item && qName=="item") {
                val verified=canonicalNativeNewsArticleUrl(url,source)
                val time=rssNewsDate(date)
                if(verified!=null && verified.length<=400 && time!=null && title.isNotEmpty() && entries.size<MAX_FEED_ITEMS) {
                    if(verified !in entries) entries[verified]=NativeNewsArticle(title,verified,description,time)
                }
                item=0
            }
            depth--
        }
        override fun endDocument() {
            if(!root) throw SAXException("Not an RSS feed")
        }
    }
    reader.parse(InputSource(StringReader(xml)))
    return entries.values.toList()
}
