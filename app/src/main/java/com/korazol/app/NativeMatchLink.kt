package com.korazol.app

import java.net.URI
import java.net.URLDecoder
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

internal data class NativeMatchLink(val id:String,val day:String?) {
    fun matches(idFromBoard:String, league:String, dayFromBoard:String):Boolean {
        if(day!=null && day!=dayFromBoard) return false
        if(idFromBoard==id) return true
        // ESPN uses a numeric id; the web adds a competition prefix. Never strip fd/ss ids.
        if (!idFromBoard.matches(Regex("[0-9]+"))) return false
        val parts=id.split(':',limit=2)
        if(parts.size!=2 || parts[1]!=idFromBoard) return false
        return (webEspnCodes[parts[0]] ?: parts[0])==league
    }
}

private val webEspnCodes=mapOf("en" to "eng.1","es" to "esp.1","sa" to "ksa.1","cl" to "uefa.champions",
    "de" to "ger.1","it" to "ita.1","fr" to "fra.1","pt" to "por.1","nl" to "ned.1","br" to "bra.1",
    "eng2" to "eng.2","sd" to "sud.1","cafcl" to "caf.champions","afccl" to "afc.champions")

internal fun parseNativeMatchLink(raw:String?):NativeMatchLink? {
    if(raw.isNullOrBlank() || raw.length>1024) return null
    return try {
        val uri=URI(raw)
        if(!uri.scheme.equals("https",true) || !uri.host.equals("fwadh486-lab.github.io",true) ||
            uri.rawUserInfo!=null || uri.port !in listOf(-1,443) ||
            uri.rawPath!="/kora-.zool/match-details.html" || uri.rawFragment!=null) return null
        val pairs=uri.rawQuery?.split('&') ?: return null
        val map=linkedMapOf<String,String>()
        for(pair in pairs) {
            val p=pair.split('=',limit=2)
            if(p.size!=2) return null
            val key=URLDecoder.decode(p[0],"UTF-8")
            val value=URLDecoder.decode(p[1],"UTF-8")
            if (map.put(key,value)!=null) return null
        }
        val id=map["id"]?.takeIf { it.matches(Regex("(?:[A-Za-z0-9.]{1,25}:)?[A-Za-z0-9_-]{1,50}")) } ?: return null
        val rawDay=map["date"]
        val day=rawDay?.let {
            if(!it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) return null
            val pos=ParsePosition(0)
            if(SimpleDateFormat("yyyy-MM-dd",Locale.US).apply{isLenient=false}.parse(it,pos)==null || pos.index!=it.length) return null
            it.replace("-","")
        }
        NativeMatchLink(id,day)
    } catch (_:Exception) { null }
}
