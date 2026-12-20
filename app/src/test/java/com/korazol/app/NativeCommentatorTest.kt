package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCommentatorTest {
    private val match=Match("42","الدوري الإسباني","esp.1","Real Madrid","Barcelona","","",
        "2026-12-20T19:00Z","2H","2 - 1","live")

    @Test fun releaseAccessIsOptionalAndLimitedToDirectBeta() {
        assertTrue(commentatorAvailable("com.ninetyplusscore.beta"))
        assertFalse(commentatorAvailable("com.korazol.app"))
        assertFalse(commentatorAvailable("com.korazol.app.nativepreview"))
    }

    @Test fun recordedCardKeepsTheEventScoreAndTeamsAcrossLocales() {
        val goal=Moment("12","73'","هدف","Vinícius Júnior",true,eventScore=ScoreSides("1","0"))
        val arabic=commentatorGoal(match,goal,NativeLanguage.AR)!!
        val english=commentatorGoal(match,goal,NativeLanguage.EN)!!
        assertEquals("ريال مدريد",arabic.team)
        assertEquals("Real Madrid",english.team)
        assertEquals(arabic.home,arabic.team)
        assertEquals(english.home,english.team)
        assertEquals("73′",arabic.minute)
        assertEquals(ScoreSides("1","0"),arabic.score)
        assertEquals(arabic.score,english.score)
        assertEquals("Barcelona",commentatorGoal(match,goal.copy(home=false),NativeLanguage.EN)?.team)
    }

    @Test fun invalidEventsAndScoresCannotBeInvented() {
        val goal=Moment("12","73'","هدف","",true,eventScore=ScoreSides("3","1"))
        assertNull(commentatorGoal(match,goal.copy(type="تبديل"),NativeLanguage.AR))
        assertNull(commentatorGoal(match,goal.copy(minute="unknown"),NativeLanguage.AR))
        assertNull(commentatorGoal(match,goal,NativeLanguage.AR)?.score)
        assertNull(commentatorGoal(match,goal.copy(eventScore=null),NativeLanguage.AR)?.score)
    }

    @Test fun encoderDurationAndFrameCountStayBounded() {
        assertNull(commentatorFrameCount(899_000))
        assertEquals(18,commentatorFrameCount(1_000_000))
        assertEquals(181,commentatorFrameCount(10_025_000))
        assertNull(commentatorFrameCount(11_000_000))
    }
}
