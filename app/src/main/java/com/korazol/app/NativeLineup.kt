package com.korazol.app

import java.util.Locale

data class Player(val name:String,val number:String,val photo:String,val pos:String,val slot:Int?=null,val athleteId:String="",val portrait:String="",val portraitCredit:NativePortraitCredit?=null)

internal fun formationRows(players:List<Player>, formation:String):List<List<Player>> {
    val lines=formation.split('-', '–', '—').map { it.trim().toIntOrNull() ?: return emptyList() }
    if(lines.size !in 2..5 || lines.any { it !in 1..5 } || lines.sum()!=10 || players.size!=11) return emptyList()
    val sorted=players.sortedBy { it.slot ?: 0 }
    if(sorted.map{it.slot}!=(1..11).toList()) return emptyList()
    if(positionRank(sorted.first())!=0 || sorted.drop(1).any { positionRank(it)==0 }) return emptyList()
    val rows=mutableListOf<List<Player>>()
    var offset=0
    for(size in listOf(1)+lines) {
        rows+=sorted.subList(offset,offset+size)
        offset+=size
    }
    val ranks=rows.map { row -> row.mapNotNull(::positionRank) }
    // Some providers number display order rather than actual pitch positions; don't guess a layout.
    if(ranks.zipWithNext().any { (a,b) -> a.isNotEmpty() && b.isNotEmpty() && a.max()>b.min() }) return emptyList()
    return rows.map { it.sortedBy(::positionLane) }
}

private fun positionRank(player:Player):Int? =
    when(player.pos.trim().uppercase(Locale.ROOT).substringBefore('-')) {
        "G","GK" -> 0
        "D","CB","CD","LB","RB","LWB","RWB","WB","SW","LD","RD" -> 1
        "DM","CDM" -> 2
        "M","CM","LM","RM" -> 3
        "AM","CAM","OM" -> 4
        "F","CF","ST","FW","LW","RW","LF","RF","W" -> 5
        else -> null
    }

private fun positionLane(p:Player):Int {
    val c=p.pos.trim().uppercase(Locale.ROOT)
    return when {
        c.endsWith("-L") || c in setOf("LB","LWB","LW","LM","LF") -> 0
        c.endsWith("-R") || c in setOf("RB","RWB","RW","RM","RF") -> 2
        else -> 1
    }
}

internal fun approximateFormationRows(players:List<Player>, formation:String):List<List<Player>> {
    val lines=formation.split('-', '–', '—').map{it.trim().toIntOrNull() ?: return emptyList()}
    if(lines.size !in 2..5 || lines.any{it !in 1..5} || lines.sum()!=10 || players.size!=11) return emptyList()
    val ranks=players.map { p -> p to (positionRank(p) ?: return emptyList()) }
    if(ranks.count { it.second==0 }!=1 || ranks.count { it.second==1 }!=lines.first() ||
        ranks.count { it.second==5 }!=lines.last()) return emptyList()
    val order=ranks.sortedWith(compareBy({it.second},{it.first.slot ?: 99})).map{it.first}
    var offset=0
    return (listOf(1)+lines).map { len ->
        order.subList(offset,offset+len).sortedBy(::positionLane).also { offset+=len }
    }
}
