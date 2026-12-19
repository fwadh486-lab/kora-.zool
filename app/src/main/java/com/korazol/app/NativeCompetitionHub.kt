package com.korazol.app

import java.util.Locale

internal fun competitionRouteCode(code:String, knownCodes:Set<String>):String? = code.takeIf { it in knownCodes }

internal fun competitionHubTeams(code:String, standings:List<NativeTeamRef>, fixtures:List<Match>):List<NativeTeamRef> {
    val official = standings.filter { it.league==code && it.name.isNotBlank() }
    val source = official.ifEmpty {
        fixtures.filter { it.code==code }.flatMap {
            listOf(NativeTeamRef(it.home,it.homeLogo,code),NativeTeamRef(it.away,it.awayLogo,code))
        }.filter { it.name.isNotBlank() }
    }
    return source.groupBy { arTeam(it.name.trim()).lowercase(Locale.ROOT) }.values
        .map { rows -> rows.firstOrNull { it.crest.isNotBlank() } ?: rows.first() }
}
