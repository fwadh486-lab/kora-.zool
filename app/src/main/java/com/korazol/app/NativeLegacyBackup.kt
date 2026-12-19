package com.korazol.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

internal const val MAX_LEGACY_BACKUP_BYTES = 1024 * 1024
internal sealed interface LocalBackupImport {
    data class Native(val backup: NativeBackup) : LocalBackupImport
    data class Legacy(val teams: List<String>, val skippedMatches: Int) : LocalBackupImport
}
internal data class LegacyFollowPlan(val teams: Set<String>, val alreadyFollowed: Int, val skippedTeams: Int, val skippedMatches: Int)

internal fun readLocalBackupImport(input: InputStream): LocalBackupImport? = try {
    val bytes = ByteArrayOutputStream()
    val chunk = ByteArray(4096)
    while (true) {
        val n = input.read(chunk)
        if (n == -1) break
        if (n <= 0 || bytes.size() + n > MAX_LEGACY_BACKUP_BYTES) error("Invalid backup length")
        bytes.write(chunk,0,n)
    }
    decodeLocalBackupImport(bytes.toByteArray())
} catch (_: Exception) { null }

private fun shallowJson(source: String): Boolean {
    var depth=0
    var quoted=false
    var escaped=false
    for (c in source) when {
        escaped -> escaped=false
        quoted && c=='\\' -> escaped=true
        c=='"' -> quoted=!quoted
        !quoted && (c=='{' || c=='[') -> if (++depth>24) return false
        !quoted && (c=='}' || c==']') -> if (--depth<0) return false
        !quoted && c=='\'' -> return false
    }
    return depth==0 && !quoted && !escaped
}
internal fun decodeLocalBackupImport(bytes:ByteArray):LocalBackupImport? {
    if (bytes.isEmpty() || bytes.size>MAX_LEGACY_BACKUP_BYTES) return null
    return try {
        val source=Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().trimStart('\uFEFF')
        if(!shallowJson(source)) return null
        val t=JSONTokener(source)
        val doc=t.nextValue() as? JSONObject ?: return null
        if(t.nextClean()!='\u0000' || doc.opt("version")!=1) return null
        when(doc.opt("format")) {
            "90plus-native-favorites" -> decodeNativeBackup(bytes)?.let { LocalBackupImport.Native(it) }
            "korazol-user-backup" -> {
                val teams=legacyStrings(doc.optJSONArray("followedTeams")) ?: return null
                val ids=legacyStrings(doc.optJSONArray("favoriteMatches")) ?: return null
                LocalBackupImport.Legacy(teams,ids.toSet().size)
            }
            else -> null
        }
    } catch (_:Exception) { null }
}
private fun legacyStrings(input:JSONArray?):List<String>? {
    if(input==null || input.length()>2000) return null
    val result=ArrayList<String>(input.length())
    for(i in 0 until input.length()) {
        val value=input.opt(i) as? String ?: return null
        if(value.length !in 1..200)return null
        result.add(value)
    }
    return result
}
private fun spelling(name:String)=Normalizer.normalize(name.trim(),Normalizer.Form.NFC)
    .lowercase(Locale.ROOT).replace(Regex("[\\p{Z}\\s]+")," ")
private fun aliasSpelling(name:String)=spelling(name)
    .replace(Regex("[\u064B-\u065F\u0670\u0640]"),"")
    .replace(Regex("[أإآٱ]"),"ا").replace('ى','ي')
private val legacyAliases:Map<String,Set<String>> by lazy {
    val aliases=mutableMapOf<String,MutableSet<String>>()
    ArTeams.forEach { (a,c) -> listOf(a,c).forEach { aliases.getOrPut(aliasSpelling(it)){linkedSetOf()}.add(c) } }
    aliases
}
private fun canonicalLegacyTeam(name:String)=ArTeams[spelling(name)] ?: legacyAliases[aliasSpelling(name)]?.singleOrNull() ?: name
private fun legacyTeamKey(name:String)=spelling(canonicalLegacyTeam(name))
private fun safeLegacyTeam(name:String)=name.isNotBlank() && name.length<=100 && name.any{it.isLetterOrDigit()} &&
    name.none{it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' || it in "\u200E\u200F\u061C"}

internal fun planLegacyFollowMerge(existing:Set<String>, backup:LocalBackupImport.Legacy):LegacyFollowPlan {
    val prior=existing.map(::legacyTeamKey).toSet()
    val seen=mutableSetOf<String>()
    val additions=linkedSetOf<String>()
    var already=0
    var skipped=0
    for(raw in backup.teams.distinct()) {
        val name=raw.trim()
        if(!safeLegacyTeam(name)){skipped++;continue}
        val canonical=canonicalLegacyTeam(name)
        val identity=legacyTeamKey(canonical)
        if(!seen.add(identity))continue
        if(identity in prior) already++
        else if(existing.size+additions.size<500) additions+=canonical
        else skipped++
    }
    return LegacyFollowPlan(additions,already,skipped,backup.skippedMatches)
}
