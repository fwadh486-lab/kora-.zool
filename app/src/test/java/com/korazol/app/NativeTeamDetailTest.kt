package com.korazol.app
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
class NativeTeamDetailTest {
    private val team=NativeTeamRef("Real Madrid","https://a.espncdn.com/i/teamlogos/soccer/500/86.png","esp.1")
    @Test fun acceptedSquadRequiresExactClub() {
        val payload=JSONObject("""{"team":{"id":"86","displayName":"Real Madrid"},"athletes":[{"id":"252107","displayName":"Vinícius Júnior","jersey":"7","position":{"displayName":"Forward","abbreviation":"F"}},{"id":"84349","displayName":"Javier Navarro","jersey":"31","position":{"displayName":"Goalkeeper","abbreviation":"G"}},{"id":"252107","displayName":"Duplicate"},{"displayName":"No usable ID"}]}""")
        val squad=parseNativeTeamSquad(payload,"86",team)
        assertEquals(listOf("84349","252107"),squad.map{it.id})
        assertEquals("7",squad[1].shirt)
        assertTrue(parseNativeTeamSquad(payload,"83",team).isEmpty())
        assertTrue(parseNativeTeamSquad(payload,"86",team.copy(name="Barcelona")).isEmpty())
        assertNull(espnNativeCrestId("https://example.com/i/teamlogos/soccer/500/86.png"))
    }
    @Test fun rankMustBeProviderReportedNotListPosition() {
        val exact=JSONObject("""{"abbreviation":"LALIGA","children":[{"name":"Regular season","standings":{"entries":[{"team":{"id":"86","displayName":"Real Madrid"},"stats":[{"name":"rank","value":2},{"name":"points","value":40}]}]}}]}""")
        assertEquals(2,nativeStandingIdentity(exact,team)?.rank?.rank)
        val missing=JSONObject("""{"children":[{"standings":{"entries":[{"team":{"id":"86","displayName":"Real Madrid"},"stats":[{"name":"points","value":40}]}]}}]}""")
        assertNull(nativeStandingIdentity(missing,team)?.rank)
        assertNull(nativeStandingIdentity(exact,team.copy(crest="https://a.espncdn.com/i/teamlogos/soccer/500/83.png")))
    }
}
