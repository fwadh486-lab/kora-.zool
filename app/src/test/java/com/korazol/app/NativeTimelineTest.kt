package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeTimelineTest {
    private val today="20261219"
    private val yesterday="20261218"
    private fun fixture(id:String,phase:String,date:String)=Match(id,"Test league","eng.1","Home $id","Away $id",
        "","",date,"","",phase)
    private fun day(m:Match):String? {
        val date=nativeInstant(m.date) ?: return null
        return utcFeedDay(date.time+3*60*60*1_000L).replace("-","")
    }
    private fun board(vararg rows:Match)=buildHomeTimeline(rows.toList(),today,{day(it).orEmpty()},{it.id})
    private fun HomeTimeline.games()=rows.filterIsInstance<BoardRow.MatchRow>().map{it.match.id}
    private fun HomeTimeline.atAnchor()=rows[anchor] as BoardRow.DateRow

    @Test fun archivedAboveMidnightLiveAndFutureBelow() {
        val done=fixture("done","finished","2026-12-18T18:30:00Z")
        val live=fixture("live","live","2026-12-18T20:45:00Z")
        val coming=fixture("soon","upcoming","2026-12-19T18:00:00Z")
        val tomorrow=fixture("tomorrow","upcoming","2026-12-19T21:00:00Z")
        val plan=board(done,live,coming,tomorrow)
        assertEquals(yesterday,day(live))
        assertEquals(listOf("done","live","soon","tomorrow"),plan.games())
        assertEquals(NATIVE_NOW_KEY,plan.atAnchor().key)
        assertSame(BoardTime.LIVE,plan.atAnchor().phase)
        assertEquals(1,plan.archivedMatches)
    }

    @Test fun initialFallbackIsUpcomingOrNeutralWithoutIt() {
        val done=fixture("done","finished","2026-12-18T18:30:00Z")
        val coming=fixture("soon","upcoming","2026-12-19T18:00:00Z")
        assertSame(BoardTime.UPCOMING,board(done,coming).atAnchor().phase)
        assertSame(BoardTime.EMPTY,board(done).atAnchor().phase)
        assertEquals(0,board().anchor)
    }

    @Test fun laterArchivesMoveIndicesButKeepTheSameVisibleKeys() {
        val old=fixture("old","finished","2026-12-16T19:00:00Z")
        val recent=fixture("recent","finished","2026-12-18T19:00:00Z")
        val coming=fixture("soon","upcoming","2026-12-19T18:00:00Z")
        val before=board(recent,coming)
        val later=board(recent,coming,old)
        assertTrue(later.anchor>before.anchor)
        assertEquals(before.atAnchor().key,later.atAnchor().key)
        assertEquals(before.rows.first{it.key.endsWith(":soon")}.key,later.rows.first{it.key.endsWith(":soon")}.key)
        assertEquals(later.rows.size,later.rows.map{it.key}.distinct().size)
        assertEquals(listOf("old","recent","soon"),later.games())
    }

    @Test fun leagueCardGroupingKeepsFixtureIdentity() {
        val one=fixture("one","live","2026-12-19T11:00:00Z")
        val two=fixture("two","live","2026-12-19T13:00:00Z")
        val third=fixture("three","live","2026-12-19T14:00:00Z").copy(code="sud.1",league="Sudan")
        val rows=board(one,two,third).rows.filterIsInstance<BoardRow.MatchRow>()
        assertEquals(listOf("board:match:one","board:match:two","board:match:three"),rows.map{it.key})
        assertEquals(listOf(true,false,true),rows.map{it.groupFirst})
        assertEquals(listOf(false,true,true),rows.map{it.groupLast})
    }

    @Test fun aLiveCardFinishingMustNotPullAnUntouchedHomeIntoResults() {
        val ongoing=fixture("same","live","2026-12-19T15:00:00Z")
        val next=fixture("next","upcoming","2026-12-19T19:00:00Z")
        val prior=board(ongoing,next)
        val key=prior.rows.filterIsInstance<BoardRow.MatchRow>().first().key
        assertFalse(prior.needsCurrentReanchor(key,false))
        val refreshed=board(ongoing.copy(phase="finished"),next)
        assertTrue(refreshed.needsCurrentReanchor(key,false))
        assertFalse(refreshed.needsCurrentReanchor(key,true))
        assertFalse(refreshed.needsCurrentReanchor(NATIVE_NOW_KEY,false))
    }
}
