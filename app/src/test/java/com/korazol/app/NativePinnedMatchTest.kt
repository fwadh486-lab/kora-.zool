package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativePinnedMatchTest {
    private val now=1000000L
    private val match=Match("ss:one","كأس السوبر السعودي","ksa.super_cup","Al Nassr","Al Kholood","","",
        "2026-12-20T16:00:00Z","2H","2 - 1","live","sportscore","al-nassr-vs-al-kholood")
    private val live=SourceMatchProgress("live","2H","67′","2 - 1",now)
    private val goal=Moment("g","66′","هدف","Joao Felix",true,"Sadio Mane")
    @Test fun standardIconDefaultAndExplicitChoice(){
        assertTrue(pinnedStandardIcon(37,"Samsung",null))
        assertFalse(pinnedStandardIcon(37,"Samsung",false))
        assertFalse(pinnedStandardIcon(36,"Google",null))
        assertTrue(pinnedStandardIcon(36,"Google",true))
        assertTrue(pinnedStandardIcon(35,"Google",false))
    }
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
    @Test fun optInOnlyImminentOrLiveAndCountdownNeverInventsKickoff(){
        val upcoming=match.copy(phase="upcoming",score="",status="NS")
        val kickoff=nativeInstant(upcoming.date)!!.time
        val pre=SourceMatchProgress("upcoming","NS",null,null,kickoff-120_000)
        assertTrue(pinMatchWindow(upcoming,kickoff-PIN_PREMATCH_MS))
        assertFalse(pinMatchWindow(upcoming,kickoff-PIN_PREMATCH_MS-1))
        assertFalse(pinMatchWindow(upcoming,kickoff))
        assertTrue(pinMatchWindow(match,kickoff))
        assertFalse(pinMatchWindow(match.copy(phase="finished"),kickoff))
        assertEquals(kickoff,pinnedCountdownAt(upcoming,pre,kickoff-120_000))
        assertTrue(pinnedCopy(upcoming,pre,null,true,false,kickoff-120_000).status.contains("بداية المباراة"))
        assertNull(pinnedCountdownAt(upcoming,pre,kickoff))
        assertTrue(pinnedCopy(upcoming,pre,null,true,false,kickoff).status.contains("في انتظار"))
        assertFalse(pinnedExpired(upcoming,pre,kickoff+PIN_START_GRACE_MS-1))
        assertTrue(pinnedExpired(upcoming,pre,kickoff+PIN_START_GRACE_MS))
        assertNull(pinnedCountdownAt(upcoming,live.copy(observedAt=kickoff-120_000),kickoff-120_000))
    }
    @Test fun statusChipNeverLeaksHiddenOrStaleOrUnverifiedScore(){
        assertEquals("2–1",pinnedChip(live,false,now))
        assertNull(pinnedChip(live,true,now))
        assertNull(pinnedChip(live,false,now+MATCH_CLOCK_FRESH_MS+1L))
        assertNull(pinnedChip(live.copy(phase="upcoming"),false,now))
        assertEquals("67′",pinnedChip(live.copy(score=null),false,now))
        assertNull(pinnedChip(live.copy(state="HT",score=null),false,now))
    }
    @Test fun finalUsesCorrectTeamsWithoutStaleGoalOrSpoiler(){
        val final=live.copy(phase="finished",state="FT")
        val shown=pinnedCopy(match,final,goal,true,false,now)
        assertTrue(shown.status.contains("انتهت"))
        assertTrue(shown.status.contains("النصر 2"))
        assertTrue(shown.status.contains("الخلود 1"))
        assertTrue(shown.event.isEmpty())
        val hidden=pinnedCopy(match,final,goal,false,true,now)
        assertTrue(hidden.status.contains("Full-time"))
        assertFalse(hidden.status.contains("2"))
        assertTrue(hidden.event.isEmpty())
        assertNull(pinnedChip(final,false,now))
    }
    @Test fun progressUsesOnlyVerifiedMatchClockOrKickoffAndRespectsHidden() {
        val kick=now+15*60_000L
        assertEquals(66,pinnedProgressPercent(kick,null,false,now))
        assertEquals(0,pinnedProgressPercent(now+PIN_PREMATCH_MS,null,true,now))
        assertNull(pinnedProgressPercent(null,live,true,now))
        assertEquals(74,pinnedProgressPercent(null,live,false,now))
        assertEquals(50,pinnedProgressPercent(null,live.copy(state="HT",clock=null),false,now))
        assertNull(pinnedProgressPercent(null,live.copy(state="ET",clock="102′"),false,now))
        assertNull(pinnedProgressPercent(null,live,false,now+MATCH_CLOCK_FRESH_MS+1))
        assertEquals("الوصل",NativeLanguage.AR.team("Al Wasl"))
        assertEquals("Al Wasl",NativeLanguage.EN.team("الوصل"))
    }
}
