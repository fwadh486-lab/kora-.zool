package com.korazol.app

import android.content.Context
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Public player identity, a contemporary image, and the file's actual reuse terms.
data class NativePortraitCredit(val uri:String,val source:String,val author:String,val taken:String,val license:String,val licenseUrl:String)
internal data class CommonsCandidate(val athleteId:String,val file:String)
private val wordPattern=Regex("[\\p{L}\\p{N}]+")
/** P18 is joined by the exact ESPN id. Permit middle names, never a surname-only
 * match: Erling Braut Haaland is the same name sequence as Erling Haaland. */
internal fun portraitNameMatches(file:String,name:String):Boolean {
    val expected=playerNameKey(name)
    if(expected.length<4)return false
    val normalizedFile=playerNameKey(file)
    if(normalizedFile.contains(expected))return true
    val nameParts=wordPattern.findAll(name).map{playerNameKey(it.value)}.filter{it.isNotBlank()}.toList()
    if(nameParts.size<2)return false
    val fileParts=wordPattern.findAll(file).map{playerNameKey(it.value)}.toList()
    var i=0
    for(part in fileParts)if(i<nameParts.size&&part==nameParts[i])i++
    return i==nameParts.size
}

private fun enc(s:String)=URLEncoder.encode(s,"UTF-8").replace("+","%20")
private fun fileKey(s:String)=s.replace('_',' ').trim()
private fun clean(raw:String)=raw.replace(Regex("<[^>]{0,600}>")," ").replace("&amp;","&").replace("&quot;","\"")
    .replace("&#39;","'").replace("&nbsp;"," ").replace(Regex("[\\p{Cc}\\p{Cf}]")," ").replace(Regex("\\s+")," ").trim().take(220)

internal fun parseCommonsCandidates(result:JSONObject,players:Map<String,String>):List<CommonsCandidate> {
    val bindings=result.optJSONObject("results")?.optJSONArray("bindings") ?: return emptyList()
    val records=(0 until bindings.length().coerceAtMost(120)).mapNotNull(bindings::optJSONObject)
    val ambiguous=records.groupBy{it.optJSONObject("id")?.optString("value").orEmpty()}.filterValues{rows->
        rows.mapNotNull{it.optJSONObject("person")?.optString("value")?.takeIf(String::isNotBlank)}.distinct().size>1
    }.keys
    val candidates=records.mapNotNull { row ->
        val id=row.optJSONObject("id")?.optString("value").orEmpty()
        if(id in ambiguous)return@mapNotNull null
        val name=players[id] ?: return@mapNotNull null
        if(playerNameKey(name).length<4)return@mapNotNull null
        val image=row.optJSONObject("image")?.optString("value").orEmpty()
        val uri=runCatching{URI(image)}.getOrNull() ?: return@mapNotNull null
        if(uri.host!="commons.wikimedia.org" || uri.scheme !in setOf("https","http") ||
           uri.rawUserInfo!=null || uri.rawQuery!=null || uri.rawFragment!=null || uri.port!=-1) return@mapNotNull null
        val file=uri.path.removePrefix("/wiki/Special:FilePath/")
        if(file==uri.path || file.length !in 5..240 || '/' in file || '\\' in file ||
            !Regex("(?i).+[.](jpg|jpeg|png|webp)").matches(file) ||
            !portraitNameMatches(file,name)) return@mapNotNull null
        CommonsCandidate(id,fileKey(file))
    }.distinct()
    // Multiple portraits for a person require a curated choice; do not guess.
    return candidates.groupBy{it.athleteId}.values.mapNotNull{it.singleOrNull()}
}

private val openLicenses=mapOf("CC BY 3.0" to "https://creativecommons.org/licenses/by/3.0",
    "CC BY-SA 3.0" to "https://creativecommons.org/licenses/by-sa/3.0",
    "CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0",
    "CC BY-SA 4.0" to "https://creativecommons.org/licenses/by-sa/4.0",
    "CC0 1.0" to "https://creativecommons.org/publicdomain/zero/1.0")

internal fun parseCommonsCredits(doc:JSONObject,candidates:List<CommonsCandidate>,nowYear:Int):Map<String,NativePortraitCredit> {
    val pages=doc.optJSONObject("query")?.optJSONObject("pages") ?: return emptyMap()
    val byFile=candidates.groupBy{fileKey(it.file)}
    val results=mutableMapOf<String,NativePortraitCredit>()
    for(key in pages.keys().asSequence().take(80)) {
        val page=pages.optJSONObject(key) ?: continue
        val title=page.optString("title").removePrefix("File:")
        val person=byFile[fileKey(title)]?.singleOrNull() ?: continue
        val i=page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
        val meta=i.optJSONObject("extmetadata") ?: continue
        fun value(k:String)=meta.optJSONObject(k)?.optString("value").orEmpty()
        val license=value("LicenseShortName")
        val expected=openLicenses[license] ?: continue
        // Require exactly the declared standard licence; never NC, ND, fair use or unknown rights.
        if(value("LicenseUrl").trimEnd('/')!=expected || value("Restrictions").lowercase().trim() !in setOf("","personality"))continue
        val taken=Regex("^([0-9]{4})-([0-9]{2})-([0-9]{2})").find(value("DateTimeOriginal"))?.value ?: continue
        val year=taken.take(4).toIntOrNull() ?: continue
        if(year !in (nowYear-2)..nowYear || nativeInstant(taken+"T00:00Z")==null || (nativeInstant(taken+"T00:00Z")?.time ?: Long.MAX_VALUE)>System.currentTimeMillis()) continue
        val author=clean(value("Artist")).takeIf{it.isNotBlank()&&!it.equals("Unknown",true)} ?: continue
        val thumb=i.optString("thumburl")
        val uri=runCatching{URI(thumb)}.getOrNull() ?: continue
        if(uri.scheme!="https" || uri.host !in setOf("upload.wikimedia.org","thumb.wikimedia.org") ||
            uri.port!=-1 || uri.rawUserInfo!=null || uri.rawFragment!=null || uri.rawPath?.startsWith("/wikipedia/commons/")!=true) continue
        val source="https://commons.wikimedia.org/wiki/File:"+enc(title.replace(' ','_'))
        results[person.athleteId]=NativePortraitCredit(uri.toString(),source,author,taken,license,expected+"/")
    }
    return results
}

internal data class BundledPortrait(val name:String,val credit:NativePortraitCredit)
internal fun parseBundledPortraitCatalog(doc:JSONObject?,nowYear:Int):Map<String,BundledPortrait> {
    val entries=doc?.optJSONArray("players")?:return emptyMap()
    return (0 until entries.length().coerceAtMost(1000)).mapNotNull { i->
        val p=entries.optJSONObject(i)?:return@mapNotNull null
        val id=validPlayerId(p.optString("id"))?:return@mapNotNull null
        val name=p.optString("name").takeIf{playerNameKey(it).length>=4}?:return@mapNotNull null
        val date=p.optString("taken")
        if(!date.matches(Regex("20[0-9]{2}-[0-9]{2}-[0-9]{2}"))||date.take(4).toInt() !in (nowYear-2)..nowYear ||
            (nativeInstant(date+"T00:00Z")?.time?:Long.MAX_VALUE)>System.currentTimeMillis())return@mapNotNull null
        val license=p.optString("license")
        val standard=openLicenses[license]?:return@mapNotNull null
        if(p.optString("licenseUrl").trimEnd('/')!=standard)return@mapNotNull null
        val author=clean(p.optString("author")).takeIf{it.isNotBlank()}?:return@mapNotNull null
        val source=p.optString("source")
        val u=runCatching{URI(source)}.getOrNull()?:return@mapNotNull null
        if(u.scheme!="https"||u.host!="commons.wikimedia.org"||u.port!=-1||u.rawUserInfo!=null||u.rawQuery!=null||
            !u.path.startsWith("/wiki/File:"))return@mapNotNull null
        id to BundledPortrait(name,NativePortraitCredit("file:///android_asset/portrait-catalog/$id.webp",source,
            author,date,license,standard+"/"))
    }.groupBy{it.first}.mapNotNull{(id,rows)->rows.singleOrNull()?.second?.let{id to it}}.toMap()
}
@Volatile private var bundledCatalog:Map<String,BundledPortrait>?=null
private fun readCatalog(context:Context):Map<String,BundledPortrait>{
    bundledCatalog?.let{return it}
    return synchronized(portraitCache){
        bundledCatalog?:runCatching {
            val raw=context.assets.open("portrait-catalog/manifest.json").bufferedReader().use{it.readText()}
            parseBundledPortraitCatalog(JSONObject(raw),java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).get(java.util.Calendar.YEAR))
                .filterKeys{id->runCatching{context.assets.open("portrait-catalog/$id.webp").use{it.read()!=-1}}.getOrDefault(false)}
        }.getOrDefault(emptyMap()).also{bundledCatalog=it}
    }
}
internal fun bundledPortrait(context:Context,player:Player):NativePortraitCredit? {
    val id=validPlayerId(player.athleteId)?:return null
    return readCatalog(context)[id]?.takeIf{portraitNameMatches(it.name,player.name)||portraitNameMatches(player.name,it.name)}?.credit
}

private data class CachedPortrait(val credit:NativePortraitCredit?,val expires:Long)
private val portraitCache=ConcurrentHashMap<String,CachedPortrait>()
@Volatile private var commonsBackoffUntil=0L

private fun restorePortrait(context:Context,id:String,name:String,now:Long):CachedPortrait?=runCatching {
    val p=JSONObject(context.getSharedPreferences("verified_commons_portraits_v1",Context.MODE_PRIVATE).getString(id,null)?:return null)
    val expiry=p.getLong("expires")
    if(expiry<now || expiry>now+7L*86_400_000L || !portraitNameMatches(p.getString("name"),name))return null
    val license=p.getString("license")
    val expected=openLicenses[license]?:return null
    if(p.getString("licenseUrl").trimEnd('/')!=expected)return null
    val date=p.getString("taken")
    val year=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).get(java.util.Calendar.YEAR)
    if(!date.matches(Regex("20[0-9]{2}-[0-9]{2}-[0-9]{2}")) || date.take(4).toInt() !in (year-2)..year ||
        (nativeInstant(date+"T00:00Z")?.time?:Long.MAX_VALUE)>now)return null
    val image=URI(p.getString("uri"));val source=URI(p.getString("source"))
    if(image.scheme!="https"||image.host !in setOf("upload.wikimedia.org","thumb.wikimedia.org")||image.port!=-1||
        image.rawUserInfo!=null||image.rawFragment!=null||!image.path.startsWith("/wikipedia/commons/")||
        source.scheme!="https"||source.host!="commons.wikimedia.org"||source.port!=-1||source.rawUserInfo!=null||
        !source.path.startsWith("/wiki/File:"))return null
    val author=clean(p.getString("author")).takeIf{it.isNotBlank()}?:return null
    CachedPortrait(NativePortraitCredit(image.toString(),source.toString(),author,date,license,expected+"/"),expiry)
}.getOrNull()
private fun storePortrait(context:Context,id:String,name:String,value:CachedPortrait) {
    val credit=value.credit?:return
    val p=context.getSharedPreferences("verified_commons_portraits_v1",Context.MODE_PRIVATE)
    synchronized(portraitCache){
        if(p.all.size>=600&&!p.contains(id))p.edit().clear().apply()
        p.edit().putString(id,JSONObject().put("name",name).put("expires",value.expires)
            .put("uri",credit.uri).put("source",credit.source).put("author",credit.author)
            .put("taken",credit.taken).put("license",credit.license).put("licenseUrl",credit.licenseUrl).toString()).apply()
    }
}

private suspend fun publicCommonsJson(url:String):JSONObject?=withContext(Dispatchers.IO) {
    if(System.currentTimeMillis()<commonsBackoffUntil)return@withContext null
    val uri=runCatching{URI(url)}.getOrNull() ?: return@withContext null
    if(uri.scheme!="https" || uri.host !in setOf("query.wikidata.org","commons.wikimedia.org") ||
        uri.port!=-1 || uri.rawUserInfo!=null)return@withContext null
    val c=runCatching{uri.toURL().openConnection() as HttpURLConnection}.getOrNull() ?: return@withContext null
    try {
        c.connectTimeout=6500;c.readTimeout=8500;c.instanceFollowRedirects=false
        c.setRequestProperty("User-Agent","90PlusScore Beta (https://github.com/fwadh486-lab/kora-.zool)")
        c.setRequestProperty("Accept","application/json")
        val response=c.responseCode
        if(response==429){
            val waitSeconds=(c.getHeaderField("Retry-After")?.toLongOrNull()?:120L).coerceIn(120L,3600L)
            commonsBackoffUntil=System.currentTimeMillis()+waitSeconds*1000L
        }
        if(response!=200)return@withContext null
        val body=c.inputStream.bufferedReader().use{reader->
            val b=CharArray(4096);val sb=StringBuilder()
            while(true){val n=reader.read(b);if(n<0)break;if(sb.length+n>2_000_000)return@withContext null;sb.append(b,0,n)}
            sb.toString()
        }
        JSONObject(body)
    } catch(e:CancellationException){throw e} catch(_:Exception){null} finally { c.disconnect() }
}

internal suspend fun fetchCommonsPortraits(players:List<Player>,context:Context?=null):Map<String,NativePortraitCredit> {
    val names=players.mapNotNull{p->validPlayerId(p.athleteId)?.let{id->id to p.name}}
        .groupBy{it.first}.mapNotNull{(id,rows)->rows.map{it.second}.distinct().singleOrNull()?.let{id to it}}.toMap()
    if(names.isEmpty())return emptyMap()
    val local=if(context==null)emptyMap() else players.mapNotNull{p->bundledPortrait(context,p)?.let{p.athleteId to it}}.toMap()
    val now=System.currentTimeMillis()
    if(context!=null)names.forEach{(id,name)->
        if(id !in local && (portraitCache[id]?.expires?:0)<now)
            restorePortrait(context,id,name,now)?.let{portraitCache[id]=it}
    }
    val missing=names.keys.filter{it !in local&&(portraitCache[it]?.expires ?: 0)<now}
    for(ids in missing.chunked(24).take(3)) {
        val group=names.filterKeys{it in ids}
        val values=ids.joinToString(" "){"\"$it\""}
        val q="SELECT ?id ?person ?image WHERE { VALUES ?id { $values } ?person wdt:P3681 ?id. OPTIONAL { ?person wdt:P18 ?image. } }"
        val index=publicCommonsJson("https://query.wikidata.org/sparql?format=json&query="+enc(q)) ?: continue
        val candidates=parseCommonsCandidates(index,group)
        val doc=if(candidates.isEmpty())JSONObject() else publicCommonsJson("https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=500&titles="+enc(candidates.joinToString("|"){"File:"+it.file})) ?: continue
        val nowYear=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).get(java.util.Calendar.YEAR)
        val credits=parseCommonsCredits(doc,candidates,nowYear)
        // Bound process-wide cache; failures are not retained as missing forever.
        if(portraitCache.size>600)portraitCache.clear()
        for(id in ids){
            val entry=CachedPortrait(credits[id],now+(if(credits[id]!=null) 7L*86_400_000L else 20L*60_000L))
            portraitCache[id]=entry
            if(context!=null)group[id]?.let{name->storePortrait(context,id,name,entry)}
        }
    }
    return names.keys.mapNotNull{id->portraitCache[id]?.takeIf{it.expires>=now}?.credit?.let{id to it}}.toMap()+local
}

internal fun Player.withCommonsPortrait(credits:Map<String,NativePortraitCredit>):Player {
    val credit=credits[athleteId] ?: return this
    // Preserve local reviewed portraits and verified ESPN portraits first.
    if(portrait.startsWith("file:///android_asset/open-portraits/"))return this
    if(portrait.isNotBlank() && verifiedWorkerPortrait(portrait).isBlank()&&!credit.uri.startsWith("file:///android_asset/portrait-catalog/"))return this
    return copy(portrait=credit.uri,portraitCredit=credit)
}
