package com.korazol.app

import java.net.URI
import java.util.Locale

data class Match(val id:String,val league:String,val code:String,val home:String,val away:String,val homeLogo:String,val awayLogo:String,val date:String,val status:String,val score:String,val phase:String,val provider:String="espn",val sourceSlug:String="",val minute:Int?=null,val sourceProgress:SourceMatchProgress?=null,val leagueLogo:String="")

internal data class NativeTeamRef(val name:String,val crest:String,val league:String)
internal data class TeamForm(val played:Int,val won:Int,val drew:Int,val lost:Int,val goalsFor:Int,val goalsAgainst:Int)
internal enum class TeamOutcome { WIN,DRAW,LOSS }

private fun teamNameKey(name:String)=arTeam(name.trim()).lowercase(Locale.ROOT).filter{it.isLetterOrDigit()}
private fun crestKey(url:String):Pair<String,String>? = try {
    val u=URI(url)
    if(!u.scheme.equals("https",true) || u.host.isNullOrBlank() || u.rawPath.isNullOrBlank()) null
    else u.host.lowercase(Locale.ROOT) to u.rawPath
} catch(_:Exception) { null }

internal fun isNativeTeam(reference:NativeTeamRef,name:String,crest:String,league:String):Boolean {
    val a=crestKey(reference.crest)
    val b=crestKey(crest)
    val key=teamNameKey(name)
    if(key.isBlank() || key!=teamNameKey(reference.name)) return false
    if(a!=null && b!=null) {
        if(a==b) return true
        // Different ids on one authoritative provider cannot be the same club.
        if(a.first==b.first) return false
    }
    return league==reference.league
}

internal fun matchedTeamSide(reference:NativeTeamRef,m:Match):Boolean? {
    val h=isNativeTeam(reference,m.home,m.homeLogo,m.code)
    val a=isNativeTeam(reference,m.away,m.awayLogo,m.code)
    return if (h==a) null else h
}

internal fun teamOutcome(reference:NativeTeamRef,m:Match):Pair<TeamOutcome,Pair<Int,Int>>? {
    if(m.phase!="finished") return null
    val home=matchedTeamSide(reference,m) ?: return null
    val s=scoreSides(m.score)
    val x=s.home.toIntOrNull() ?: return null
    val y=s.away.toIntOrNull() ?: return null
    val own=if(home)x else y; val opp=if(home)y else x
    return (if(own>opp) TeamOutcome.WIN else if(own==opp) TeamOutcome.DRAW else TeamOutcome.LOSS) to (own to opp)
}

internal fun teamForm(reference:NativeTeamRef,games:List<Match>):TeamForm {
    val scored=games.mapNotNull{teamOutcome(reference,it)}
    return TeamForm(scored.size,scored.count{it.first==TeamOutcome.WIN},scored.count{it.first==TeamOutcome.DRAW},
        scored.count{it.first==TeamOutcome.LOSS},scored.sumOf{it.second.first},scored.sumOf{it.second.second})
}
