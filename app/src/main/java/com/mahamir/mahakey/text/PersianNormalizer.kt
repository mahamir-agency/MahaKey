package com.mahamir.mahakey.text

/**
 * Persian/Arabic text normalization for recognized speech and typed text.
 * Pure Kotlin (JVM testable). Rules are conservative: names, numbers and
 * technical terms keep their content; only presentation forms are corrected.
 */
object PersianNormalizer {
    private const val ZWNJ = '\u200C'
    const val PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
    const val LATIN_DIGITS = "0123456789"

    private val PERSIAN_LETTER = Regex("[\u0600-\u06FF]")

    fun hasPersian(s: String): Boolean = PERSIAN_LETTER.containsMatchIn(s)

    fun toPersianDigits(s: String): String = buildString {
        for (ch in s) {
            when {
                ch in '0'..'9' -> append(PERSIAN_DIGITS[ch - '0'])
                ch in '\u0660'..'\u0669' -> append(PERSIAN_DIGITS[ch - '\u0660'])
                ch in '\u06F0'..'\u06F9' -> append(ch)
                else -> append(ch)
            }
        }
    }

    fun toLatinDigits(s: String): String = buildString {
        for (ch in s) {
            when {
                ch in '0'..'9' -> append(ch)
                ch in '\u06F0'..'\u06F9' -> append(LATIN_DIGITS[ch - '\u06F0'])
                ch in '\u0660'..'\u0669' -> append(LATIN_DIGITS[ch - '\u0660'])
                else -> append(ch)
            }
        }
    }

    /**
     * Presentation normalization:
     *  - Arabic Yeh (ي/ى) -> Persian Yeh (ی), Arabic Kaf (ك) -> Persian Kaf (ک)
     *  - Teh Marbuta (ة) -> Heh (ه), Heh with Yeh above (ۀ) kept
     *  - removes tatweel and Arabic harakat (diacritics)
     *  - removes spaces around ZWNJ, collapses repeated spaces
     *  - removes spaces before Persian/ASCII punctuation: ، ؛ ؟ ! . : , ;
     *  - optionally converts digits to Persian digits
     */
    fun normalize(input: String, persianDigits: Boolean = false): String {
        var s = input
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '\u064A', '\u0649' -> sb.append('\u06CC')       // ي / ى -> ی
                '\u0643' -> sb.append('\u06A9')                  // ك -> ک
                '\u0629' -> sb.append('\u0647')                  // ة -> ه
                '\u0640' -> { /* tatweel: drop */ }
                '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652' -> { /* harakat: drop */ }
                else -> sb.append(ch)
            }
        }
        s = sb.toString()
        s = s.replace(Regex("\\s*$ZWNJ\\s*"), ZWNJ.toString())
        s = s.replace(Regex("[\\u0640 ]+"), " ")
        s = s.replace(Regex("\\s+([،؛؟!.,:;])"), "$1")
        s = s.replace(Regex("([،؛؟!.,:;])(\\S)"), "$1 $2")
        // keep sequences like "..." or "؟!" intact
        s = s.replace(Regex("(?<=[.!?])\\s(?=[.!?])"), "")
        s = s.replace(Regex(" {2,}"), " ")
        if (persianDigits) s = toPersianDigits(s)
        return s.trim()
    }

    /**
     * Safe half-space (ZWNJ) rules for Persian:
     *  - verbal prefix می / نمی before a word: "می روم" -> "می‌روم"
     *  - plural / comparative suffixes written apart: "کتاب ها" -> "کتاب‌ها"
     *  - "ه ای" -> "ه‌ای"
     * Other text is left unchanged.
     */
    fun applyHalfSpaces(input: String): String {
        var s = input
        val prefix = Regex("(^|[\\s،؛؟!.,:;(«»\"])(ن?می) ([\\u0600-\\u06FF]\\S*)")
        s = prefix.replace(s) { m -> "${m.groupValues[1]}${m.groupValues[2]}$ZWNJ${m.groupValues[3]}" }
        val suffix = Regex("([\\u0600-\\u06FF]) (ها|های|هایی|هایم|هایت|هایش|هایمان|هایتان|هایشان|تر|ترین)(?=\\s|$|[،؛؟!.,:;)»\"])")
        s = suffix.replace(s) { m -> "${m.groupValues[1]}$ZWNJ${m.groupValues[2]}" }
        val heYeh = Regex("(ه) (ای)(?=\\s|$|[،؛؟!.,:;)»\"])")
        s = heYeh.replace(s) { m -> "${m.groupValues[1]}$ZWNJ${m.groupValues[2]}" }
        return s
    }
}
