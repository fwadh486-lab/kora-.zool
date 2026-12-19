package com.korazol.app

import java.util.Locale

internal fun nativeFollowTeamKeys(team: String): Set<String> =
    setOf(team.trim(), arTeam(team.trim()), NativeLanguage.EN.favorite(team.trim()))
        .map { it.lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()

internal fun nativeMatchesInFollowScope(
    matches: List<Match>, teams: Set<String>, competitions: Set<String>
): List<Match> {
    if (teams.isEmpty() && competitions.isEmpty()) return emptyList()
    val teamKeys = teams.flatMap(::nativeFollowTeamKeys).toSet()
    return matches.filter { match ->
        match.code in competitions ||
            nativeFollowTeamKeys(match.home).any(teamKeys::contains) ||
            nativeFollowTeamKeys(match.away).any(teamKeys::contains)
    }
}
