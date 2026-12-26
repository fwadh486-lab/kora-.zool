package com.korazol.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal enum class NativeAlertEvent(val type:String,val ar:String,val en:String,val symbol:String,val sound:String) {
    GOAL("goal","الأهداف","Goals","⚽","goal"),
    YELLOW("yellow","بطاقة صفراء","Yellow card","🟨","yellow"),
    RED("red","بطاقة حمراء","Red card","🟥","red"),
    REVIEW("var-review","مراجعة VAR","VAR review","VAR","var_review"),
    CANCELLED("var-cancelled","هدف ملغي","Disallowed goal","⊘","disallowed"),
    PENALTY("penalty","ركلة جزاء","Penalty awarded","◎","penalty"),
    SUBSTITUTION("substitution","تبديل لاعب","Substitution","⇄","substitution"),
    REMINDER("kickoff-45","بداية المباراة بعد 45 دقيقة","Kickoff in 45 minutes","◷","reminder45"),
    LINEUP("lineup","التشكيلة الرسمية","Confirmed lineup","▤","lineup"),
    KICKOFF("kickoff","بداية المباراة","Kickoff","▶","kickoff"),
    HALFTIME("halftime","نهاية الشوط الأول","Half time","Ⅱ","halftime"),
    SECOND_HALF("secondhalf","بداية الشوط الثاني","Second half","▶","secondhalf"),
    FULLTIME("fulltime","نهاية المباراة","Full time","🏁","fulltime");

    fun label(lang:NativeLanguage)=if(lang.rtl) ar else en
    val phase get()=this==KICKOFF || this==HALFTIME || this==SECOND_HALF || this==FULLTIME
    val deployed get()=this==GOAL || this==YELLOW || this==RED || phase
    val preferenceKey get()=if(this==SECOND_HALF) KICKOFF.type else type

    companion object {
        val supported=entries.map { it.preferenceKey }.toSet()
        val settings=entries.filterNot { it==SECOND_HALF }
        val default=setOf(GOAL.type)
        fun find(type:String?)=entries.firstOrNull { it.type==type }
    }
}

internal fun parseNativeWorkerEvent(data:Map<String,String>,language:NativeLanguage,hide:Boolean):NativeWorkerGoal? {
    val kind=NativeAlertEvent.find(data["type"])?.takeUnless { it==NativeAlertEvent.GOAL } ?: return null
    val route=data["url"] ?: return null
    val link=parseNativeMatchLink(route) ?: return null
    if(!link.id.startsWith("ss:") || link.day==null) return null
    val tag=data["tag"] ?: return null
    val legacyCard=kind==NativeAlertEvent.YELLOW || kind==NativeAlertEvent.RED
    val prefix="korazol-"+link.id+when {
        legacyCard -> ":card:"
        kind.phase -> ":"+kind.type
        else -> ":"+kind.type+":"
    }
    if(!tag.startsWith(prefix)) return null
    val tail=tag.removePrefix(prefix)
    if(legacyCard) {
        val count=tail.substringAfterLast(':',"").toIntOrNull() ?: return null
        val signature=tail.substringBeforeLast(':',"")
        if(count !in 1..99 || signature.length !in 8..175) return null
        val arr=runCatching { JSONArray(signature) }.getOrNull() ?: return null
        val person=arr.opt(2) as? String ?: return null
        if(arr.length()!=3 || arr.opt(0)!=kind.type || arr.opt(1) !in setOf("home","away")
            || person.length>100 || person.any { it.isISOControl() }) return null
    } else if (kind.phase) {
        // The Worker has emitted both fixture:phase and fixture:phase:phase.
        // Accept only an exact repetition of this event type, never other suffixes.
        if (tail.isNotEmpty() && tail != ":${kind.type}") return null
    } else if(!tail.matches(Regex("[a-f0-9]{24}"))) return null
    // Normalize historical and current phase tags to one receipt per fixture/day.
    val receiptTag=if(kind.phase)prefix else tag
    val key="${link.id}|${link.day}|$receiptTag"
    if(hide) {
        val title=if(language.rtl) "تحديث مباراة" else "Match update"
        val body=if(language.rtl) "افتح مركز المباراة لعرض التفاصيل." else "Open Match Center for details."
        return NativeWorkerGoal(route,key,NativeGoalCopy(title,body,body,true))
    }
    fun clean(s:String,cap:Int)=s.replace(Regex("[\\p{Cc}\\p{Cf}]")," ").replace(Regex("\\s+")," ").trim().take(cap)
    val clock=Regex("[0-9]{1,3}(?:\\+[0-9]{1,2})?[′']").find(data["title"].orEmpty().take(200))?.value.orEmpty()
    val heading=kind.label(language)+(if(clock.isEmpty()) "" else " · \u2066$clock\u2069")
    val lines=data["body"].orEmpty().take(700).lineSequence().take(4).map { clean(it,175) }.filter { it.isNotBlank() }.toList()
    if(lines.isEmpty()) return null
    return NativeWorkerGoal(route,key,NativeGoalCopy(heading,lines.first(),lines.joinToString("\n"),false,event=kind))
}


internal fun expandedMatchAlertsAvailable():Boolean? {
    val connection=runCatching {
        (URL("https://korazol-push.fwadh486.workers.dev/config").openConnection() as HttpURLConnection)
    }.getOrNull() ?: return null
    try {
        connection.instanceFollowRedirects=false
        connection.connectTimeout=6500
        connection.readTimeout=6500
        connection.setRequestProperty("Origin","https://fwadh486-lab.github.io")
        if(connection.responseCode!=200) return null
        val body=connection.inputStream.bufferedReader().use {
            val buf=CharArray(4097)
            var n=0
            while(n<buf.size) { val got=it.read(buf,n,buf.size-n);if(got<0)break;n+=got }
            if(n>=buf.size) return null
            String(buf,0,n)
        }
        val config=JSONObject(body)
        return config.optBoolean("nativeEnabled") && config.optInt("expandedAlertTypesVersion")==1
    } catch(_:Exception) { return null }
    finally { connection.disconnect() }
}


internal fun appUsesNativeMatchAlerts(packageName:String):Boolean =
    packageName=="com.ninetyplusscore.beta" || packageName=="com.korazol.app.nativepreview"

internal fun nativeAlertPreferenceKey(type:String?):String? = when(type) {
    "goal-home", "goal-away" -> NativeAlertEvent.GOAL.type
    else -> NativeAlertEvent.find(type)?.preferenceKey
}

internal data class NativeEventCardText(val headline:String,val detail:String,val fullDetail:String,val badge:String)

internal fun nativeEventCardText(copy:NativeGoalCopy, connectionTest:Boolean):NativeEventCardText {
    // A neutral no-spoilers card must never reuse an event's icon or category.
    val badge=when {
        connectionTest -> "✓"
        copy.hidden -> "90+"
        else -> copy.event?.symbol ?: "90+"
    }
    return NativeEventCardText(copy.title,copy.compact,copy.expanded,badge)
}


internal fun nativeAlertMatchMuteKey(route:String):String? =
    parseNativeMatchLink(route)?.let { link ->
        link.day?.let { day -> "${link.id}|${day}" }?.takeIf { link.id.startsWith("ss:") }
    }
