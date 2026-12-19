package com.korazol.app

internal fun favoriteTeamRef(saved:String,matches:List<Match>):NativeTeamRef? {
    val candidates=matches.flatMap { m -> listOf(NativeTeamRef(m.home,m.homeLogo,m.code),NativeTeamRef(m.away,m.awayLogo,m.code)) }
    fun unique(references:List<NativeTeamRef>):NativeTeamRef? {
        if(references.map { it.name.lowercase(java.util.Locale.ROOT) }.distinct().size!=1) return null
        return references.firstOrNull { it.crest.isNotBlank() } ?: references.firstOrNull()
    }
    val exact=candidates.filter { it.name.equals(saved,ignoreCase=true) }
    return if(exact.isNotEmpty()) unique(exact) else unique(candidates.filter { arTeam(it.name)==saved })
}
