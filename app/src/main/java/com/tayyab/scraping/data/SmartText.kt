package com.tayyab.scraping.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Things found inside a capture that you can act on with one tap. */
data class Extracted(
    val emails: List<String>,
    val phones: List<String>,
    val links: List<String>,
    val hashtags: List<String>,
    val mentions: List<String>,
) {
    val isEmpty get() = emails.isEmpty() && phones.isEmpty() && links.isEmpty() && hashtags.isEmpty() && mentions.isEmpty()
}

object SmartText {

    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val phone = Regex("""(?<![\w/])(\+?\d[\d\s-]{8,16}\d)(?![\w/])""")
    private val hashtag = Regex("""(?<![\w#])#([A-Za-z][\w]{1,40})""")
    private val mention = Regex("""(?<![\w@.])@([A-Za-z][\w.]{2,30})""")

    fun extract(text: String, link: String = ""): Extracted {
        val emails = email.findAll(text).map { it.value.trimEnd('.') }.distinct().toList()
        val textNoMail = email.replace(text, " ")
        val phones = phone.findAll(textNoMail).map { it.groupValues[1].trim() }
            .filter { p -> p.count { it.isDigit() } in 10..15 }
            .distinct().toList()
        val links = (LinkTools.find(text).map { LinkTools.normalizeUrl(it) } +
            listOfNotNull(link.takeIf { it.isNotBlank() })).distinct()
        val tags = hashtag.findAll(text).map { "#" + it.groupValues[1] }.distinctBy { it.lowercase() }.toList()
        val mentions = mention.findAll(textNoMail).map { "@" + it.groupValues[1] }.distinct().toList()
        return Extracted(emails, phones, links, tags, mentions)
    }

    /** Pakistani and international numbers to wa.me format. */
    fun whatsappNumber(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (d.startsWith("00")) d = d.drop(2)
        if (d.startsWith("03") && d.length == 11) d = "92" + d.drop(1)
        return d
    }

    private val rules: List<Pair<String, List<String>>> = listOf(
        "Jobs" to listOf(
            "hiring", "we are hiring", "we're hiring", "job opening", "vacancy", "vacancies", "apply now",
            "send your cv", "send cv", "resume", "position", "job", "recruit", "career", "internship",
            "looking for a", "join our team", "opportunity", "salary", "candidates",
        ),
        "Articles" to listOf(
            "how to", "tips", "lessons", "guide", "steps", "learn", "framework", "strategy", "insight",
            "mistakes", "habits", "productivity", "leadership", "here's what", "thread", "explained",
            "case study", "research", "read more", "article", "newsletter",
        ),
        "Business" to listOf(
            "price", "offer", "sale", "discount", "deal", "order", "wholesale", "supplier", "pkr", "rs.",
            "revenue", "profit", "startup", "funding", "client", "customer", "marketing", "sales", "ecommerce",
            "business", "invest",
        ),
        "News" to listOf(
            "announced", "announces", "breaking", "report", "launched", "launches", "according to",
            "government", "today", "update", "acquired", "acquisition", "released",
        ),
        "Ideas" to listOf(
            "quote", "remember", "success is", "never", "always", "dream", "motivation", "mindset", "life",
        ),
    )

    fun categorize(text: String, link: String = ""): String {
        val t = text.lowercase()
        if (t.isBlank()) return if (link.contains("/pulse/", true)) "Articles" else "Other"
        if (link.contains("/pulse/", true) || link.contains("/newsletters/", true)) return "Articles"
        val scores = rules.associate { (cat, words) -> cat to words.count { t.contains(it) } }.toMutableMap()
        val ex = extract(text)
        if ((ex.emails.isNotEmpty() || ex.phones.isNotEmpty()) && text.length < 400) {
            scores["Contacts"] = (scores["Contacts"] ?: 0) + 3
        }
        if (text.length > 700) scores["Articles"] = (scores["Articles"] ?: 0) + 1
        val best = scores.maxByOrNull { it.value }
        return when {
            best != null && best.value > 0 -> best.key
            text.length < 220 -> "Ideas"
            text.length > 500 -> "Articles"
            else -> "Other"
        }
    }
}

/** Built-in categories plus the user's own. */
object Categories {
    val builtIn = listOf("Articles", "Jobs", "Contacts", "Ideas", "Business", "News", "Other")

    private var sp: SharedPreferences? = null
    private val _custom = MutableStateFlow<List<String>>(emptyList())
    val custom: StateFlow<List<String>> = _custom

    fun init(context: Context) {
        if (sp != null) return
        sp = context.applicationContext.getSharedPreferences("scraping", Context.MODE_PRIVATE)
        _custom.value = sp?.getString("custom_categories", "")
            ?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    }

    fun all(): List<String> = builtIn.dropLast(1) + _custom.value + "Other"

    fun add(name: String): Boolean {
        val n = name.trim().replaceFirstChar { it.uppercase() }
        if (n.isEmpty() || all().any { it.equals(n, true) }) return false
        save(_custom.value + n)
        return true
    }

    fun remove(name: String) {
        save(_custom.value.filterNot { it == name })
        ClipStore.moveCategory(name, "Other")
    }

    private fun save(list: List<String>) {
        _custom.value = list
        sp?.edit()?.putString("custom_categories", list.joinToString("\n"))?.apply()
    }
}
