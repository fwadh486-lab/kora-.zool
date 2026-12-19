package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeParityTest {
    @Test fun languageSelectionAndCounts() {
        assertSame(NativeLanguage.AR, NativeLanguage.fromStored(null))
        assertSame(NativeLanguage.EN, NativeLanguage.fromStored("en"))
        assertEquals("ريال مدريد",NativeLanguage.AR.team("Real Madrid"))
        assertEquals("Real Madrid",NativeLanguage.EN.favorite("ريال مدريد"))
        assertEquals("Full time",NativeLanguage.EN.text("انتهت"))
        assertEquals("4 matches",NativeLanguage.EN.matchCount(4))
    }

    @Test fun asymmetricScoreFollowsItsOwnTeamInEitherDirection() {
        val teams=listOf("Real Madrid","Barcelona")
        val scores=scoreSides("4 - 1")
        for(language in NativeLanguage.entries) {
            fun <T> physical(readingOrder:List<T>)=if(language.rtl) readingOrder.reversed() else readingOrder
            assertEquals(mapOf("Real Madrid" to "4","Barcelona" to "1"),
                physical(teams).zip(physical(scores.readingOrder())).toMap())
        }
        assertEquals(ScoreSides("—","—"),scoreSides("— : —"))
    }

    @Test fun matchLinksStayWithinTheExactMatchAndDay() {
        val base="https://fwadh486-lab.github.io/kora-.zool/match-details.html"
        val link=checkNotNull(parseNativeMatchLink("$base?id=en%3A401879203&date=2026-12-19"))
        assertTrue(link.matches("401879203","eng.1","20261219"))
        assertFalse(link.matches("401879203","esp.1","20261219"))
        assertFalse(link.matches("401879203","eng.1","20261220"))
        assertFalse(checkNotNull(parseNativeMatchLink("$base?id=fd:401879203")).matches("401879203","eng.1","20261219"))
        listOf("$base?id=123&id=456","$base?id=123&date=2026-02-31","$base?id=123#unknown",
            base.replace("https:","http:")+"?id=123",
            base.replace("github.io","github.io.example.com")+"?id=123",
            base.replace("https://","https://example.com@")+"?id=123",
            base.replace("match-details.html","index.html")+"?id=123",
            "$base?id=..%2Fother").forEach { assertNull(it,parseNativeMatchLink(it)) }
    }
}
