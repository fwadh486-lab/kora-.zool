package com.korazol.app
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NativeCommonsPortraitsTest {
    @Test fun exactIdentityUsesOnlyAnUnambiguousPlayerNamedFile() {
        val d=JSONObject("""{"results":{"bindings":[{"id":{"value":"22774"},"image":{"value":"http://commons.wikimedia.org/wiki/Special:FilePath/Cristiano%20Ronaldo%20training.jpg"}},{"id":{"value":"404665"},"image":{"value":"https://commons.wikimedia.org/wiki/Special:FilePath/Other%20Player.jpg"}},{"id":{"value":"99999"},"image":{"value":"https://evil.example/wiki/Special:FilePath/Cristiano%20Ronaldo.jpg"}}]}}""")
        assertEquals(listOf(CommonsCandidate("22774","Cristiano Ronaldo training.jpg")),parseCommonsCandidates(d,mapOf("22774" to "Cristiano Ronaldo","404665" to "Rakan Al Ghamdi","99999" to "Cristiano Ronaldo")))
    }
    @Test fun attributionLicenseAndRecentDateAreMandatory() {
        val now=LocalDate.now().minusDays(1)
        val date=now.toString()
        val data=JSONObject("""{"query":{"pages":{"1":{"title":"File:Cristiano Ronaldo training.jpg","imageinfo":[{"thumburl":"https://thumb.wikimedia.org/wikipedia/commons/thumb/0/00/Cristiano_Ronaldo_training.jpg/500px-Cristiano_Ronaldo_training.jpg","extmetadata":{"LicenseShortName":{"value":"CC BY-SA 4.0"},"LicenseUrl":{"value":"https://creativecommons.org/licenses/by-sa/4.0"},"Artist":{"value":"<a href='x'>Photographer</a>"},"DateTimeOriginal":{"value":"$date 10:00:00"},"Restrictions":{"value":"personality"}}}]}}}}""")
        val candidate=listOf(CommonsCandidate("22774","Cristiano Ronaldo training.jpg"))
        val credits=parseCommonsCredits(data,candidate,now.year)
        val c=checkNotNull(credits["22774"])
        assertEquals("Photographer",c.author); assertEquals(date,c.taken)
        assertEquals(c.uri,Player("Cristiano Ronaldo","7","","F",athleteId="22774").withCommonsPortrait(credits).portrait)
        assertEquals("",Player("Other","7","","F",athleteId="123").withCommonsPortrait(credits).portrait)
        val meta=data.getJSONObject("query").getJSONObject("pages").getJSONObject("1").getJSONArray("imageinfo").getJSONObject(0).getJSONObject("extmetadata")
        meta.getJSONObject("LicenseShortName").put("value","CC BY-NC 4.0")
        assertTrue(parseCommonsCredits(data,candidate,now.year).isEmpty())
        meta.getJSONObject("LicenseShortName").put("value","CC BY-SA 4.0")
        meta.getJSONObject("DateTimeOriginal").put("value","2010-01-01")
        assertTrue(parseCommonsCredits(data,candidate,now.year).isEmpty())
    }
}
