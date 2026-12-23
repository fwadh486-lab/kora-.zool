package com.korazol.app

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

private fun enc(s:String)=URLEncoder.encode(s,"UTF-8").replace("+","%20")
private fun fileKey(s:String)=s.replace('_',' ').trim()
private fun clean(raw:String)=raw.replace(Regex("<[^>]{0,600}>")," ").replace("&amp;","&").replace("&quot;","\"")
    .replace("&#39;","'").replace("&nbsp;"," ").replace(Regex("[\\p{Cc}\\p{Cf}]")," ").replace(Regex("\\s+")," ").trim().take(220)

internal fun parseCommonsCandidates(result:JSONObject,players:Map<String,String>):List<CommonsCandidate> {
    val bindings=result.optJSONObject("results")?.optJSONArray("bindings") ?: return emptyList()
    val candidates=(0 until bindings.length().coerceAtMost(120)).mapNotNull { i ->
        val row=bindings.optJSONObject(i) ?: return@mapNotNull null
        val id=row.optJSONObject("id")?.optString("value").orEmpty()
        val name=players[id] ?: return@mapNotNull null
        val expected=playerNameKey(name).takeIf{it.length>=4} ?: return@mapNotNull null
        val image=row.optJSONObject("image")?.optString("value").orEmpty()
        val uri=runCatching{URI(image)}.getOrNull() ?: return@mapNotNull null
        if(uri.host!="commons.wikimedia.org" || uri.scheme !in setOf("https","http") ||
           uri.rawUserInfo!=null || uri.rawQuery!=null || uri.rawFragment!=null || uri.port!=-1) return@mapNotNull null
        val file=uri.path.removePrefix("/wiki/Special:FilePath/")
        if(file==uri.path || file.length !in 5..240 || '/' in file || '\\' in file ||
            !Regex("(?i).+[.](jpg|jpeg|png|webp)").matches(file) ||
            !playerNameKey(file).contains(expected)) return@mapNotNull null
        CommonsCandidate(id,fileKey(file))
    }.distinct()
    // Multiple portraits for a person require a curated choice; do not guess.
    return candidates.groupBy{it.athleteId}.values.mapNotNull{it.singleOrNull()}
}

private val openLicenses=mapOf("CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0",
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

private data class CachedPortrait(val credit:NativePortraitCredit?,val expires:Long)
private val portraitCache=ConcurrentHashMap<String,CachedPortrait>()

private suspend fun publicCommonsJson(url:String):JSONObject?=withContext(Dispatchers.IO) {
    val uri=runCatching{URI(url)}.getOrNull() ?: return@withContext null
    if(uri.scheme!="https" || uri.host !in setOf("query.wikidata.org","commons.wikimedia.org") ||
        uri.port!=-1 || uri.rawUserInfo!=null)return@withContext null
    val c=runCatching{uri.toURL().openConnection() as HttpURLConnection}.getOrNull() ?: return@withContext null
    try {
        c.connectTimeout=4500;c.readTimeout=6000;c.instanceFollowRedirects=false
        c.setRequestProperty("User-Agent","90PlusScore Beta (https://github.com/fwadh486-lab/kora-.zool)")
        c.setRequestProperty("Accept","application/json")
        if(c.responseCode!=200)return@withContext null
        val body=c.inputStream.bufferedReader().use{reader->
            val b=CharArray(4096);val sb=StringBuilder()
            while(true){val n=reader.read(b);if(n<0)break;if(sb.length+n>2_000_000)return@withContext null;sb.append(b,0,n)}
            sb.toString()
        }
        JSONObject(body)
    } catch(e:CancellationException){throw e} catch(_:Exception){null} finally { c.disconnect() }
}

internal suspend fun fetchCommonsPortraits(players:List<Player>):Map<String,NativePortraitCredit> {
    val names=players.mapNotNull{p->validPlayerId(p.athleteId)?.let{id->id to p.name}}
        .groupBy{it.first}.mapNotNull{(id,rows)->rows.map{it.second}.distinct().singleOrNull()?.let{id to it}}.toMap()
    if(names.isEmpty())return emptyMap()
    val now=System.currentTimeMillis()
    val missing=names.keys.filter{(portraitCache[it]?.expires ?: 0)<now}
    for(ids in missing.chunked(24).take(3)) {
        val group=names.filterKeys{it in ids}
        val values=ids.joinToString(" "){"\"$it\""}
        val q="SELECT ?id ?image WHERE { VALUES ?id { $values } ?person wdt:P3681 ?id; wdt:P18 ?image. }"
        val index=publicCommonsJson("https://query.wikidata.org/sparql?format=json&query="+enc(q)) ?: continue
        val candidates=parseCommonsCandidates(index,group)
        val doc=if(candidates.isEmpty())JSONObject() else publicCommonsJson("https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=500&titles="+enc(candidates.joinToString("|"){"File:"+it.file})) ?: continue
        val nowYear=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).get(java.util.Calendar.YEAR)
        val credits=parseCommonsCredits(doc,candidates,nowYear)
        // Bound process-wide cache; failures are not retained as missing forever.
        if(portraitCache.size>600)portraitCache.clear()
        for(id in ids)portraitCache[id]=CachedPortrait(credits[id],now+(if(credits[id]!=null) 7L*86_400_000L else 6L*3_600_000L))
    }
    return names.keys.mapNotNull{id->portraitCache[id]?.takeIf{it.expires>=now}?.credit?.let{id to it}}.toMap()
}

internal fun Player.withCommonsPortrait(credits:Map<String,NativePortraitCredit>):Player {
    val credit=credits[athleteId] ?: return this
    // Preserve local reviewed portraits and verified ESPN portraits first.
    if(portrait.isNotBlank() && verifiedWorkerPortrait(portrait).isBlank())return this
    return copy(portrait=credit.uri,portraitCredit=credit)
}
