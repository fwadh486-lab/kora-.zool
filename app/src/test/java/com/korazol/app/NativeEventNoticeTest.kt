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
        val expected=listOf("goal","yellow","red","disallowed","penalty","substitution","reminder45","lineup")
        assertEquals(expected,NativeAlertEvent.entries.map { it.sound })
    }
    @Test fun goalAndGenericStayOnTheirOwnParser() {
        assertNull(parseNativeWorkerEvent(msg("goal-away","korazol-ss:example:score:1:2"),NativeLanguage.AR,false))
        assertNull(parseNativeWorkerEvent(msg("general","korazol-hidden-ss:example"),NativeLanguage.AR,false))
    }
}
