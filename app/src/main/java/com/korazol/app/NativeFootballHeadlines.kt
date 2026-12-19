package com.korazol.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

internal enum class FootballNewsSource(val feed: String, val page: String) {
    ARABIC("https://www.skynewsarabia.com/rss/sport.xml", "https://www.skynewsarabia.com/sport"),
    ENGLISH("https://feeds.bbci.co.uk/sport/football/rss.xml", "https://www.bbc.com/sport/football");

    fun articleUrl(value: String): String? {
        val url = try { URI(value.trim()) } catch (_: Exception) { return null }
        if (url.scheme != "https" || url.userInfo != null || url.port !in listOf(-1, 443)) return null
        val host = url.host
        val path = url.path.orEmpty()
        val allowed = when (this) {
            ARABIC -> host == "www.skynewsarabia.com" && path.startsWith("/sport/")
            ENGLISH -> host in setOf("www.bbc.co.uk", "www.bbc.com") &&
                (path.startsWith("/sport/football/") || path.startsWith("/sport/articles/"))
        }
        return url.toASCIIString().takeIf { allowed && path.substringAfterLast('/').isNotBlank() }
    }
}

internal data class FootballHeadline(val title: String, val url: String, val thumbnail: String? = null)

internal fun skyNewsThumbnail(url: String): String? {
    val uri = try { URI(url.trim()) } catch (_: Exception) { return null }
    return uri.toASCIIString().takeIf {
        uri.scheme == "https" && uri.host == "images.skynewsarabia.com" && uri.userInfo == null &&
            uri.port in listOf(-1, 443) && uri.path.orEmpty().startsWith("/images/v1/") &&
            uri.path.orEmpty().substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "webp") &&
            uri.rawQuery == null && uri.rawFragment == null
    }
}

internal const val FOOTBALL_NEWS_MAX_BYTES = 512 * 1024

internal fun readFootballNewsBody(input: InputStream): String {
    val output = ByteArrayOutputStream()
    val bytes = ByteArray(8192)
    while (true) {
        val read = input.read(bytes)
        if (read == -1) break
        require(output.size() + read <= FOOTBALL_NEWS_MAX_BYTES) { "RSS response too large" }
        output.write(bytes, 0, read)
    }
    return output.toString("UTF-8")
}

internal fun mediaXmlReader(xml: String): org.xml.sax.XMLReader {
    require(xml.length <= FOOTBALL_NEWS_MAX_BYTES && !xml.contains("<!DOCTYPE")) { "Unexpected RSS format" }
    val reader = SAXParserFactory.newInstance().newSAXParser().xmlReader
    reader.entityResolver = org.xml.sax.EntityResolver { _, _ -> throw SAXException("External entities disabled") }
    return reader
}

internal fun parseFootballHeadlines(xml: String, source: FootballNewsSource): List<FootballHeadline> {
    val reader = mediaXmlReader(xml)
    val headlines = linkedMapOf<String, FootballHeadline>()
    reader.contentHandler = object : DefaultHandler() {
        private var depth = 0
        private var itemDepth = 0
        private var field: String? = null
        private var title = ""
        private var link = ""
        private var thumbnail: String? = null
        private var rootIsRss = false
        private val value = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            depth++
            if (depth == 1) rootIsRss = qName == "rss"
            if (rootIsRss && depth == 3 && qName == "item") {
                itemDepth = depth
                title = ""
                link = ""
                thumbnail = null
            } else if (itemDepth > 0 && depth == itemDepth + 1 && qName == "enclosure" &&
                source == FootballNewsSource.ARABIC && thumbnail == null && attributes?.getValue("type") in
                    setOf("image/jpeg", "image/png", "image/webp")) {
                thumbnail = skyNewsThumbnail(attributes?.getValue("url").orEmpty())
            } else if (itemDepth > 0 && depth == itemDepth + 1 && qName in setOf("title", "link")) {
                value.setLength(0)
                field = qName
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (field != null && value.length + length <= 4096) value.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (itemDepth > 0 && depth == itemDepth + 1 && qName == field) {
                if (field == "title") title = value.toString().trim().replace(Regex("\\s+"), " ").take(240)
                if (field == "link") link = value.toString().trim()
                field = null
            } else if (depth == itemDepth && qName == "item") {
                val safeLink = source.articleUrl(link)
                if (title.isNotBlank() && safeLink != null && headlines.size < 24) {
                    val key = safeLink.substringBefore('?').substringBefore('#')
                    if (key !in headlines) headlines[key] = FootballHeadline(title, safeLink, thumbnail)
                }
                itemDepth = 0
            }
            depth--
        }

        override fun endDocument() {
            if (!rootIsRss) throw SAXException("Not an RSS feed")
        }
    }
    reader.parse(InputSource(StringReader(xml)))
    return headlines.values.toList()
}

internal fun fetchPublicMediaXml(feed: String): String {
    val connection = URL(feed).openConnection() as HttpsURLConnection
    connection.instanceFollowRedirects = false
    connection.connectTimeout = 4500
    connection.readTimeout = 5500
    connection.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
    try {
        if (connection.responseCode != 200) throw java.io.IOException("RSS unavailable")
        return connection.inputStream.use(::readFootballNewsBody)
    } finally {
        connection.disconnect()
    }
}

internal fun fetchFootballHeadlines(source: FootballNewsSource): List<FootballHeadline> =
    parseFootballHeadlines(fetchPublicMediaXml(source.feed), source)
