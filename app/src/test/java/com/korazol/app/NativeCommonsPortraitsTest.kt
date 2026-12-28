package com.korazol.app
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NativeCommonsPortraitsTest {
    @Test fun calendarBoundaryDoesNotEraseRecentPortraits() {
        val dec=checkNotNull(nativeInstant("2026-12-31T23:59Z")).time
        val jan=checkNotNull(nativeInstant("2027-01-01T00:00Z")).time
        assertTrue(recentPortraitDate("2024-10-02",dec))
        assertTrue(recentPortraitDate("2024-10-02",jan))
        assertFalse(recentPortraitDate("2023-12-31",jan))
        assertFalse(recentPortraitDate("2027-01-02",jan))
        assertFalse(recentPortraitDate("2026-02-30",jan))
        val doc=JSONObject("""{"players":[{"id":"12345","name":"Player Example","source":"https://commons.wikimedia.org/wiki/File:Player_Example.jpg","author":"Photographer","taken":"2024-10-02","license":"CC BY 4.0","licenseUrl":"https://creativecommons.org/licenses/by/4.0/"}]}""")
        assertEquals(parseBundledPortraitCatalog(doc,dec),parseBundledPortraitCatalog(doc,jan))
        assertTrue(parseBundledPortraitCatalog(doc,jan).containsKey("12345"))
    }
    @Test fun exactIdentityUsesOnlyAnUnambiguousPlayerNamedFile() {
        val d=JSONObject("""{"results":{"bindings":[{"id":{"value":"22774"},"image":{"value":"http://commons.wikimedia.org/wiki/Special:FilePath/Cristiano%20Ronaldo%20training.jpg"}},{"id":{"value":"404665"},"image":{"value":"https://commons.wikimedia.org/wiki/Special:FilePath/Other%20Player.jpg"}},{"id":{"value":"99999"},"image":{"value":"https://evil.example/wiki/Special:FilePath/Cristiano%20Ronaldo.jpg"}}]}}""")
        assertEquals(listOf(CommonsCandidate("22774","Cristiano Ronaldo training.jpg")),parseCommonsCandidates(d,mapOf("22774" to "Cristiano Ronaldo","404665" to "Rakan Al Ghamdi","99999" to "Cristiano Ronaldo")))
    }
    @Test fun exactIdAllowsFullMiddleNamesAndRejectsAmbiguity(){
        assertTrue(portraitNameMatches("Erling Braut Haaland Norway.jpg","Erling Haaland"))
        assertFalse(portraitNameMatches("Another Haaland Norway.jpg","Erling Haaland"))
        val value=JSONObject("""{"results":{"bindings":[{"id":{"value":"253989"},"person":{"value":"http://www.wikidata.org/entity/Q28967995"},"image":{"value":"http://commons.wikimedia.org/wiki/Special:FilePath/Erling%20Braut%20Haaland%20Norway.jpg"}}]}}""")
        assertEquals(listOf(CommonsCandidate("253989","Erling Braut Haaland Norway.jpg")),parseCommonsCandidates(value,mapOf("253989" to "Erling Haaland")))
        value.getJSONObject("results").getJSONArray("bindings").put(JSONObject("""{"id":{"value":"253989"},"person":{"value":"http://www.wikidata.org/entity/Q123"}}"""))
        assertTrue(parseCommonsCandidates(value,mapOf("253989" to "Erling Haaland")).isEmpty())
    }
    @Test fun bundledPhotosAreIdentityBoundAndRequireRealAttribution(){
        val day=LocalDate.now().minusDays(1)
        val doc=JSONObject("""{"players":[{"id":"253989","name":"Erling Haaland","source":"https://commons.wikimedia.org/wiki/File:Erling_Braut_Haaland_Norway.jpg","author":"Photographer","taken":"$day","license":"CC BY 4.0","licenseUrl":"https://creativecommons.org/licenses/by/4.0/"}]}""")
        val result=parseBundledPortraitCatalog(doc)
        val credit=checkNotNull(result["253989"]).credit
        assertEquals("file:///android_asset/portrait-catalog/253989.webp",credit.uri)
        assertEquals("Photographer",credit.author)
        assertFalse(result.containsKey("231388"))
        assertEquals(credit.uri,Player("Erling Haaland","9","","F",athleteId="253989").withCommonsPortrait(mapOf("253989" to credit)).portrait)
        assertEquals("",Player("Kylian Mbappé","10","","F",athleteId="231388").withCommonsPortrait(mapOf("253989" to credit)).portrait)
        val row=doc.getJSONArray("players").getJSONObject(0)
        row.put("license","CC BY-NC 4.0")
        assertTrue(parseBundledPortraitCatalog(doc).isEmpty())
    }
    @Test fun attributionLicenseAndRecentDateAreMandatory() {
        val now=LocalDate.now().minusDays(1)
        val date=now.toString()
        val data=JSONObject("""{"query":{"pages":{"1":{"title":"File:Cristiano Ronaldo training.jpg","imageinfo":[{"thumburl":"https://thumb.wikimedia.org/wikipedia/commons/thumb/0/00/Cristiano_Ronaldo_training.jpg/500px-Cristiano_Ronaldo_training.jpg","extmetadata":{"LicenseShortName":{"value":"CC BY-SA 4.0"},"LicenseUrl":{"value":"https://creativecommons.org/licenses/by-sa/4.0"},"Artist":{"value":"<a href='x'>Photographer</a>"},"DateTimeOriginal":{"value":"$date 10:00:00"},"Restrictions":{"value":"personality"}}}]}}}}""")
        val candidate=listOf(CommonsCandidate("22774","Cristiano Ronaldo training.jpg"))
        val credits=parseCommonsCredits(data,candidate)
        val c=checkNotNull(credits["22774"])
        assertEquals("Photographer",c.author); assertEquals(date,c.taken)
        assertEquals(c.uri,Player("Cristiano Ronaldo","7","","F",athleteId="22774").withCommonsPortrait(credits).portrait)
        assertEquals("",Player("Other","7","","F",athleteId="123").withCommonsPortrait(credits).portrait)
        val meta=data.getJSONObject("query").getJSONObject("pages").getJSONObject("1").getJSONArray("imageinfo").getJSONObject(0).getJSONObject("extmetadata")
        meta.getJSONObject("LicenseShortName").put("value","CC BY-NC 4.0")
        assertTrue(parseCommonsCredits(data,candidate).isEmpty())
        meta.getJSONObject("LicenseShortName").put("value","CC BY-SA 4.0")
        meta.getJSONObject("DateTimeOriginal").put("value","2010-01-01")
        assertTrue(parseCommonsCredits(data,candidate).isEmpty())
    }
}
