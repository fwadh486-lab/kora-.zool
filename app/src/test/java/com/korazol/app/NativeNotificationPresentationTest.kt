package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeNotificationPresentationTest {
    @Test fun allMatchEventsHaveReadableTextAndTheirOwnBadge() {
        for(event in NativeAlertEvent.entries.filter{it!=NativeAlertEvent.GOAL}) {
            for(language in NativeLanguage.entries) {
                val copy=NativeGoalCopy(event.label(language),"first line","first line\nsecond line",false,event=event)
                val view=nativeNotificationPresentation(copy,language)
                assertEquals(event.label(language),view.title)
                assertEquals("first line",view.compact)
                assertEquals("first line\nsecond line",view.expanded)
                assertEquals(event.symbol,view.badge)
                assertFalse(view.showScoreboard)
            }
        }
    }

    @Test fun verifiedGoalShowsScorerAndAssistWithoutMixingNamedScorePair() {
        val copy=goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.EN,false,false)
        val view=nativeNotificationPresentation(copy,NativeLanguage.EN)
        assertTrue(view.showScoreboard)
        assertTrue(view.compact.contains(goalDemoEvent.scorer))
        assertTrue(view.compact.contains("Assist: "+goalDemoEvent.assist))
        assertEquals(copy.expanded,view.expanded)
    }

    @Test fun noSpoilersAndConnectionTestKeepTheirDistinctTreatment() {
        val neutral=goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.AR,true,false)
        val hidden=nativeNotificationPresentation(neutral,NativeLanguage.AR)
        assertNull(hidden.badge)
        assertFalse(hidden.showScoreboard)
        assertEquals(neutral.expanded,hidden.expanded)
        assertFalse(hidden.title.contains("هدف"))
        val test=nativeNotificationPresentation(NativeGoalCopy("Test","Received","Received",false),
            NativeLanguage.EN,true)
        assertEquals("✓",test.badge)
        assertFalse(test.showScoreboard)
    }
}
