package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeFootballHeadlinesTest {
    private fun feed(vararg items: String) = "<rss version='2.0'><channel><title>Provider name</title>${items.joinToString("")}</channel></rss>"

    @Test fun arabicTitlesWithoutKeywordsAppearAndTrackingVariantsDeduplicate() {
        val url = "https://www.skynewsarabia.com/sport/1912387-مانشستر"
        val items = parseFootballHeadlines(feed(
            "<item><title><![CDATA[مانشستر سيتي يعود للانتصارات]]></title><link>$url?src=rss</link></item>",
            "<item><title>عنوان مكرر</title><link>$url?src=other</link></item>",
            "<item><title>لا يعرض</title><link>https://www.skynewsarabia.com/news/123</link></item>"),
            FootballNewsSource.ARABIC)
        assertEquals(1, items.size)
        assertEquals("مانشستر سيتي يعود للانتصارات", items.single().title)
        assertTrue(items.single().url.startsWith("https://www.skynewsarabia.com/sport/1912387-%"))
    }

    @Test fun englishFeedAcceptsOfficialLinksOnly() {
        val items = parseFootballHeadlines(feed(
            "<item><title>Goals &amp; highlights</title><link>https://www.bbc.co.uk/sport/football/videos/example</link></item>",
            "<item><title>Bad</title><link>https://www.bbc.co.uk@other.test/sport/football/videos/example</link></item>",
            "<item><title>Bad</title><link>https://www.bbc.co.uk.other.test/sport/football/videos/example</link></item>",
            "<item><title>Bad</title><link>http://www.bbc.co.uk/sport/football/videos/example</link></item>"),
            FootballNewsSource.ENGLISH)
        assertEquals(listOf("Goals & highlights"), items.map { it.title })
    }

    @Test fun emptyAndMalformedFeedsAreDifferentAndEntitiesAreRejected() {
        assertTrue(parseFootballHeadlines(feed(), FootballNewsSource.ARABIC).isEmpty())
        assertTrue(runCatching { parseFootballHeadlines("<html/>", FootballNewsSource.ARABIC) }.isFailure)
        assertTrue(runCatching {
            parseFootballHeadlines("<!DOCTYPE rss [<!ENTITY payload SYSTEM 'file:///etc/passwd'>]>" + feed(),
                FootballNewsSource.ARABIC)
        }.isFailure)
        assertTrue(runCatching {
            readFootballNewsBody(ByteArray(FOOTBALL_NEWS_MAX_BYTES + 1).inputStream())
        }.isFailure)
    }
}
