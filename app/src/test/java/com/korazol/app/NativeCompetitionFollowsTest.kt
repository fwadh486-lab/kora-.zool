package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeCompetitionFollowsTest {
    @Test fun useWorkerIdentifiersOnly() {
        assertEquals(listOf("afcelite", "cl", "en", "sa", "sd"),
            competitionPushCodes(setOf("eng.1", "ksa.1", "uefa.champions", "sud.1", "afc.champions", "unknown", "eng.fa")))
        assertTrue(competitionPushCodes(setOf("es", "fifa.world")).isEmpty())
    }

    @Test fun followingIsOptionalAndLeagueOnlyCanEnableAlerts() {
        assertFalse(hasPushFollowSelection(emptySet(), emptySet()))
        assertFalse(hasPushFollowSelection(emptySet(), setOf("eng.fa")))
        val available = setOf("esp.1", "eng.fa")
        val follows = toggleCompetitionFollow(emptySet(), "esp.1", available)
        assertTrue(hasPushFollowSelection(emptySet(), follows))
        assertEquals(follows, toggleCompetitionFollow(follows, "unknown", available))
        assertTrue(toggleCompetitionFollow(follows, "esp.1", available).isEmpty())
        val localOnly = toggleCompetitionFollow(emptySet(), "eng.fa", available)
        assertEquals(setOf("eng.fa"), localOnly)
        assertTrue(competitionPushCodes(localOnly).isEmpty())
    }

    @Test fun subscriptionKeepsTeamAndCompetitionAsAlternatives() {
        val only = nativeGoalPreferences(emptySet(), emptyList(), NativeLanguage.AR, true,
            setOf("goal", "red"), setOf("ksa.1"))
        assertEquals(0, only.getJSONArray("teams").length())
        assertEquals("sa", only.getJSONArray("leagues").getString(0))
        assertEquals("any", only.getString("selectionRule"))
        assertEquals(listOf("goal", "red"), (0 until only.getJSONArray("types").length())
            .map(only.getJSONArray("types")::getString))
        assertTrue(only.getBoolean("noSpoilers"))
        val both = nativeGoalPreferences(setOf("ريال مدريد"), emptyList(), NativeLanguage.AR, false,
            competitions = setOf("ksa.1"))
        assertEquals(1, both.getJSONArray("teams").length())
        assertEquals(1, both.getJSONArray("leagues").length())
        val cleared = nativeGoalPreferences(setOf("ريال مدريد"), emptyList(), NativeLanguage.AR, false)
        assertEquals(0, cleared.getJSONArray("leagues").length())
        assertEquals(1, cleared.getJSONArray("teams").length())
    }
}
