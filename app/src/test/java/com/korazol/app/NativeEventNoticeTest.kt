package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeEventNoticeTest {
    private val route="https://fwadh486-lab.github.io/kora-.zool/match-details.html?id=ss%3Aexample&date=2026-12-19&slug=home-vs-away"
    private fun msg(type:String,tag:String,body:String="Home × Away\nConfirmed incident")=
        mapOf("type" to type,"tag" to tag,"url" to route,"title" to "Alert · 45+1′","body" to body)

    @Test fun parsesProductionCard() {
        val data=msg("yellow","korazol-ss:example:card:[\"yellow\",\"home\",\"josesilva\"]:1")
        val display=parseNativeWorkerEvent(data,NativeLanguage.EN,false)!!
        assertEquals(NativeAlertEvent.YELLOW,display.copy.event)
        assertTrue(display.copy.title.startsWith("Yellow card"))
        assertTrue(display.copy.title.contains("45+1"))
        assertEquals(route,display.route)
        assertNull(parseNativeWorkerEvent(data+("type" to "red"),NativeLanguage.EN,false))
        assertNull(parseNativeWorkerEvent(data+("tag" to data.getValue("tag").replace("home","neither")),NativeLanguage.EN,false))
    }
    @Test fun newTypesRequireBoundTagsAndHideEverythingOnRequest() {
        NativeAlertEvent.entries.filterNot { it.deployed }.forEach { kind ->
            val tag="korazol-ss:example:${kind.type}:"+"abc123".repeat(4)
            val data=msg(kind.type,tag)
            val visible=parseNativeWorkerEvent(data,NativeLanguage.AR,false)!!
            assertEquals(kind,visible.copy.event)
            assertTrue(visible.copy.title.startsWith(kind.ar))
            val hidden=parseNativeWorkerEvent(data,NativeLanguage.AR,true)!!
            assertTrue(hidden.copy.hidden)
            assertNull(hidden.copy.event)
            assertFalse(hidden.copy.expanded.contains("Confirmed incident"))
            assertNull(parseNativeWorkerEvent(data+("tag" to tag.replace("ss:example","ss:another")),NativeLanguage.AR,false))
        }
    }
    @Test fun everyEventUsesASeparateBundledSoundAndGoalStaysUnchanged() {
        val expected=listOf("goal","yellow","red","var_review","disallowed","penalty","substitution","reminder45","lineup","kickoff","halftime","secondhalf","fulltime")
        assertEquals(expected,NativeAlertEvent.entries.map { it.sound })
    }
    @Test fun betaUsesNativeRendererAndPhaseTagsFollowWorkerContract() {
        assertTrue(appUsesNativeMatchAlerts("com.ninetyplusscore.beta"))
        assertTrue(appUsesNativeMatchAlerts("com.korazol.app.nativepreview"))
        assertFalse(appUsesNativeMatchAlerts("com.korazol.app"))
        assertFalse(appUsesNativeMatchAlerts("com.fake.nativepreview"))
        assertEquals("kickoff",nativeAlertPreferenceKey("secondhalf"))
        assertEquals("goal",nativeAlertPreferenceKey("goal-away"))
        assertFalse("secondhalf" in NativeAlertEvent.supported)
        NativeAlertEvent.entries.filter { it.phase }.forEach { event ->
            val tag="korazol-ss:example:${event.type}"
            val data=msg(event.type,tag,"Home: 1 · Away: 0")
            val parsed=parseNativeWorkerEvent(data,NativeLanguage.EN,false)!!
            assertEquals(event,parsed.copy.event)
            assertEquals("Home: 1 · Away: 0",nativeEventCardText(parsed.copy,false).fullDetail)
            assertEquals(event.symbol,nativeEventCardText(parsed.copy,false).badge)
            assertNull(parseNativeWorkerEvent(data+("tag" to tag+":replay"),NativeLanguage.EN,false))
            val hidden=parseNativeWorkerEvent(data,NativeLanguage.AR,true)!!.copy
            assertEquals("90+",nativeEventCardText(hidden,false).badge)
            assertFalse(hidden.expanded.contains("1"))
        }
    }

    @Test fun workerRepeatedPhaseSuffixUsesSameReceiptAndDoesNotDropKickoff() {
        // Mirrors Worker insertMatchEvent's non-goal id: fixture + ":" + kind + ":" + kind.
        val matchId="ss:k82rekhgd4xjrep"
        val matchRoute="https://fwadh486-lab.github.io/kora-.zool/match-details.html?id=ss%3Ak82rekhgd4xjrep&sport=ss%3Ak82rekhgd4xjrep&slug=newcastle-united-vs-manchester-city&date=2026-12-26"
        for (language in listOf(NativeLanguage.AR,NativeLanguage.EN)) {
            for (event in NativeAlertEvent.entries.filter { it.phase }) {
                val tag="korazol-$matchId:${event.type}"
                val original=msg(event.type,tag,"Newcastle United × Manchester City")+("url" to matchRoute)
                val serverPayload=original+("tag" to "$tag:${event.type}")
                val current=parseNativeWorkerEvent(original,language,false)!!
                val legacy=parseNativeWorkerEvent(serverPayload,language,false)!!
                assertEquals(event,legacy.copy.event)
                assertEquals(current.dedupe,legacy.dedupe)
                assertEquals(current.copy,legacy.copy)
                assertEquals(current.route,legacy.route)
                val hidden=parseNativeWorkerEvent(serverPayload,language,true)!!
                assertEquals(current.dedupe,hidden.dedupe)
                assertTrue(hidden.copy.hidden)
                assertNull(parseNativeWorkerEvent(original+("tag" to "$tag:goal"),language,false))
                assertNull(parseNativeWorkerEvent(original+("tag" to "$tag:${event.type}:${event.type}"),language,false))
                assertNull(parseNativeWorkerEvent(serverPayload+("url" to matchRoute.replace("k82rekhgd4xjrep","other")),language,false))
            }
        }
    }

    @Test fun muteIsScopedToTheExactMatchAndConnectionHasNoScore() {
        assertEquals("ss:example|20261219",nativeAlertMatchMuteKey(route))
        assertNotEquals(nativeAlertMatchMuteKey(route),nativeAlertMatchMuteKey(route.replace("example","another")))
        assertNotEquals(nativeAlertMatchMuteKey(route),nativeAlertMatchMuteKey(route.replace("2026-12-19","2026-12-20")))
        assertNull(nativeAlertMatchMuteKey(route.replace("fwadh486-lab.github.io","example.org")))
        val copy=NativeGoalCopy("اختبار الاتصال","وصل الاختبار","وصل الاختبار",false)
        assertEquals(NativeEventCardText("اختبار الاتصال","وصل الاختبار","وصل الاختبار","✓"),nativeEventCardText(copy,true))
    }

    @Test fun goalAndGenericStayOnTheirOwnParser() {
        assertNull(parseNativeWorkerEvent(msg("goal-away","korazol-ss:example:score:1:2"),NativeLanguage.AR,false))
        assertNull(parseNativeWorkerEvent(msg("general","korazol-hidden-ss:example"),NativeLanguage.AR,false))
    }
}
