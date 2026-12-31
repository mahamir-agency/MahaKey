package com.mahamir.mahakey.clipboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ClipItem(
    val id: Long,
    val text: String,
    val timeMs: Long,
    val pinned: Boolean
)

/** Pure rules that keep clipboard history small and free of obvious secrets. */
object ClipRules {
    const val MAX_TEXT_LENGTH = 50_000
    const val MAX_UNPINNED = 30
    const val MAX_TOTAL = 60

    /** Pure 4-8 digit verification codes are never stored. */
    fun looksSensitive(text: String): Boolean {
        val t = text.trim()
        return t.length in 4..8 && t.all { it.isDigit() }
    }

    /** Returns the text to store, or null when it must not be stored. */
    fun normalize(raw: String): String? {
        if (raw.isBlank()) return null
        if (looksSensitive(raw)) return null
        return if (raw.length > MAX_TEXT_LENGTH) raw.substring(0, MAX_TEXT_LENGTH) else raw
    }

    /** Pinned first (newest pinned first), then the rest, newest first. */
    fun sorted(items: List<ClipItem>): List<ClipItem> =
        items.sortedWith(compareByDescending<ClipItem> { it.pinned }.thenByDescending { it.timeMs })

    /** Applies limits: keeps pinned items, trims unpinned items to [MAX_UNPINNED]. */
    fun limited(items: List<ClipItem>): List<ClipItem> {
        val ordered = sorted(items)
        val pinned = ordered.filter { it.pinned }.take(MAX_TOTAL)
        val room = minOf(MAX_UNPINNED, MAX_TOTAL - pinned.size)
        val unpinned = ordered.filter { !it.pinned }.take(maxOf(0, room))
        return pinned + unpinned
    }
}

/**
 * Local-only clipboard history stored in the app's private SharedPreferences.
 * Nothing is uploaded, no hidden clipboard monitor is used; the IME only reads
 * the system clipboard when the keyboard appears or the clipboard panel opens.
 */
class ClipboardStore(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("mahakey_clipboard", Context.MODE_PRIVATE)

    @Synchronized
    fun items(): List<ClipItem> = ClipRules.limited(read())

    /** Adds text unless it is blank or sensitive. Returns true when accepted. */
    @Synchronized
    fun add(raw: String): Boolean {
        val text = ClipRules.normalize(raw) ?: return false
        val list = read().toMutableList()
        val existing = list.firstOrNull { it.text == text }
        if (existing != null) {
            if (!existing.pinned) {
                list.remove(existing)
                list.add(existing.copy(timeMs = System.currentTimeMillis()))
            }
        } else {
            list.add(ClipItem(nextId(list), text, System.currentTimeMillis(), false))
        }
        write(ClipRules.limited(list))
        return true
    }

    @Synchronized
    fun togglePin(id: Long) {
        write(ClipRules.limited(read().map { if (it.id == id) it.copy(pinned = !it.pinned) else it }))
    }

    @Synchronized
    fun delete(id: Long) {
        write(read().filter { it.id != id })
    }

    @Synchronized
    fun clearAll() {
        sp.edit().remove(KEY).commit()
    }

    private fun nextId(list: List<ClipItem>): Long = (list.maxOfOrNull { it.id } ?: 0L) + 1L

    private fun read(): List<ClipItem> {
        val raw = sp.getString(KEY, null) ?: return emptyList()
        val out = ArrayList<ClipItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val text = o.optString("text")
                if (text.isEmpty()) continue
                out.add(ClipItem(o.optLong("id"), text, o.optLong("time"), o.optBoolean("pinned")))
            }
        } catch (_: Exception) {
            // Corrupt history: ignore and start clean.
        }
        return out
    }

    private fun write(list: List<ClipItem>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("text", c.text)
                put("time", c.timeMs)
                put("pinned", c.pinned)
            })
        }
        sp.edit().putString(KEY, arr.toString()).commit()
    }

    companion object {
        private const val KEY = "items"
    }
}
