package com.mahamir.mahakey.text

/** Pure text algorithms (JVM testable, no Android imports). */
object TextCore {
    /** Splits the text before the cursor into (wordPrefix, wordStartIndex). */
    fun currentWordPrefix(beforeCursor: String): String {
        val n = beforeCursor.length
        var i = n
        while (i > 0) {
            val ch = beforeCursor[i - 1]
            if (ch == '\u200C' || ch.isLetterOrDigit()) i-- else break
        }
        return beforeCursor.substring(i)
    }

    /** Damerau-Levenshtein distance, capped at `limit + 1` for speed. */
    fun editDistance(a: String, b: String, limit: Int = 2): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        val n = a.length
        val m = b.length
        var prev2 = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, prev2[j - 2] + 1)
                }
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev2; prev2 = prev; prev = cur; cur = tmp
        }
        return prev[m]
    }

    /**
     * Prefix suggestions from a frequency-ordered word list.
     * Persian lookup is normalization-insensitive (Arabic yeh/kaf).
     */
    fun suggest(words: List<String>, prefixRaw: String, limit: Int = 3): List<String> {
        if (prefixRaw.isEmpty()) return emptyList()
        val prefix = PersianNormalizer.normalize(prefixRaw)
        val out = ArrayList<String>(limit)
        for (w in words) {
            val nw = PersianNormalizer.normalize(w)
            if (nw.startsWith(prefix, ignoreCase = true) && nw != prefix) {
                out.add(w)
                if (out.size >= limit) break
            }
        }
        return out
    }

    /** Returns a correction candidate (edit distance 1, longer words only) or null. */
    fun correct(words: List<String>, wordRaw: String): String? {
        if (wordRaw.length < 3) return null
        val word = PersianNormalizer.normalize(wordRaw)
        var best: String? = null
        var bestD = 2
        for (w in words) {
            val nw = PersianNormalizer.normalize(w)
            if (nw == word) return null // already a known word
            if (kotlin.math.abs(nw.length - word.length) > 1) continue
            val d = editDistance(nw, word, 1)
            if (d < bestD) {
                bestD = d
                best = w
            }
        }
        return best
    }
}
