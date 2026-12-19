package com.korazol.app

import java.io.StringReader
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

internal enum class MatchHighlightSource(val channelId: String, val english: String, val arabic: String) {
    BEIN("UCJUCcJUeh0Cz2xyKwkw5Q1w", "beIN SPORTS", "beIN SPORTS"),
    SPL("UCqXAWrjSgLb0EPa_icPt-pw", "Saudi Pro League", "دوري روشن السعودي"),
    LALIGA("UCTv-XvfzLX3i4IGWAm4sbmA", "LALIGA", "الدوري الإسباني");

    val feed: String get() = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
    fun name(ar: Boolean): String = if (ar) arabic else english
}

internal data class NativeHighlight(
    val id: String, val title: String, val source: MatchHighlightSource,
    val thumbnail: String?, val publishedAt: Long
) {
    val url: String get() = "https://www.youtube.com/watch?v=$id"
}

private val videoIdPattern = Regex("[a-zA-Z0-9_-]{11}")
private val matchHighlightsPattern = Regex(
    "ملخ[ّ]?ص\\s+(?:المباراة|مباراة|مواجهة|لقاء)|\\bhighlights\\b|\\bresumen\\b",
    RegexOption.IGNORE_CASE
)
private const val MAX_HIGHLIGHT_AGE_MS = 21L * 24 * 60 * 60 * 1000

private fun exactYouTubeThumbnail(url: String, id: String): String? {
    val uri = try { URI(url) } catch (_: Exception) { return null }
    if (uri.scheme != "https" || uri.host !in setOf("i.ytimg.com", "i1.ytimg.com", "i2.ytimg.com", "i3.ytimg.com", "i4.ytimg.com") ||
        uri.userInfo != null || uri.port !in listOf(-1, 443) || uri.rawQuery != null || uri.rawFragment != null ||
        uri.path !in setOf("/vi/$id/hqdefault.jpg", "/vi/$id/mqdefault.jpg", "/vi/$id/sddefault.jpg", "/vi/$id/maxresdefault.jpg")) return null
    return uri.toASCIIString()
}

internal fun parseMatchHighlights(xml: String, source: MatchHighlightSource, now: Long): List<NativeHighlight> {
    val reader = mediaXmlReader(xml)
    val results = linkedMapOf<String, NativeHighlight>()
    val clock = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).apply { isLenient = false }
    reader.contentHandler = object : DefaultHandler() {
        private var depth = 0
        private var atom = false
        private var inEntry = false
        private var field: String? = null
        private var title = ""
        private var videoId = ""
        private var channelId = ""
        private var published = ""
        private var thumbnail = ""
        private var description = ""
        private var inMedia = false
        private val text = StringBuilder()
        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            depth++
            if (depth == 1) atom = qName == "feed"
            if (!atom) return
            if (depth == 2 && qName == "entry") {
                inEntry = true
                inMedia = false
                field = null
                title = ""
                videoId = ""
                channelId = ""
                published = ""
                thumbnail = ""
                description = ""
            } else if (inEntry && depth == 3 && qName == "media:group") {
                inMedia = true
            } else if (inEntry && inMedia && depth == 4 && qName == "media:thumbnail" && thumbnail.isEmpty()) {
                thumbnail = attributes?.getValue("url").orEmpty()
            } else if (inEntry && ((depth == 3 && qName in setOf("title", "yt:videoId", "yt:channelId", "published")) ||
                (inMedia && depth == 4 && qName == "media:description"))) {
                text.setLength(0)
                field = qName
            }
        }
        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (field != null) {
                val copy = length.coerceAtMost(2048 - text.length)
                if (copy > 0) text.append(ch, start, copy)
            }
        }
        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (inEntry && qName != null && qName == field) {
                val value = text.toString().trim()
                when (field) {
                    "title" -> title = value.replace(Regex("\\s+"), " ").take(220)
                    "yt:videoId" -> videoId = value
                    "yt:channelId" -> channelId = value
                    "published" -> published = value
                    "media:description" -> description = value
                }
                field = null
            }
            if (depth == 3 && qName == "media:group") inMedia = false
            if (depth == 2 && qName == "entry" && inEntry) {
                val date = try { clock.parse(published)?.time } catch (_: Exception) { null }
                val highlight = matchHighlightsPattern.containsMatchIn(title) ||
                    (source == MatchHighlightSource.SPL && title.contains("Powered by Toyota", ignoreCase = true) &&
                        matchHighlightsPattern.containsMatchIn(description))
                if (highlight && title.isNotBlank() && channelId == source.channelId && videoIdPattern.matches(videoId) &&
                    date != null && date in (now - MAX_HIGHLIGHT_AGE_MS)..(now + 5 * 60 * 1000L) && videoId !in results) {
                    results[videoId] = NativeHighlight(videoId, title, source, exactYouTubeThumbnail(thumbnail, videoId), date)
                }
                inEntry = false
            }
            depth--
        }
        override fun endDocument() {
            if (!atom) throw SAXException("Not a video feed")
        }
    }
    reader.parse(InputSource(StringReader(xml)))
    return results.values.sortedByDescending { it.publishedAt }.take(8)
}

internal fun fetchMatchHighlights(source: MatchHighlightSource): List<NativeHighlight> =
    parseMatchHighlights(fetchPublicMediaXml(source.feed), source, System.currentTimeMillis())
