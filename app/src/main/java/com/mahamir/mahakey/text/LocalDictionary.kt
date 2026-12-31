package com.mahamir.mahakey.text

import android.content.Context
import android.content.SharedPreferences
import com.mahamir.mahakey.settings.Prefs

/**
 * Local word list + optional on-device learning.
 * Bundled words are frequency-ordered short lists (assets/dict). Learned words
 * are stored in a private SharedPreferences file and never leave the device.
 */
class LocalDictionary(private val context: Context, private val prefs: Prefs) {
    private val bundled: Map<String, List<String>> by lazy {
        mapOf(
            "en" to loadAsset("dict/en.txt"),
            "fa" to loadAsset("dict/fa.txt")
        )
    }
    private val userSp: SharedPreferences =
        context.applicationContext.getSharedPreferences("mahakey_userdict", Context.MODE_PRIVATE)

    private fun loadAsset(path: String): List<String> = try {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun userWords(lang: String): List<String> =
        (userSp.getStringSet(lang, emptySet()) ?: emptySet()).toList()

    fun suggestions(prefix: String, lang: String, limit: Int = 3): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val learned = userWords(lang)
        val out = LinkedHashSet<String>()
        out.addAll(TextCore.suggest(learned, prefix, limit))
        if (out.size < limit) out.addAll(TextCore.suggest(bundled[lang] ?: emptyList(), prefix, limit))
        if (out.size < limit && prefs.spellingEnabled && prefix.length >= 5) {
            val c = TextCore.correct(learned + (bundled[lang] ?: emptyList()), prefix)
            if (c != null) out.add(c)
        }
        return out.toList().take(limit)
    }

    /** Called only when the user enabled learning and the field is not sensitive. */
    fun learn(wordRaw: String, lang: String) {
        if (!prefs.learningEnabled) return
        val word = PersianNormalizer.normalize(wordRaw).trim('\u200C', ' ')
        if (word.length < 2 || word.length > 32) return
        if (!word.all { it.isLetter() || it == '\u200C' || it == '-' || it == '\'' }) return
        val s = (userSp.getStringSet(lang, emptySet()) ?: emptySet()).toMutableSet()
        if (s.size >= 1000) return
        if (s.add(word)) userSp.edit().putStringSet(lang, s).commit()
    }

    fun userWordCount(lang: String): Int = userWords(lang).size
}
