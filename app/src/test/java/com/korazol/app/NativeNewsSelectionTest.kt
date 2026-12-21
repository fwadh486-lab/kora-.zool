package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeNewsSelectionTest {
    private val now = 1_800_000_000_000L
    private fun article(title:String, id:String, at:Long=now-100)=
        NativeNewsArticle(title,"https://www.skynewsarabia.com/sport/$id","Example",at)

    @Test fun acceptsOnlyTrustedDatedFootballArticles() {
        val rss = """
            <rss><channel>
              <item><title>  النصر السعودي  </title><link>https://www.skynewsarabia.com/sport/123?track=1</link>
              <description>&lt;b&gt;تحضيرات&lt;/b&gt; &amp; أخبار</description><pubDate>Mon, 21 Dec 2026 01:15:00 GMT</pubDate></item>
              <item><title>Wrong host</title><link>https://example.test/sport/123</link><pubDate>Mon, 21 Dec 2026 01:15:00 GMT</pubDate></item>
              <item><title>No time</title><link>https://www.skynewsarabia.com/sport/456</link></item>
              <item><title>Duplicate</title><link>https://www.skynewsarabia.com/sport/123?x=2</link><pubDate>Mon, 21 Dec 2026 01:15:00 GMT</pubDate></item>
            </channel></rss>""".trimIndent()
        val parsed=parseNativeNewsAlerts(rss,FootballNewsSource.ARABIC)
        assertEquals(1,parsed.size)
        assertEquals("https://www.skynewsarabia.com/sport/123",parsed.single().url)
        assertEquals("تحضيرات & أخبار",parsed.single().summary)
        assertTrue(parsed.single().published>0)
        assertNull(canonicalNativeNewsArticleUrl("https://www.skynewsarabia.com/sport/%2e%2e/privacy",FootballNewsSource.ARABIC))
        assertNull(canonicalNativeNewsArticleUrl("https://www.skynewsarabia.com/sport/%2fclub",FootballNewsSource.ARABIC))
    }

    @Test fun followsWholeClubPhrasesNotCrossLeagueNamesOrEmbeddedWords() {
        val terms=newsFollowPhrases(setOf("الهلال السوداني","ريال مدريد"),setOf("ksa.1"))
        val items=listOf(
            article("الهلال السعودي يعلن صفقته","foreign",now-1),
            article("تقارير دورياتبرياض مختلفة","embedding",now-2),
            article("نتائج الهِلال السُّوداني الجديدة","team",now-3),
            article("دوري روشن يعود غداً","league",now-4),
            article("Real Madrid signs a midfielder","en",now-5)
        )
        assertTrue(terms.isNotEmpty())
        assertEquals("https://www.skynewsarabia.com/sport/team",
            freshestFollowedNews(items,terms,emptySet(),now-1_000,now,false)?.url)
        assertEquals("https://www.skynewsarabia.com/sport/league",
            freshestFollowedNews(items,terms,setOf(items[2].url),now-1_000,now,false)?.url)
        assertEquals("https://www.skynewsarabia.com/sport/en",
            freshestFollowedNews(items,terms,setOf(items[2].url,items[3].url),now-1_000,now,false)?.url)
        assertNull(freshestFollowedNews(items,terms,emptySet(),now-1_000,now,true))
    }

    @Test fun doesNotReplayOldFutureOrPreOptInArticles() {
        val terms=newsFollowPhrases(setOf("ريال مدريد"),emptySet())
        val entries=listOf(
            article("Real Madrid training","old",now-NEWS_FRESH_MS-1),
            article("Real Madrid training","pre",now-1_001),
            article("Real Madrid training","future",now+1),
            article("Real Madrid training","already")
        )
        assertNull(freshestFollowedNews(entries,terms,setOf(entries.last().url),now-1_000,now,false))
        assertNull(freshestFollowedNews(entries,terms,emptySet(),0,now,false))
    }
}
