package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeGoalNoticeTest {
    private val route="https://fwadh486-lab.github.io/kora-.zool/match-details.html?id=ss%3Afixture11&sport=ss%3Afixture11&slug=brentford-newcastle&date=2026-12-19"
    private val englishPayload=mapOf(
        "type" to "goal-away","url" to route,"tag" to "korazol-ss:fixture11:score:1:3:goal-away",
        "title" to "⚽ GOAL | 51′",
        "body" to "Harvey Barnes · Newcastle United\n\u2066\u2066Brentford\u2069: \u20661\u2069\u2069  ·  \u2066\u2066Newcastle United\u2069: \u20663\u2069\u2069\nAssist: Jacob Ramsey"
    )
    private fun plain(v:String)=v.filterNot{it in '\u2066'..'\u2069'}
    @Test fun scorerAssistAndNamedScoreStayCorrectInBothLanguages() {
        val ar=goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.AR,false,true)
        val en=goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.EN,false,true)
        assertTrue(ar.title.contains("تنبيه تجريبي"))
        assertTrue(ar.expanded.contains("المسجّل: دانغو واتارا"))
        assertTrue(ar.expanded.contains("الصانع: إيغور تياغو"))
        assertTrue(plain(ar.expanded).contains("برينتفورد: 1"))
        assertTrue(plain(ar.expanded).contains("نيوكاسل"))
        assertTrue(plain(en.expanded).contains("Brentford: 1"))
        assertTrue(plain(en.expanded).contains("Newcastle United: 0"))
        assertTrue(en.expanded.contains("Assist: Igor Thiago"))
    }
    @Test fun noAssistMeansNoFabricatedRowAndSpoilerMutesContent() {
        val noAssist=goalNoticeCopy(goalDemoFixture,goalDemoEvent.copy(assist=""),NativeLanguage.EN,false,false)
        assertFalse(noAssist.expanded.contains("Assist"))
        val hidden=goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.AR,true,true)
        assertTrue(hidden.hidden)
        assertFalse(listOf(hidden.title,hidden.compact,hidden.expanded).joinToString().contains("دانغو"))
        assertFalse(hidden.expanded.any{it.isDigit()})
    }
    @Test fun productionShapedMessageRetainsScoreAndSuppressesMismatchedSide() {
        val parsed=requireNotNull(parseNativeWorkerGoal(englishPayload,NativeLanguage.EN,false))
        assertTrue(parsed.copy.title.contains("Newcastle United"))
        assertTrue(plain(parsed.copy.expanded).contains("Brentford: 1"))
        assertTrue(plain(parsed.copy.expanded).contains("Newcastle United: 3"))
        assertTrue(parsed.copy.expanded.contains("Assist: Jacob Ramsey"))
        assertEquals("ss:fixture11",parseNativeMatchLink(parsed.route)?.id)
        assertTrue(parseNativeMatchLink(parsed.route)?.matches("ss:fixture11","eng.1","20261219")==true)
        assertNull(parseNativeWorkerGoal(englishPayload+("type" to "goal-home"),NativeLanguage.EN,false))
        assertNull(parseNativeWorkerGoal(englishPayload+("url" to "https://example.org/a"),NativeLanguage.EN,false))
        assertNull(parseNativeWorkerGoal(englishPayload+("url" to route.replace("&date=2026-12-19","")),NativeLanguage.EN,false))
        val hidden=requireNotNull(parseNativeWorkerGoal(englishPayload,NativeLanguage.AR,true))
        assertEquals(parsed.dedupe,hidden.dedupe)
        assertFalse(hidden.copy.expanded.contains("Harvey"))
    }
    @Test fun acceptsProductionRedactedContractWithoutLeakingEvenIfLocalSettingJustChanged() {
        val redacted=englishPayload+mapOf("type" to "general","tag" to "korazol-hidden-ss:fixture11","body" to "Brentford × Newcastle United")
        val shown=requireNotNull(parseNativeWorkerGoal(redacted,NativeLanguage.EN,false))
        assertTrue(shown.copy.hidden)
        assertFalse(shown.copy.expanded.contains("Brentford"))
        assertNull(parseNativeWorkerGoal(redacted+("tag" to "korazol-test"),NativeLanguage.EN,true))
    }
    @Test fun approvedCardMovesNamesAndScoresTogetherInArabicAndEnglish() {
        val ar=requireNotNull(goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.AR,false,true).card)
        val en=requireNotNull(goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.EN,false,true).card)
        assertEquals(1,ar.right.score);assertEquals("BRE",ar.right.short)
        assertEquals(0,ar.left.score);assertEquals("NEW",ar.left.short)
        assertEquals(1,en.left.score);assertEquals("Brentford",en.left.name)
        assertEquals(0,en.right.score);assertEquals("Newcastle United",en.right.name)
        assertEquals("إيغور تياغو",ar.assist)
        val away=parseNativeWorkerGoal(englishPayload,NativeLanguage.EN,false)?.copy?.card
        assertEquals("Newcastle United",away?.right?.name)
        assertEquals(3,away?.right?.score)
        val unknown=goalNoticeCopy(goalDemoFixture,goalDemoEvent.copy(scorer=""),NativeLanguage.EN,false,true).card
        assertEquals("",unknown?.assist)
        assertNull(goalNoticeCopy(goalDemoFixture,goalDemoEvent,NativeLanguage.AR,true,true).card)
    }
    @Test fun serverTestAcceptsOnlyTheKnownNonNavigatingSignal() {
        val test=mapOf("type" to "test","tag" to "korazol-test-1797700000000",
            "url" to "https://fwadh486-lab.github.io/kora-.zool/")
        assertTrue(validNativeGoalServerTest(test))
        assertFalse(validNativeGoalServerTest(test+("type" to "goal-home")))
        assertFalse(validNativeGoalServerTest(test+("url" to "https://fwadh486-lab.github.io/kora-.zool/?token=x")))
        assertFalse(validNativeGoalServerTest(test+("url" to "https://example.org/kora-.zool/")))
        assertFalse(validNativeGoalServerTest(test+("tag" to "korazol-test")))
    }
    @Test fun dedupeRetainsNewest180OnlyFor48Hours() {
        val now=220_000_000L
        val base=(0L..190L).associate{"event$it" to now-it}+mapOf("expired" to 1L,"future" to now+1)
        val seen=recentGoalReceipts(base,now)
        assertEquals(180,seen.size)
        assertTrue("event179" in seen)
        assertFalse("event180" in seen)
        assertFalse("expired" in seen)
        assertFalse("future" in seen)
    }
}
