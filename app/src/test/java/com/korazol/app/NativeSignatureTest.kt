package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeSignatureTest {
    @Test fun highlightAndScoreStayWithScoringSideInBothLanguages() {
        for(language in NativeLanguage.entries) for(home in listOf(true,false)) {
            val event=goalDemoEvent.copy(home=home,homeScore=if(home)2 else 1,awayScore=if(home)1 else 2)
            val card=goalNoticeCopy(goalDemoFixture,event,language,false,false).card!!
            assertEquals(if(language.rtl)!home else home,card.scoringLeft)
            assertEquals(card.scoringTeam,if(card.scoringLeft)card.left.name else card.right.name)
            assertEquals(2,if(card.scoringLeft)card.left.score else card.right.score)
        }
    }
    @Test fun hiddenGoalNeverBuildsSignatureScoreboard() {
        for(language in NativeLanguage.entries) {
            val hidden=goalNoticeCopy(goalDemoFixture,goalDemoEvent,language,true,false)
            assertNull(hidden.card)
            assertFalse(nativeNotificationPresentation(hidden,language).showScoreboard)
        }
    }
}
