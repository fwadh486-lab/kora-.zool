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
    @Test fun reminderShowsTeamsFirstAndKeepsClockFallback() {
        val event=NativeAlertEvent.REMINDER
        for(lang in NativeLanguage.entries) {
            val text=if(lang.rtl)"تشيلسي × أستون فيلا" else "Chelsea × Aston Villa"
            val title=if(lang.rtl)"تشيلسي ضد أستون فيلا" else text
            val sub=if(lang.rtl)"تبدأ بعد ٤٥ دقيقة" else "Starts in 45 minutes"
            val copy=NativeGoalCopy(event.label(lang),text,text,false,event=event)
            val view=nativeNotificationPresentation(copy,lang)
            assertEquals(title,view.title)
            assertEquals(sub,view.compact)
            assertEquals(event.symbol,view.badge)
            assertFalse(view.showScoreboard)
            assertNull(nativeNotificationPresentation(copy.copy(hidden=true),lang).badge)
        }
    }

    @Test fun crestLookupRequiresExactSportScoreRouteAndApprovedTeamImage() {
        val base="https://fwadh486-lab.github.io/kora-.zool/match-details.html"
        val route="$base?id=ss:abc123&date=2026-12-23&slug=al-ahli-al-nassr"
        assertEquals("/match?id=ss:abc123&slug=al-ahli-al-nassr",reminderFixturePath(route))
        assertNull(reminderFixturePath(route.replace("slug=al-ahli-al-nassr","slug=../escape")))
        assertNull(reminderFixturePath(route.replace("ss:abc123","fd:abc123")))
        assertNull(reminderFixturePath(route.replace("fwadh486-lab.github.io","example.com")))
        assertTrue(allowedReminderCrest("https://img.thesports.com/football/team/abc123.png"))
        assertTrue(allowedReminderCrest("https://a.espncdn.com/i/teamlogos/soccer/500/337.png"))
        assertFalse(allowedReminderCrest("https://img.thesports.com/football/player/abc123.png"))
        assertFalse(allowedReminderCrest("https://img.thesports.com.example.com/football/team/abc123.png"))
    }
}
