package com.tayyab.scraping.capture

import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Reads the text of a public LinkedIn post from its share link. */
object PostFetcher {

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    fun fetch(link: String): String? = try {
        var url = link
        var html: String? = null
        repeat(5) {
            if (html != null) return@repeat
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 12000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrBlank()) return null
                url = URL(URL(url), loc).toString()
            } else if (code in 200..299) {
                html = c.inputStream.bufferedReader().use { it.readText() }
            } else {
                c.disconnect()
                return null
            }
        }
        html?.let { extract(it) }
    } catch (_: Exception) {
        null
    }

    private fun extract(html: String): String? {
        // 1) Structured data: full post body
        Regex("""<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(html).forEach { m ->
                val body = runCatching {
                    val raw = m.groupValues[1].trim()
                    if (raw.startsWith("[")) findBody(JSONArray(raw)) else findBody(JSONObject(raw))
                }.getOrNull()
                if (!body.isNullOrBlank() && body.length > 20) return clean(body)
            }
        // 2) Post text block in the public page
        Regex("""data-test-id="main-feed-activity-card__commentary"[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)?.let { if (it.isNotBlank()) return clean(it) }
        // 3) Meta description
        listOf(
            """<meta[^>]*property="og:description"[^>]*content="([^"]*)"""",
            """<meta[^>]*name="description"[^>]*content="([^"]*)"""",
        ).forEach { p ->
            Regex(p).find(html)?.groupValues?.get(1)?.let { if (it.length > 20) return clean(it) }
        }
        return null
    }

    private fun findBody(any: Any?): String? = when (any) {
        is JSONObject -> {
            listOf("articleBody", "text", "commentary").firstNotNullOfOrNull { k ->
                any.optString(k).takeIf { it.length > 20 }
            } ?: any.keys().asSequence().firstNotNullOfOrNull { findBody(any.opt(it)) }
        }
        is JSONArray -> (0 until any.length()).firstNotNullOfOrNull { findBody(any.opt(it)) }
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun clean(s: String): String {
        val withBreaks = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
        val text = Html.fromHtml(withBreaks, Html.FROM_HTML_MODE_LEGACY).toString()
        return text.replace(' ', ' ').lines().joinToString("\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
