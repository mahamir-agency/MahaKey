package com.mahamir.mahakey.ui

enum class KeyCode {
    CHAR, SHIFT, BACKSPACE, ENTER, SPACE, NUMBERS, SYMBOLS, NUMERIC, ABC, LANG, MIC, EMOJI, SETTINGS
}

data class KeySpec(
    val label: String,
    val output: String = label,
    val code: KeyCode = KeyCode.CHAR,
    val alt: List<String> = emptyList(),
    val weight: Float = 1f
)

class KeyboardLayout(
    val id: String,
    val rtl: Boolean,
    val rows: List<List<KeySpec>>
) {
    val flatKeys: List<KeySpec> get() = rows.flatten()
}

/**
 * Built-in layouts. The microphone lives in the top toolbar, not in the key
 * rows; every letter layout has a visible language key next to "?123".
 *
 * Page set (all 4 rows high so the keyboard does not jump between pages):
 *   letters  - active language (en, fa, es, fr, pt, ru, ar, hi)
 *   num      - "?123": digits 0-9 and common punctuation / symbols
 *   sym      - "=+#": extra symbols, math, currency, programming characters
 *   numeric  - number pad, selected automatically for number / date fields
 *   phone    - phone pad, selected automatically for phone-number fields
 *   emoji    - emoji grid
 */
object Layouts {
    private fun ch(label: String, vararg alt: String, weight: Float = 1f) =
        KeySpec(label = label, output = label, code = KeyCode.CHAR, alt = alt.toList(), weight = weight)

    /** Letter key; [alts] is a string of alternative characters, [digit] an optional digit. */
    private fun lit(label: String, alts: String = "", digit: String? = null, weight: Float = 1f): KeySpec {
        val a = ArrayList<String>()
        if (digit != null) a.add(digit)
        for (c in alts) a.add(c.toString())
        return KeySpec(label = label, output = label, code = KeyCode.CHAR, alt = a, weight = weight)
    }

    private fun fn(label: String, code: KeyCode, weight: Float = 1f) =
        KeySpec(label = label, output = "", code = code, alt = emptyList(), weight = weight)

    private fun shiftKey() = fn("", KeyCode.SHIFT, 1.4f)
    private fun backspaceKey() = fn("", KeyCode.BACKSPACE, 1.5f)

    private fun latinRow(chars: String, digits: String? = null, alts: Map<Char, String> = emptyMap()): List<KeySpec> =
        chars.mapIndexed { i, c ->
            lit(c.toString(), alts[c] ?: "", if (digits != null && chars.length == 10) digits[i].toString() else null)
        }

    private fun bottomRow(rtl: Boolean, comma: String = ",", commaAlt: String = ";", dot: String = ".", dotAlt: String = "!"): List<KeySpec> = listOf(
        fn("?123", KeyCode.NUMBERS, 1.3f),
        fn("lang", KeyCode.LANG, 1.2f),
        ch(comma, commaAlt).copy(weight = 0.9f),
        fn("space", KeyCode.SPACE, 3.4f),
        ch(dot, dotAlt).copy(weight = 0.9f),
        fn("enter", KeyCode.ENTER, 1.45f)
    )

    val ENGLISH: KeyboardLayout = KeyboardLayout(
        id = "en",
        rtl = false,
        rows = listOf(
            latinRow("qwertyuiop", "1234567890"),
            listOf(
                ch("a", "@"), ch("s", "#"), ch("d", "$"), ch("f", "%"), ch("g", "&"),
                ch("h", "-"), ch("j", "+"), ch("k", "("), ch("l", ")")
            ),
            listOf(
                shiftKey(), ch("z", "*"), ch("x", "\""), ch("c", "'"), ch("v", ":"),
                ch("b", ";"), ch("n", "/"), ch("m", "?"), backspaceKey()
            ),
            bottomRow(false)
        )
    )

    /** Standard Persian (Farsi) keyboard layout, RTL. */
    val PERSIAN: KeyboardLayout = KeyboardLayout(
        id = "fa",
        rtl = true,
        rows = listOf(
            listOf(
                ch("ض", "1"), ch("ص", "2"), ch("ث", "3"), ch("ق", "4"), ch("ف", "5"),
                ch("غ", "6"), ch("ع", "7"), ch("ه", "8", "ة", "ۀ"), ch("خ", "9"),
                ch("ح", "0"), ch("ج", "«"), ch("چ")
            ),
            listOf(
                ch("ش"), ch("س"), ch("ی", "ي", "ئ"), ch("ب"), ch("ل"),
                ch("ا", "آ", "أ", "إ"), ch("ت"), ch("ن"), ch("م"), ch("ک", "ك")
            ),
            listOf(
                shiftKey(), ch("ظ"), ch("ط"), ch("ز"), ch("ر"), ch("ذ"),
                ch("د"), ch("پ"), ch("و", "ؤ", "ژ"), ch("گ"), backspaceKey()
            ),
            bottomRow(true, comma = "،", commaAlt = "؛", dot = ".", dotAlt = "!")
        )
    )

    /** Spanish QWERTY with ñ and accented vowels on long-press. */
    val SPANISH: KeyboardLayout = KeyboardLayout(
        id = "es",
        rtl = false,
        rows = listOf(
            latinRow("qwertyuiop", "1234567890"),
            latinRow(
                "asdfghjklñ", alts = mapOf(
                    'a' to "áàâä", 'e' to "éèêë", 'i' to "íìîï", 'o' to "óòôö", 'u' to "úùûü",
                    'n' to "ñ", 'c' to "ç"
                )
            ).map { if (it.label == "s") it.copy(alt = listOf("#")) else it },
            listOf(shiftKey()) + latinRow("zxcvbnm", alts = mapOf('c' to "ç", 'n' to "ñ")) + listOf(backspaceKey()),
            bottomRow(false, commaAlt = ";", dotAlt = "…")
        )
    )

    /** French AZERTY. */
    val FRENCH: KeyboardLayout = KeyboardLayout(
        id = "fr",
        rtl = false,
        rows = listOf(
            listOf(
                lit("a", "àâäæ", "1"), lit("z", "", "2"), lit("e", "éèêë", "3"), lit("r", "", "4"),
                lit("t", "", "5"), lit("y", "ÿ", "6"), lit("u", "ùûü", "7"), lit("i", "îï", "8"),
                lit("o", "ôöœ", "9"), lit("p", "", "0")
            ),
            latinRow("qsdfghjklm", alts = mapOf('c' to "ç")),
            listOf(shiftKey()) + latinRow("wxcvbn") + listOf(ch("'", "’"), backspaceKey()),
            bottomRow(false, commaAlt = ";", dotAlt = "…")
        )
    )

    /** Portuguese QWERTY with ç and tilde vowels on long-press. */
    val PORTUGUESE: KeyboardLayout = KeyboardLayout(
        id = "pt",
        rtl = false,
        rows = listOf(
            latinRow("qwertyuiop", "1234567890"),
            latinRow(
                "asdfghjklç", alts = mapOf(
                    'a' to "áàâã", 'e' to "éê", 'i' to "í", 'o' to "óôõ", 'u' to "ú", 'c' to "ç"
                )
            ),
            listOf(shiftKey()) + latinRow("zxcvbnm") + listOf(backspaceKey()),
            bottomRow(false, commaAlt = ";", dotAlt = "…")
        )
    )

    /** Russian ЙЦУКЕН. */
    val RUSSIAN: KeyboardLayout = KeyboardLayout(
        id = "ru",
        rtl = false,
        rows = listOf(
            listOf(
                ch("й", "1"), ch("ц", "2"), ch("у", "3"), ch("к", "4"), ch("е", "5"),
                ch("н", "6"), ch("г", "7"), ch("ш", "8"), ch("щ", "9"), ch("з", "0"), ch("х")
            ),
            listOf(
                ch("ф"), ch("ы"), ch("в"), ch("а"), ch("п"), ch("р"), ch("о"), ch("л"), ch("д"), ch("ж"), ch("э")
            ),
            listOf(
                shiftKey(), ch("я"), ch("ч"), ch("с"), ch("м"), ch("и"), ch("т"), ch("ь"), ch("б"), ch("ю"),
                backspaceKey()
            ),
            bottomRow(false, comma = ",", commaAlt = ";", dot = ".", dotAlt = "!")
        )
    )

    /** Standard Arabic keyboard, RTL. */
    val ARABIC: KeyboardLayout = KeyboardLayout(
        id = "ar",
        rtl = true,
        rows = listOf(
            listOf(
                ch("ض", "1"), ch("ص", "2"), ch("ث", "3"), ch("ق", "4"), ch("ف", "5"),
                ch("غ", "6"), ch("ع", "7"), ch("ه", "8", "ة"), ch("خ", "9"), ch("ح", "0"), ch("ج")
            ),
            listOf(
                ch("ش"), ch("س"), ch("ي", "ى", "ئ"), ch("ب"), ch("ل"), ch("ا", "آ", "أ", "إ"),
                ch("ت"), ch("ن"), ch("م"), ch("ك")
            ),
            listOf(
                shiftKey(), ch("ظ"), ch("ط"), ch("ذ"), ch("د"), ch("ز"), ch("ر"), ch("و", "ؤ"),
                ch("ة"), ch("ى"), ch("ء"), backspaceKey()
            ),
            bottomRow(true, comma = "،", commaAlt = "؛", dot = ".", dotAlt = "؟")
        )
    )

    /**
     * Hindi Devanagari keyboard. Vowels carry their matras on long-press;
     * consonants carry the aspirated letter (क -> ख, ग -> घ, ...) on long-press.
     */
    val HINDI: KeyboardLayout = KeyboardLayout(
        id = "hi",
        rtl = false,
        rows = listOf(
            listOf(
                ch("अ", "ा"), ch("आ", "ा"), ch("इ", "ि"), ch("ई", "ी"), ch("उ", "ु"),
                ch("ऊ", "ू"), ch("ए", "े"), ch("ऐ", "ै"), ch("ओ", "ो"), ch("औ", "ौ")
            ),
            listOf(
                ch("क", "ख"), ch("ग", "घ"), ch("च", "छ"), ch("ज", "झ"), ch("ट", "ठ"), ch("ड", "ढ"),
                ch("ण", "ङ"), ch("त", "थ"), ch("द", "ध"), ch("न", "ञ"), ch("प", "फ"), ch("ब", "भ")
            ),
            listOf(
                shiftKey(), ch("य"), ch("र"), ch("ल"), ch("व"), ch("श"), ch("ष"), ch("स"),
                ch("ह"), ch("म"), ch("्", "ं"), backspaceKey()
            ),
            bottomRow(false, commaAlt = ";", dotAlt = "!")
        )
    )

    private val numbersTop = listOf(
        ch("1", "!"), ch("2", "@"), ch("3", "#"), ch("4", "$"), ch("5", "%"),
        ch("6", "^"), ch("7", "&"), ch("8", "*"), ch("9", "("), ch("0", ")")
    )

    /** Page 2 ("?123"): digits and the most used punctuation and symbols. */
    val NUMBERS: KeyboardLayout = KeyboardLayout(
        id = "num",
        rtl = false,
        rows = listOf(
            numbersTop,
            listOf(
                ch("-", "_"), ch("/", "\\"), ch(":", "|"), ch(";", "~"), ch("(", "<"),
                ch(")", ">"), ch("[", "«"), ch("]", "»"), ch("{", "‹"), ch("}", "›")
            ),
            listOf(
                fn("=+#", KeyCode.SYMBOLS, 1.25f),
                ch("@", "©"), ch("#", "€"), ch("$", "¥"), ch("%", "‰"), ch("&"),
                ch("*", "°"), ch("+", "±"), ch("=", "≠"), backspaceKey()
            ),
            listOf(
                fn("ABC", KeyCode.ABC, 1.3f),
                fn("lang", KeyCode.LANG, 1.0f),
                fn("space", KeyCode.SPACE, 1.7f),
                ch(","), ch("?"), ch("!"), ch("\"", "«"), ch("'", "’"), ch("."),
                fn("enter", KeyCode.ENTER, 1.3f)
            )
        )
    )

    /** Page 3 ("=+#"): math, currency, special and programming symbols. */
    val SYMBOLS: KeyboardLayout = KeyboardLayout(
        id = "sym",
        rtl = false,
        rows = listOf(
            listOf(
                ch("×", "÷"), ch("±"), ch("√"), ch("∞"), ch("≈"),
                ch("≠"), ch("≤"), ch("≥"), ch("∑"), ch("π")
            ),
            listOf(
                ch("$", "¥"), ch("€", "£"), ch("₽"), ch("₹"), ch("₺"),
                ch("₿"), ch("¢"), ch("‰"), ch("°"), ch("•")
            ),
            listOf(
                fn("?123", KeyCode.NUMBERS, 1.25f),
                ch("~", "`"), ch("|", "\\"), ch("^"), ch("©", "®", "™"),
                ch("«"), ch("»"), ch("¡"), ch("¿"), backspaceKey()
            ),
            listOf(
                fn("ABC", KeyCode.ABC, 1.35f),
                fn("123", KeyCode.NUMERIC, 1.15f),
                fn("lang", KeyCode.LANG, 1.1f),
                fn("space", KeyCode.SPACE, 2.1f),
                ch("<"), ch(">"),
                fn("enter", KeyCode.ENTER, 1.35f)
            )
        )
    )

    /** Page 4: dedicated number pad (used for number/date fields). */
    val NUMERIC: KeyboardLayout = KeyboardLayout(
        id = "numeric",
        rtl = false,
        rows = listOf(
            listOf(ch("1"), ch("2"), ch("3"), backspaceKey()),
            listOf(ch("4"), ch("5"), ch("6"), ch("-")),
            listOf(ch("7"), ch("8"), ch("9"), ch(".")),
            listOf(
                fn("ABC", KeyCode.ABC, 1.15f),
                ch("0"),
                fn("lang", KeyCode.LANG, 1.1f),
                fn("enter", KeyCode.ENTER, 1.25f)
            )
        )
    )

    /** Phone dial pad (used for phone-number fields). */
    val PHONE: KeyboardLayout = KeyboardLayout(
        id = "phone",
        rtl = false,
        rows = listOf(
            listOf(ch("1"), ch("2"), ch("3"), backspaceKey()),
            listOf(ch("4"), ch("5"), ch("6"), ch("+")),
            listOf(ch("7"), ch("8"), ch("9"), ch("*")),
            listOf(
                fn("ABC", KeyCode.ABC, 1.0f),
                ch("0"),
                ch("#"),
                fn("lang", KeyCode.LANG, 0.95f),
                fn("enter", KeyCode.ENTER, 1.15f)
            )
        )
    )

    private val EMOJIS = listOf(
        "😀", "😁", "😂", "🙂", "😉", "😊", "😍", "😘",
        "😎", "🤩", "🤔", "😐", "😴", "😢", "😭", "😡",
        "👍", "👎", "👌", "🙏", "👏", "💪", "🤝", "👋",
        "❤️", "🔥", "✨", "🎉", "🎁", "🌹", "☕", "🍎",
        "🚀", "💡", "📌", "📱", "💻", "🎵", "📷", "⏰",
        "✅", "❌", "⭐", "💯", "😅", "🤗", "🤷", "🙌"
    )

    val EMOJI: KeyboardLayout = KeyboardLayout(
        id = "emoji",
        rtl = false,
        rows = EMOJIS.chunked(8).map { row -> row.map { KeySpec(label = it, output = it, code = KeyCode.CHAR) } } + listOf(
            listOf(
                fn("ABC", KeyCode.ABC, 1.4f),
                fn("space", KeyCode.SPACE, 4.0f),
                backspaceKey(),
                fn("enter", KeyCode.ENTER, 1.5f)
            )
        )
    )

    /** Letter layouts keyed by ISO language code. */
    private val BY_LANG: Map<String, KeyboardLayout> = mapOf(
        "en" to ENGLISH,
        "fa" to PERSIAN,
        "es" to SPANISH,
        "fr" to FRENCH,
        "pt" to PORTUGUESE,
        "ru" to RUSSIAN,
        "ar" to ARABIC,
        "hi" to HINDI
    )

    fun languageLayout(lang: String): KeyboardLayout? = BY_LANG[lang]

    fun byId(id: String): KeyboardLayout = when (id) {
        "num" -> NUMBERS
        "sym" -> SYMBOLS
        "numeric" -> NUMERIC
        "phone" -> PHONE
        "emoji" -> EMOJI
        else -> BY_LANG[id] ?: ENGLISH
    }
}
