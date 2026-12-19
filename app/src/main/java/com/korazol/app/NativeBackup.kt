package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale

internal const val MAX_PORTABLE_BYTES=65_536
private const val FORMAT="90plus-native-favorites"
internal data class NativeBackup(val teams:Set<String>,val competitions:Set<String>,val language:NativeLanguage,val hideResults:Boolean)

internal fun encodeNativeBackup(b:NativeBackup):ByteArray = JSONObject()
    .put("format",FORMAT).put("version",1)
    .put("teams",JSONArray(b.teams.sorted())).put("competitions",JSONArray(b.competitions.sorted()))
    .put("language",b.language.tag).put("hideResults",b.hideResults).toString(2).toByteArray(Charsets.UTF_8)
    .also{require(it.size<=MAX_PORTABLE_BYTES)}

internal fun readNativeBackup(input:InputStream):NativeBackup? = try {
    val buffer=ByteArray(4096)
    val out=ByteArrayOutputStream()
    while(true) {
        val n=input.read(buffer)
        if(n<0) break
        if(out.size()+n>MAX_PORTABLE_BYTES) throw IllegalArgumentException("large")
        out.write(buffer,0,n)
    }
    decodeNativeBackup(out.toByteArray())
} catch(_:Exception) { null }

internal fun decodeNativeBackup(bytes:ByteArray):NativeBackup? {
    if(bytes.isEmpty() || bytes.size>MAX_PORTABLE_BYTES) return null
    return try {
        val doc=JSONObject(bytes.toString(Charsets.UTF_8).trimStart('\uFEFF'))
        if(doc.optString("format")!=FORMAT || doc.opt("version")!=1) return null
        val teams=doc.getJSONArray("teams")
        val competitions=doc.getJSONArray("competitions")
        val locale=doc.getString("language")
        val hidden=doc.opt("hideResults") as? Boolean ?: return null
        if(teams.length()>500 || competitions.length()>100 || locale !in setOf("ar","en")) return null
        val verified=linkedSetOf<String>()
        for(i in 0 until teams.length()) {
            val name=(teams.opt(i) as? String)?.trim().orEmpty()
            if(name.isBlank() || name.length>100 || name.any{it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069'}) return null
            verified+=arTeam(name)
        }
        val codes=linkedSetOf<String>()
        for(i in 0 until competitions.length()) {
            val code=competitions.opt(i) as? String ?: return null
            if(!code.matches(Regex("[a-z0-9.]{1,35}"))) return null
            codes+=code
        }
        NativeBackup(verified,codes,NativeLanguage.fromStored(locale),hidden)
    } catch(_:Exception){null}
}

internal fun mergeNativeBackup(existing:NativeBackup,incoming:NativeBackup,keepImportedAppearance:Boolean,
    knownCompetitions:Set<String>):NativeBackup {
    val merged=existing.teams.toMutableSet()
    val keys=merged.map{arTeam(it).lowercase(Locale.ROOT)}.toMutableSet()
    incoming.teams.forEach { name ->
        if(merged.size<500 && keys.add(arTeam(name).lowercase(Locale.ROOT))) merged.add(name)
    }
    return NativeBackup(merged,existing.competitions+incoming.competitions.filter{it in knownCompetitions},
        if(keepImportedAppearance)incoming.language else existing.language,
        if(keepImportedAppearance)incoming.hideResults else existing.hideResults)
}
