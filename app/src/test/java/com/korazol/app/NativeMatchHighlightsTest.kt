package com.korazol.app

import org.junit.Assert.*
import org.junit.Test

class NativeMatchHighlightsTest {
    private val recent = "2026-12-19T17:00:00+00:00"
    private val now = 1797710400000L // December 19, 2026 at 20:00 UTC.
    private val id = "Ab123456_-A"
    private val source = MatchHighlightSource.BEIN
    private val image = "https://i3.ytimg.com/vi/$id/hqdefault.jpg"
    private fun entry(title: String, channel: String = source.channelId, thumb: String = image, published: String = recent) =
        """<entry><yt:videoId>$id</yt:videoId><yt:channelId>$channel</yt:channelId><title>$title</title><published>$published</published><media:group><media:thumbnail url="$thumb"/></media:group></entry>"""
    private fun feed(vararg entries: String) =
        """<feed xmlns="http://www.w3.org/2005/Atom" xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">${entries.joinToString("")}</feed>"""

    @Test fun validArtistFeedUsesExactImageAndVideoAndDeduplicates() {
        val rows = parseMatchHighlights(feed(entry("ملخص مباراة الزمالك"), entry("Highlights second copy")), source, now)
        assertEquals(1, rows.size)
        assertEquals(image, rows.single().thumbnail)
        assertEquals("https://www.youtube.com/watch?v=$id", rows.single().url)
    }
    @Test fun foreignConferenceStaleAndImproperImagesDontBecomeHighlights() {
        assertTrue(parseMatchHighlights(feed(entry("Press conference"), entry("Match highlights", "foreign"),
            entry("Match highlights", published = "2026-11-01T17:00:00+00:00")), source, now).isEmpty())
        assertNull(parseMatchHighlights(feed(entry("Match highlights", thumb = image.replace(id, "Ab123456_-B"))),
            source, now).single().thumbnail)
        assertNull(parseMatchHighlights(feed(entry("Match highlights", thumb = "https://i3.ytimg.com.example/vi/$id/hqdefault.jpg")),
            source, now).single().thumbnail)
    }
    @Test fun skyArticlePreviewIsAssignedOnlyToItsOwnApprovedItem() {
        val jpg = "https://images.skynewsarabia.com/images/v1/2026/12/19/1912386/95/53/1-1912386.JPG"
        val xml = """<rss><channel>
            <item><title>عنوان</title><link>https://www.skynewsarabia.com/sport/one</link><enclosure type="image/jpeg" url="$jpg"/></item>
            <item><title>آخر</title><link>https://www.skynewsarabia.com/sport/two</link><enclosure type="image/jpeg" url="https://images.skynewsarabia.com.evil.test/images/v1/fake.jpg"/></item>
            <item><title>آخر</title><link>https://www.skynewsarabia.com/sport/three</link></item>
            </channel></rss>"""
        assertEquals(listOf(jpg, null, null), parseFootballHeadlines(xml, FootballNewsSource.ARABIC).map { it.thumbnail })
        assertNull(skyNewsThumbnail("https://images.skynewsarabia.com/images/v1/file.svg"))
        assertNull(skyNewsThumbnail("http://images.skynewsarabia.com/images/v1/file.jpg"))
    }
}
