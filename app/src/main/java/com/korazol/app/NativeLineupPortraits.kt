package com.korazol.app

import java.net.URI
import java.text.Normalizer
import java.util.Locale

// Keep provider keys and original names unchanged; Arabic is presentation only.
private val establishedPlayerNames = mapOf(
    "erling haaland" to "إيرلينغ هالاند", "erling braut haaland" to "إيرلينغ هالاند",
    "jeremy doku" to "جيريمي دوكو", "rayan cherki" to "ريان شرقي",
    "iliman ndiaye" to "إليمان نداي", "elliot anderson" to "إليوت أندرسون",
    "enzo fernandez" to "إنزو فرنانديز", "josko gvardiol" to "يوشكو غفارديول",
    "marc guehi" to "مارك غيهي", "ruben dias" to "روبن دياز",
    "abdukodir khusanov" to "عبد القادر خوسانوف", "gianluigi donnarumma" to "جيانلويجي دوناروما",
    "mohamed salah" to "محمد صلاح", "mohamed salah hamed mahrous ghaly" to "محمد صلاح",
    "cristiano ronaldo" to "كريستيانو رونالدو", "lionel messi" to "ليونيل ميسي",
    "kylian mbappe" to "كيليان مبابي", "vinicius junior" to "فينيسيوس جونيور", "vinicius jr" to "فينيسيوس جونيور",
    "jude bellingham" to "جود بيلينغهام", "federico valverde" to "فيديريكو فالفيردي",
    "thibaut courtois" to "تيبو كورتوا", "antonio rudiger" to "أنطونيو روديغر",
    "aurelien tchouameni" to "أوريلين تشواميني", "eduardo camavinga" to "إدواردو كامافينغا",
    "arda guler" to "أردا غولر", "rodrygo" to "رودريغو", "brahim diaz" to "إبراهيم دياز",
    "lamine yamal" to "لامين يامال", "robert lewandowski" to "روبرت ليفاندوفسكي",
    "raphinha" to "رافينيا", "pedri" to "بيدري", "gavi" to "غافي", "frenkie de jong" to "فرينكي دي يونغ",
    "igor thiago" to "إيغور تياغو", "jaidon anthony" to "جايدون أنتوني",
    "mikkel damsgaard" to "ميكيل دامسغارد", "vitaly janelt" to "فيتالي يانلت",
    "mamadou sangare" to "مامادو سانغاري", "keane lewis potter" to "كين لويس بوتر",
    "sepp van den berg" to "سيب فان دن بيرغ", "michael kayode" to "مايكل كايودي",
    "kristoffer ajer" to "كريستوفر آير", "caoimhin kelleher" to "كيفين كيليهر",
    "lukas hornicek" to "لوكاش هورنيتشيك", "dan burn" to "دان بيرن",
    "malick thiaw" to "مالك ثياو", "lewis hall" to "لويس هال",
    "lewis miley" to "لويس مايلي", "joelinton" to "جويلينتون",
    "jacob ramsey" to "جاكوب رامزي", "matias fernandez pardo" to "ماتياس فرنانديز باردو",
    "harvey barnes" to "هارفي بارنز", "jacob murphy" to "جاكوب ميرفي",
    "dango ouattara" to "دانغو واتارا", "denzel dumfries" to "دينزل دومفريس",
    "phil foden" to "فيل فودين", "bernardo silva" to "برناردو سيلفا", "john stones" to "جون ستونز",
    "nathan ake" to "ناثان آكي", "mateo kovacic" to "ماتيو كوفاتشيتش", "rodri" to "رودري",
    "savinho" to "سافينيو", "omar marmoush" to "عمر مرموش", "nico gonzalez" to "نيكو غونزاليس",
    "bukayo saka" to "بوكايو ساكا", "declan rice" to "ديكلان رايس", "martin odegaard" to "مارتن أوديغارد",
    "bruno fernandes" to "برونو فرنانديز", "pedro neto" to "بيدرو نيتو",
    "sadio mane" to "ساديو ماني", "yassine bounou" to "ياسين بونو",
    "salem al dawsari" to "سالم الدوسري", "salem al dawsari al dawsari" to "سالم الدوسري",
    "ali al bulayhi" to "علي البليهي", "ali albulayhi" to "علي البليهي"
)
private val arabicPlayerTokens = mapOf(
    "mohamed" to "محمد","mohammed" to "محمد","muhammad" to "محمد","ahmed" to "أحمد",
    "ahmad" to "أحمد","abdallah" to "عبد الله","abdullah" to "عبد الله","abdel" to "عبد",
    "abdul" to "عبد","ali" to "علي","omar" to "عمر","ibrahim" to "إبراهيم","hassan" to "حسن",
    "hussein" to "حسين","yasser" to "ياسر","yassin" to "ياسين","mustafa" to "مصطفى",
    "mostafa" to "مصطفى","khalid" to "خالد","khaled" to "خالد","salah" to "صلاح",
    "jr" to "جونيور","junior" to "جونيور","de" to "دي","van" to "فان","da" to "دا","dos" to "دوس"
)
private val groups = mapOf("sch" to "ش","sh" to "ش","ch" to "تش","kh" to "خ","gh" to "غ",
    "th" to "ث","ph" to "ف","ck" to "ك","qu" to "كو","ou" to "و","oo" to "و","ee" to "ي",
    "ai" to "اي","ay" to "اي","dj" to "ج","ll" to "ل","zh" to "ج","sz" to "ش")
private val latinPlayerWord = Regex("[\\p{IsLatin}\\p{M}]+(?:['’][\\p{IsLatin}\\p{M}]+)*")
private val latinNameLetters = ('a'..'z').zip(listOf(
    "ا","ب","ك","د","ي","ف","غ","ه","ي","ج","ك","ل","م","ن","و","ب","ق","ر","س","ت","و","ف","و","كس","ي","ز"
)).toMap()
private fun latinPlayerKey(raw:String):String =
    Normalizer.normalize(raw.lowercase(Locale.ROOT),Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"),"").replace("ø","o").replace("ł","l").replace("đ","d").replace("ß","ss")
        .replace("æ","ae").replace("œ","oe").replace("ð","d").replace("ı","i").replace("þ","th")

internal fun arabicPlayerName(raw:String):String {
    if(raw.isBlank()) return raw
    val key=latinPlayerKey(raw).replace(Regex("[^a-z]+")," ").trim()
    if(!raw.any { it in '\u0600'..'\u06ff' }) establishedPlayerNames[key]?.let{return it}
    val joined=raw.replace(Regex("(?i)\\b(?:al|el)[ -]([\\p{IsLatin}\\p{M}]+)")){ "ال"+it.groupValues[1] }
    return joined.replace(latinPlayerWord) { match ->
        val word=latinPlayerKey(match.value).replace("’","").replace("'","")
        arabicPlayerTokens[word] ?: buildString {
            var i=0
            while(i<word.length) {
                val group=listOf(3,2).firstNotNullOfOrNull { size ->
                    word.substring(i,(i+size).coerceAtMost(word.length)).takeIf{it.length==size}?.let{groups[it]?.let { sound -> size to sound }}
                }
                if(group!=null) { append(group.second);i+=group.first;continue }
                val c=word[i]
                val next=word.getOrNull(i+1)
                when {
                    c=='c' && next in listOf('e','i','y') -> append("س")
                    c=='g' && next in listOf('e','i','y') -> append("ج")
                    i==0 && c in "aei" -> append("إ")
                    i==0 && c in "ou" -> append("أو")
                    c=='e' && i==word.lastIndex && i>=3 -> Unit
                    c==word.getOrNull(i-1) -> Unit
                    else -> append(latinNameLetters[c] ?: c)
                }
                i++
            }
        }
    }
}

// Accept only headshot paths documented by the already-used player feed, for the exact athlete.
// Do not synthesize an image path, use an image-search result, or treat a photo as a match kit.
private val espnHeadshot = Regex("/i/headshots/soccer/players/(?:full/)?([0-9]{1,12})\\.(?:png|jpe?g|webp)")
internal fun nativePortraitUrl(raw:String,id:String):String {
    if(!id.matches(Regex("[0-9]{1,12}")) || raw.length !in 20..350) return ""
    val url=runCatching{URI(raw)}.getOrNull() ?: return ""
    return raw.takeIf { url.scheme=="https" && url.host=="a.espncdn.com" &&
        url.port == -1 && url.rawUserInfo==null && url.rawQuery==null && url.rawFragment==null &&
        espnHeadshot.matchEntire(url.rawPath)?.groupValues?.get(1)==id }.orEmpty()
}

internal fun enrichLineupPortrait(player:Player,players:List<NativeSquadPlayer>):Player {
    val n=playerNameKey(player.name)
    if(n.isBlank()) return player
    val knownId=validPlayerId(player.athleteId)
    val candidate=players.singleOrNull { row ->
        if(knownId!=null) knownId==row.id
        else player.number.isNotBlank() && player.number==row.shirt && n==playerNameKey(row.name)
    } ?: return player
    val image=nativePortraitUrl(candidate.photo,candidate.id).ifBlank{player.portrait}
    return player.copy(athleteId=candidate.id,portrait=image,portraitCredit=player.portraitCredit?.takeIf{it.uri==image})
}
