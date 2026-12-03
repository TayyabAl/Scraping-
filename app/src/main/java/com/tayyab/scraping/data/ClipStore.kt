package com.tayyab.scraping.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Clip(
    val id: Long,
    val text: String,
    val link: String,
    val source: String,
    val note: String,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val category: String = "",
    /** 0 none, 1 low, 2 medium, 3 high */
    val priority: Int = 0,
    /** Follow-up reminder time, 0 = none */
    val remindAt: Long = 0,
) {
    val isLinkedIn: Boolean
        get() = source.contains("linkedin", true) || link.contains("linkedin.com", true) || link.contains("lnkd.in", true)

    /** Text + share link, ready for clipboard or share sheet. */
    fun combined(includeLink: Boolean = true): String = buildString {
        append(text.trim())
        if (includeLink && link.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(link.trim())
        }
    }

    val title: String
        get() = when {
            text.isNotBlank() -> text
            link.isNotBlank() -> if (isLinkedIn) "LinkedIn post link" else "Saved link"
            else -> "Empty capture"
        }
}

enum class CaptureResult { SAVED, LINK_ATTACHED, ALREADY_SAVED, EMPTY }

object LinkTools {
    private val urlRegex = Regex("""(?i)\b(?:https?://|www\.|lnkd\.in/)[^\s<>"']+""")
    private val shareBlurb = Regex("""(?i)(check out|see|view|read|shared|posted|this post|on linkedin|via linkedin)""")

    fun find(text: String): List<String> =
        urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']', '!', '?', ';', ':') }.toList()

    fun normalizeUrl(url: String): String =
        if (url.startsWith("http", true)) url else "https://$url"

    /** Splits shared text into (body, link, blurb). LinkedIn share text is usually a short blurb + URL. */
    fun split(input: String): Triple<String, String, String> {
        val links = find(input)
        val link = links.firstOrNull { it.contains("linkedin", true) || it.contains("lnkd.in", true) }
            ?: links.firstOrNull().orEmpty()
        var body = input
        if (link.isNotEmpty()) body = body.replace(link, " ")
        body = body.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()
        body = body.trimEnd(':', '-', '|').trim()
        var blurb = ""
        if (link.isNotEmpty() && body.length < 90 && shareBlurb.containsMatchIn(body)) {
            blurb = body
            body = ""
        }
        return Triple(body, if (link.isEmpty()) "" else normalizeUrl(link), blurb)
    }

    fun pretty(url: String): String =
        url.removePrefix("https://").removePrefix("http://").removePrefix("www.").let {
            if (it.length > 46) it.take(44) + "..." else it
        }
}

object ClipStore {
    private const val FILE_NAME = "clips.json"
    /** A link shared within this window is attached to the last text saved without a link. */
    const val MERGE_WINDOW_MS = 10 * 60 * 1000L

    private var file: File? = null
    private val _clips = MutableStateFlow<List<Clip>>(emptyList())
    val clips: StateFlow<List<Clip>> = _clips

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, FILE_NAME)
        file = f
        _clips.value = sort(read(f))
    }

    private fun norm(s: String) = s.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun sort(list: List<Clip>) =
        list.sortedWith(compareByDescending<Clip> { it.pinned }.thenByDescending { it.updatedAt })

    @Synchronized
    fun capture(raw: String?, source: String): Pair<CaptureResult, Clip?> {
        val input = raw?.trim().orEmpty()
        if (input.isEmpty()) return CaptureResult.EMPTY to null
        val now = System.currentTimeMillis()
        val (body, link, blurb) = LinkTools.split(input)
        val src = if (link.contains("linkedin", true) || link.contains("lnkd.in", true)) "LinkedIn" else source
        val list = _clips.value

        if (body.isEmpty() && link.isNotEmpty()) {
            list.firstOrNull { it.link.equals(link, true) }?.let {
                val upd = it.copy(updatedAt = now)
                put(upd)
                return CaptureResult.ALREADY_SAVED to upd
            }
            val target = list
                .filter { it.link.isBlank() && it.text.isNotBlank() && now - it.createdAt < MERGE_WINDOW_MS }
                .maxByOrNull { it.createdAt }
            if (target != null) {
                val upd = target.copy(
                    link = link,
                    source = if (src == "LinkedIn") "LinkedIn" else target.source,
                    note = target.note.ifBlank { blurb },
                    updatedAt = now,
                )
                put(upd)
                return CaptureResult.LINK_ATTACHED to upd
            }
        }

        if (body.isNotEmpty()) {
            val key = norm(body)
            list.firstOrNull { norm(it.text) == key }?.let { ex ->
                val addLink = ex.link.isBlank() && link.isNotEmpty()
                val upd = ex.copy(link = if (addLink) link else ex.link, updatedAt = now)
                put(upd)
                return (if (addLink) CaptureResult.LINK_ATTACHED else CaptureResult.ALREADY_SAVED) to upd
            }
        }

        val clip = Clip(
            id = now,
            text = body,
            link = link,
            source = src,
            note = blurb,
            pinned = false,
            createdAt = now,
            updatedAt = now,
            category = SmartText.categorize(body, link),
        )
        commit(listOf(clip) + list)
        return CaptureResult.SAVED to clip
    }

    fun get(id: Long): Clip? = _clips.value.firstOrNull { it.id == id }

    @Synchronized
    fun put(clip: Clip) {
        val list = _clips.value
        commit(if (list.any { it.id == clip.id }) list.map { if (it.id == clip.id) clip else it } else listOf(clip) + list)
    }

    @Synchronized
    fun update(id: Long, text: String, link: String, note: String) {
        val c = get(id) ?: return
        val l = link.trim().let { if (it.isEmpty()) "" else LinkTools.normalizeUrl(it) }
        put(
            c.copy(
                text = text.trim(), link = l, note = note.trim(), updatedAt = System.currentTimeMillis(),
                category = c.category.ifBlank { SmartText.categorize(text, l) },
            )
        )
    }

    @Synchronized
    fun setCategory(id: Long, category: String) {
        val c = get(id) ?: return
        put(c.copy(category = category))
    }

    @Synchronized
    fun setPriority(id: Long, priority: Int) {
        val c = get(id) ?: return
        put(c.copy(priority = priority.coerceIn(0, 3)))
    }

    @Synchronized
    fun setReminder(id: Long, at: Long) {
        val c = get(id) ?: return
        put(c.copy(remindAt = at))
    }

    /** Renames or removes (newName = "Other") a category on every clip. */
    @Synchronized
    fun moveCategory(from: String, to: String) {
        commit(_clips.value.map { if (it.category == from) it.copy(category = to) else it })
    }

    @Synchronized
    fun togglePin(id: Long) {
        val c = get(id) ?: return
        put(c.copy(pinned = !c.pinned))
    }

    @Synchronized
    fun delete(id: Long) = commit(_clips.value.filterNot { it.id == id })

    @Synchronized
    fun clearAll() = commit(emptyList())

    private fun commit(list: List<Clip>) {
        val sorted = sort(list)
        _clips.value = sorted
        file?.let { write(it, sorted) }
    }

    private fun read(f: File): List<Clip> = try {
        if (!f.exists()) emptyList() else {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Clip(
                    id = o.getLong("id"),
                    text = o.optString("text"),
                    link = o.optString("link"),
                    source = o.optString("source", "Clipboard"),
                    note = o.optString("note"),
                    pinned = o.optBoolean("pinned"),
                    createdAt = o.optLong("createdAt"),
                    updatedAt = o.optLong("updatedAt", o.optLong("createdAt")),
                    category = o.optString("category").ifBlank {
                        SmartText.categorize(o.optString("text"), o.optString("link"))
                    },
                    priority = o.optInt("priority"),
                    remindAt = o.optLong("remindAt"),
                )
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun write(f: File, list: List<Clip>) {
        try {
            val arr = JSONArray()
            list.forEach { c ->
                arr.put(
                    JSONObject()
                        .put("id", c.id).put("text", c.text).put("link", c.link)
                        .put("source", c.source).put("note", c.note).put("pinned", c.pinned)
                        .put("createdAt", c.createdAt).put("updatedAt", c.updatedAt)
                        .put("category", c.category).put("priority", c.priority).put("remindAt", c.remindAt)
                )
            }
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
    }
}
