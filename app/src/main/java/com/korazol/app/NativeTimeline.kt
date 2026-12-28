package com.korazol.app

internal const val NATIVE_NOW_KEY="board:now"

internal enum class BoardTime { ARCHIVE, LIVE, UPCOMING, EMPTY }

internal sealed interface BoardRow {
    val key:String
    data class DateRow(override val key:String,val day:String,val phase:BoardTime,val count:Int,val sample:Match?) : BoardRow
    data class LeagueRow(override val key:String,val league:String,val sectionFirst:Boolean=true,val code:String="",val logo:String="") : BoardRow
    data class MatchRow(override val key:String,val match:Match,val groupFirst:Boolean=true,val groupLast:Boolean=true) : BoardRow
}

internal data class HomeTimeline(val rows:List<BoardRow>,val anchor:Int,val currentMatches:Int,val archivedMatches:Int)

internal fun buildHomeTimeline(matches:List<Match>,today:String,dayOf:(Match)->String,tileId:(Match)->String):HomeTimeline {
    val valid=matches.distinctBy(tileId)
    val archive=valid.filter { it.phase=="finished" && dayOf(it).let{day->day.isNotBlank()&&day<=today} }
        .groupBy(dayOf).toSortedMap()
    val live=valid.filter{it.phase=="live"}
    val upcoming=valid.filter{it.phase=="upcoming" && dayOf(it)>=today}.groupBy(dayOf).toSortedMap()
    val rows=mutableListOf<BoardRow>()
    fun group(day:String,phase:BoardTime,matchesForDay:List<Match>,start:Boolean=false) {
        val section="board:${phase.name}:$day"
        rows+=BoardRow.DateRow(if(start)NATIVE_NOW_KEY else section,day,phase,matchesForDay.size,matchesForDay.firstOrNull())
        matchesForDay.groupBy{it.code}.entries.forEachIndexed { leagueIndex, (code, matchesForLeague) ->
            rows+=BoardRow.LeagueRow("$section:$code",matchesForLeague.first().league,leagueIndex==0,code,matchesForLeague.first().leagueLogo)
            matchesForLeague.forEachIndexed { index,m ->
                rows+=BoardRow.MatchRow("board:match:"+tileId(m),m,index==0,index==matchesForLeague.lastIndex)
            }
        }
    }
    archive.forEach{(day,matchList)->group(day,BoardTime.ARCHIVE,matchList)}
    val anchor=rows.size
    if(live.isNotEmpty()) group("LIVE",BoardTime.LIVE,live,true)
    upcoming.entries.forEachIndexed { index,(day,matchList)->
        group(day,BoardTime.UPCOMING,matchList,start=live.isEmpty()&&index==0)
    }
    if(live.isEmpty()&&upcoming.isEmpty()) group(today,BoardTime.EMPTY,emptyList(),true)
    return HomeTimeline(rows,anchor,live.size+upcoming.values.sumOf{it.size},archive.values.sumOf{it.size})
}

/** Retain an intentional scroll, but do not follow a reclassified live card into the archive. */
internal fun HomeTimeline.needsCurrentReanchor(firstVisibleKey:String?,deliberatelyScrolled:Boolean):Boolean =
    !deliberatelyScrolled && firstVisibleKey!=null &&
        rows.indexOfFirst { it.key==firstVisibleKey } in 0 until anchor
