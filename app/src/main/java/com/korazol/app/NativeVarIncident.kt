package com.korazol.app

import org.json.JSONObject
import java.util.Locale

private val varCancelNames=setOf("goal disallowed","disallowed goal","goal cancelled","goal canceled",
    "goal ruled out","var goal disallowed","var goal cancelled","var goal canceled",
    "var - goal cancelled","var - goal canceled","var - goal disallowed","goal overturned",
    "goal overturned by var")
private val varReviewNames=setOf("var review","var check","var checking","var - review","var - check",
    "var - checking","var checking goal","goal under review","var pending","var check in progress")
internal fun workerVarType(raw:String):String? = when(raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")) {
    in varCancelNames -> "هدف ملغى"
    in varReviewNames -> "مراجعة VAR"
    else -> null
}

private val confirmedOverturn=Regex("^GOAL OVERTURNED BY VAR:\\s+(.{1,95}?)\\s+\\((.{1,95}?)\\)",RegexOption.IGNORE_CASE)
private val noGoalDecision=Regex("^VAR Decision:\\s*No Goal\\b",RegexOption.IGNORE_CASE)
private val checking=Regex("\\bVAR (?:checking|check in progress)\\b",RegexOption.IGNORE_CASE)
private val reviewPlayTypes=setOf("var-review","var-check","var---checking","var---review","var-checking","start-delay")
private val verdictPlayTypes=setOf("deleted-after-review","var---referee-decision-cancelled","goal-disallowed","goal-overturned")

// ESPN removes overturned goals from keyEvents. Their confirmed commentary
// remains scoped to this exact fixture after the caller verifies both teams and kickoff.
internal fun espnVarMoments(match:Match,data:JSONObject):List<Moment> {
    val items=data.optJSONArray("commentary") ?: return emptyList()
    val selected=linkedMapOf<String,Moment>()
    val home=arTeam(match.home)
    val away=arTeam(match.away)
    if(home.isBlank() || away.isBlank() || home==away)return emptyList()
    for(i in 0 until items.length().coerceAtMost(500)) {
        val e=items.optJSONObject(i) ?: continue
        val p=e.optJSONObject("play") ?: continue
        val type=p.optJSONObject("type")?.optString("type").orEmpty().lowercase(Locale.ROOT)
        val text=p.optString("text").ifBlank{e.optString("text")}.take(400)
        val overturn=confirmedOverturn.find(text)
        val outcome=when {
            type in verdictPlayTypes && (overturn!=null || noGoalDecision.containsMatchIn(text)) -> "هدف ملغى"
            type in reviewPlayTypes && checking.containsMatchIn(text) -> "مراجعة VAR"
            else -> continue
        }
        val sourceTeam=p.optJSONObject("team")?.optString("displayName").orEmpty()
            .ifBlank{overturn?.groupValues?.get(2).orEmpty()}
        val team=arTeam(sourceTeam)
        if(team!=home && team!=away)continue
        if(overturn!=null && arTeam(overturn.groupValues[2])!=team)continue
        val rawMinute=p.optJSONObject("clock")?.optString("displayValue").orEmpty()
        val minute=formattedArchiveMinute(rawMinute).takeUnless{it=="—"} ?: continue
        val period=p.optJSONObject("period")?.optInt("number")?.takeIf{it in 1..4}
        val key="$outcome|${team==home}|$minute|${period ?: 0}"
        val person=if(outcome=="هدف ملغى") (overturn?.groupValues?.get(1)
            ?: p.optJSONArray("participants")?.optJSONObject(0)?.optJSONObject("athlete")?.optString("displayName")).orEmpty() else ""
        val next=Moment("espn-var:$key",minute,outcome,person.take(95),team==home,period=period)
        if(selected[key]==null || (selected[key]?.person.isNullOrBlank() && person.isNotBlank())) selected[key]=next
    }
    return selected.values.toList()
}
