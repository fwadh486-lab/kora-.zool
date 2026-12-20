package com.korazol.app

import org.json.JSONObject

internal enum class MatchTimelineStage(val arabic:String,val english:String,val showScore:Boolean,val hasStarted:Boolean) {
    UPCOMING("قبل المباراة","Before kickoff",false,false),
    LIVE("مباشر","Live",true,true),
    HALFTIME("بين الشوطين","Half time",true,true),
    FINISHED("نهاية المباراة","Full time",true,true),
    OTHER("حالة المباراة","Match status",false,false)
}

internal fun matchTimelineStage(phase:String,status:String):MatchTimelineStage = when(phase) {
    "live" -> if(clockPauseLabel(status)=="بين الشوطين") MatchTimelineStage.HALFTIME else MatchTimelineStage.LIVE
    "finished" -> MatchTimelineStage.FINISHED
    "upcoming" -> MatchTimelineStage.UPCOMING
    else -> MatchTimelineStage.OTHER
}

internal fun verifiedArchiveHalfScore(home:JSONObject,away:JSONObject):ScoreSides? {
    fun first(team:JSONObject):String? {
        val lines=team.optJSONArray("linescores") ?: return null
        val final=team.optString("score").toIntOrNull()?.takeIf { it in 0..99 } ?: return null
        // Extra time and shootouts may be represented separately. Don't infer a period split.
        if(lines.length()!=2) return null
        val first=lines.optJSONObject(0)?.optString("displayValue")?.toIntOrNull()?.takeIf{it in 0..final} ?: return null
        val second=lines.optJSONObject(1)?.optString("displayValue")?.toIntOrNull()?.takeIf{it in 0..final} ?: return null
        return first.toString().takeIf { first+second==final }
    }
    return ScoreSides(first(home) ?: return null,first(away) ?: return null)
}

internal sealed interface ArchiveTimelineEntry {
    data class Event(val moment:Moment):ArchiveTimelineEntry
    data object HalfTime:ArchiveTimelineEntry
}

private val archiveMinute=Regex("^([0-9]{1,3})(?:['′]?\\+([0-9]{1,2}))?['′]?$")
private fun minuteParts(raw:String) = archiveMinute.matchEntire(raw.trim())
internal fun formattedArchiveMinute(raw:String):String {
    val groups=minuteParts(raw)?.groupValues ?: return "—"
    return groups[1]+(groups[2].takeIf{it.isNotBlank()}?.let{"+$it"}.orEmpty())+"′"
}

internal fun archiveTimeline(moments:List<Moment>,all:Boolean,showHalf:Boolean):List<ArchiveTimelineEntry> {
    val shown=moments.withIndex().filter { all || it.value.type in setOf("هدف","بطاقة حمراء","هدف ملغى","مراجعة VAR") }
        .sortedWith(compareByDescending<IndexedValue<Moment>> { it.value.period ?: if ((minuteParts(it.value.minute)?.groupValues?.get(1)?.toIntOrNull() ?: 0)>45) 2 else 1 }
            .thenByDescending { minuteParts(it.value.minute)?.groupValues?.get(1)?.toIntOrNull() ?: -1 }
            .thenByDescending { minuteParts(it.value.minute)?.groupValues?.get(2)?.toIntOrNull() ?: 0 }
            .thenByDescending { it.index })
        .map { it.value }
    fun afterFirst(m:Moment)=m.period?.let{it>1} ?: ((minuteParts(m.minute)?.groupValues?.get(1)?.toIntOrNull() ?: 0)>45)
    return buildList {
        if(!showHalf) shown.forEach { add(ArchiveTimelineEntry.Event(it)) }
        else {
            shown.filter(::afterFirst).forEach{add(ArchiveTimelineEntry.Event(it))}
            add(ArchiveTimelineEntry.HalfTime)
            shown.filterNot(::afterFirst).forEach{add(ArchiveTimelineEntry.Event(it))}
        }
    }
}

internal fun archiveGoalScore(moment:Moment,total:ScoreSides):ScoreSides? {
    val scores=moment.eventScore?.takeIf { moment.type=="هدف" } ?: return null
    fun within(part:String,final:String):Boolean {
        val p=part.toIntOrNull() ?: return false
        val f=final.toIntOrNull() ?: return false
        return p in 0..f
    }
    return scores.takeIf { within(it.home,total.home) && within(it.away,total.away) }
}
