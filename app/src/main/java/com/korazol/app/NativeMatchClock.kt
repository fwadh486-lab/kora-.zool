package com.korazol.app

import org.json.JSONObject
import java.util.Locale

data class SourceMatchProgress(
    val phase:String,val state:String,val clock:String?,val score:String?,val observedAt:Long
)

internal const val MATCH_CLOCK_FRESH_MS=180_000L

internal fun officialClock(raw:String):String? {
    val text=raw.trim().replace('’','\'').replace('′','\'').replace(" ", "")
    Regex("(\\d{1,3})'(?:\\+(\\d{1,2})')?").matchEntire(text)?.let { m ->
        val minute=m.groupValues[1].toInt()
        val extra=m.groupValues[2].toIntOrNull()
        if(minute in 0..150 && (extra==null || extra in 1..60))
            return minute.toString()+(extra?.let{"+$it"}.orEmpty())+"′"
    }
    Regex("(\\d{1,3})\\+(\\d{1,2})'?").matchEntire(text)?.let { m ->
        val minute=m.groupValues[1].toInt()
        val extra=m.groupValues[2].toInt()
        if(minute in 0..150 && extra in 1..60)return "$minute+$extra′"
    }
    Regex("(\\d{1,3}):([0-5]\\d)").matchEntire(text)?.let { m ->
        if(m.groupValues[1].toInt() in 0..150)return text
    }
    return null
}

internal fun clockPauseLabel(status:String):String? = when(status.trim().uppercase(Locale.ROOT)) {
    "HT","HALFTIME","HALF-TIME","HALF TIME","STATUS_HALFTIME" -> "بين الشوطين"
    "BT","STATUS_EXTRA_TIME_HALFTIME" -> "استراحة الوقت الإضافي"
    "P","STATUS_PENALTY_SHOOTOUT" -> "ركلات الترجيح"
    "PST","STATUS_POSTPONED" -> "تأجلت"
    "CANC","ABD","STATUS_CANCELED","STATUS_CANCELLED","STATUS_ABANDONED" -> "أُلغيت"
    "INT","STATUS_SUSPENDED","STATUS_INTERRUPTED","STATUS_DELAYED" -> "توقفت مؤقتاً"
    else -> null
}

private fun officialScore(home:String,away:String):String? {
    val h=home.toIntOrNull()?.takeIf{it in 0..99} ?: return null
    val a=away.toIntOrNull()?.takeIf{it in 0..99} ?: return null
    return "$h - $a"
}

internal fun espnMatchProgress(status:JSONObject?,home:String,away:String,now:Long):SourceMatchProgress? {
    val type=status?.optJSONObject("type") ?: return null
    val name=type.optString("name").uppercase(Locale.ROOT)
    val pause=clockPauseLabel(name)
    val phase=when {
        pause!=null && name !in setOf("STATUS_HALFTIME","STATUS_EXTRA_TIME_HALFTIME","STATUS_PENALTY_SHOOTOUT") -> "other"
        type.optString("state")=="in" -> "live"
        type.optString("state")=="post" && type.optBoolean("completed") && !name.contains("CANCEL") -> "finished"
        type.optString("state")=="pre" && name=="STATUS_SCHEDULED" -> "upcoming"
        else -> return null
    }
    val shown=if(phase=="live" && pause==null)
        officialClock(status.optString("displayClock")) ?: officialClock(type.optString("shortDetail"))
    else null
    return SourceMatchProgress(phase,name.ifBlank{type.optString("shortDetail")},shown,
        if(phase=="live"||phase=="finished") officialScore(home,away) else null,now)
}

internal fun sportScoreMatchProgress(row:JSONObject,now:Long,observedAt:Long):SourceMatchProgress? {
    val state=row.optString("status").uppercase(Locale.ROOT)
    val phase=when {
        row.optString("phase")=="finished" && state in setOf("FT","AET","PEN","FINISHED","AP","WO","AWD") -> "finished"
        row.optString("phase")=="live" && state in setOf("1H","HT","2H","ET","BT","P","LIVE","IN_PLAY") -> "live"
        row.optString("phase")=="upcoming" && state in setOf("NS","SCHEDULED","TIMED","UPCOMING") -> "upcoming"
        clockPauseLabel(state)!=null && state !in setOf("HT","BT","P") -> "other"
        else -> return null
    }
    if(phase!="finished" && now-observedAt !in -60_000L..MATCH_CLOCK_FRESH_MS) return null
    val clock=if(phase=="live" && clockPauseLabel(state)==null)
        row.optString("minute").toIntOrNull()?.takeIf{it in 0..150}?.let{"$it′"}
    else null
    return SourceMatchProgress(phase,state,clock,
        if(phase=="live"||phase=="finished") officialScore(row.optString("homeScore"),row.optString("awayScore")) else null,observedAt)
}

/** Scheduled kickoff never implies actual play. Terminal results already verified
 * by the match source cannot be replaced by an older board or a presumed clock. */
internal fun withVerifiedProgress(board:Match,detail:SourceMatchProgress?,now:Long):Match {
    if(detail==null || (board.phase=="finished" && detail.phase!="finished")) return board
    if(detail.phase!="finished" && (now-detail.observedAt !in -60_000L..MATCH_CLOCK_FRESH_MS ||
                detail.observedAt<(board.sourceProgress?.observedAt ?: Long.MIN_VALUE) ||
                (board.phase=="live" && detail.phase=="upcoming"))) return board
    val nextScore=detail.score ?: if(detail.phase==board.phase && detail.phase in setOf("live","finished")) board.score else ""
    return board.copy(phase=detail.phase,status=detail.state,score=nextScore,sourceProgress=detail)
}

internal fun verifiedLiveClock(m:Match,now:Long):String? {
    if(m.phase!="live" || clockPauseLabel(m.status)!=null) return null
    val sample=m.sourceProgress
    if(sample!=null && now-sample.observedAt in -60_000L..MATCH_CLOCK_FRESH_MS) return sample.clock
    return null
}

internal fun matchStartsIn(kickoff:Long?,now:Long):String? {
    if(kickoff==null || kickoff<=now) return null
    val seconds=(kickoff-now+999)/1000
    return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)
}
