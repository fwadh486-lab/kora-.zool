package com.korazol.app

// Board and live push use different league IDs. Only map leagues explicitly
// recognized by the deployed push feed; unknown or unverified IDs never widen alerts.
internal val nativeCompetitionPushCodes = mapOf(
    "eng.1" to "en", "esp.1" to "es", "ksa.1" to "sa", "ksa.super_cup" to "sasc", "sud.1" to "sd",
    "uefa.champions" to "cl", "qat.1" to "qa", "eng.2" to "eng2",
    "rwa.1" to "rw", "ger.1" to "de", "ita.1" to "it", "fra.1" to "fr",
    "caf.champions" to "cafcl", "afc.champions" to "afcelite", "uefa.europa" to "el",
    "ned.1" to "nl", "por.1" to "pt", "bra.1" to "br", "fifa.friendly" to "friendly"
)

internal fun competitionPushCodes(follows: Set<String>): List<String> =
    follows.mapNotNull(nativeCompetitionPushCodes::get).distinct().sorted()

internal fun toggleCompetitionFollow(follows: Set<String>, code: String, available: Set<String>): Set<String> =
    if (code !in available) follows else if (code in follows) follows - code else follows + code

internal fun hasPushFollowSelection(teams: Set<String>, competitions: Set<String>): Boolean =
    teams.isNotEmpty() || competitionPushCodes(competitions).isNotEmpty()
