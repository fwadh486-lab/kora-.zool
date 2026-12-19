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

internal data class FootballHeadline(val title: String, val url: String)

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

internal fun parseFootballHeadlines(xml: String, source: FootballNewsSource): List<FootballHeadline> {
    require(xml.length <= FOOTBALL_NEWS_MAX_BYTES && !xml.contains("<!DOCTYPE")) { "Unexpected RSS format" }
    val reader = SAXParserFactory.newInstance().newSAXParser().xmlReader
    reader.entityResolver = org.xml.sax.EntityResolver { _, _ -> throw SAXException("External entities disabled") }
    val headlines = linkedMapOf<String, FootballHeadline>()
    reader.contentHandler = object : DefaultHandler() {
        private var depth = 0
        private var itemDepth = 0
        private var field: String? = null
        private var title = ""
        private var link = ""
        private var rootIsRss = false
        private val value = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            depth++
            if (depth == 1) rootIsRss = qName == "rss"
            if (rootIsRss && depth == 3 && qName == "item") {
                itemDepth = depth
                title = ""
                link = ""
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
                    if (key !in headlines) headlines[key] = FootballHeadline(title, safeLink)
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

internal fun fetchFootballHeadlines(source: FootballNewsSource): List<FootballHeadline> {
    val connection = URL(source.feed).openConnection() as HttpsURLConnection
    connection.instanceFollowRedirects = false
    connection.connectTimeout = 4500
    connection.readTimeout = 5500
    connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
    try {
        if (connection.responseCode != 200) throw java.io.IOException("RSS unavailable")
        return connection.inputStream.use { parseFootballHeadlines(readFootballNewsBody(it), source) }
    } finally {
        connection.disconnect()
    }
}
