package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativePinnedMatchTest {
    private val now=1000000L
    private val match=Match("ss:one","كأس السوبر السعودي","ksa.super_cup","Al Nassr","Al Kholood","","",
        "2026-12-20T16:00:00Z","2H","2 - 1","live","sportscore","al-nassr-vs-al-kholood")
    private val live=SourceMatchProgress("live","2H","67′","2 - 1",now)
    private val goal=Moment("g","66′","هدف","Joao Felix",true,"Sadio Mane")
    @Test fun scoreStaysBesideCorrectTeamInBothLanguagesAndDisplaysConfirmedRecentEvent(){
        val ar=pinnedCopy(match,live,goal,true,false,now)
        assertTrue(ar.status.contains("النصر 2"))
        assertTrue(ar.status.contains("الخلود 1"))
        assertTrue(ar.status.contains("67′"))
        assertTrue(ar.event.contains("صناعة"))
        val en=pinnedCopy(match,live,goal,false,false,now)
        assertTrue(en.status.contains("Al Nassr 2"))
        assertTrue(en.status.contains("Al Kholood 1"))
        assertTrue(en.event.contains("Assist: Sadio Mane"))
    }
    @Test fun hiddenAndStaleDoNotLeakScoresMinutesOrGoalInformation(){
        for(copy in listOf(pinnedCopy(match,live,goal,true,true,now),
            pinnedCopy(match,live,goal,false,false,now+MATCH_CLOCK_FRESH_MS+1))){
            assertTrue(copy.event.isEmpty())
            assertFalse(copy.status.contains("67"))
            assertFalse(copy.status.contains("2"))
            assertFalse(copy.status.contains("Felix"))
        }
    }
    @Test fun reviewedScoreUsesFreshOfficialValuesAndPauseDoesNotInventTime(){
        val corrected=live.copy(state="HT",score="1 - 1",clock="100′")
        val event=goal.copy(type="هدف ملغى",assist="stale assists")
        val ar=pinnedCopy(match,corrected,event,true,false,now)
        assertTrue(ar.status.contains("النصر 1"))
        assertTrue(ar.status.contains("بين الشوطين"))
        assertFalse(ar.status.contains("100"))
        assertTrue(ar.event.contains("هدف ملغى"))
        assertFalse(ar.event.contains("stale"))
    }
    @Test fun onlyConfirmedTerminalStatesRemovePin(){
        assertFalse(pinnedTerminal(live))
        assertFalse(pinnedTerminal(live.copy(phase="other",state="INT")))
        assertTrue(pinnedTerminal(live.copy(phase="finished",state="FT")))
        assertTrue(pinnedTerminal(live.copy(phase="other",state="PST")))
    }
}
