package com.mahamir.mahakey.lang

import com.mahamir.mahakey.ui.KeyboardLayout
import com.mahamir.mahakey.ui.Layouts

/**
 * Central registry of every language MAHAKEY knows about.
 *
 * Capabilities are declared separately and honestly:
 *  - layout      : a real keyboard layout exists and can type the script
 *  - voice       : a verified offline TinyASR model is bundled (en, fa)
 *  - translation : an offline translation model exists (none yet)
 *
 * Adding a language = add a row here + a layout in [Layouts] (+ a verified
 * model pack when speech or translation support becomes available).
 */
data class LanguageInfo(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val shortLabel: String,
    val rtl: Boolean,
    val layout: Boolean,
    val voice: Boolean,
    val voiceModel: String,
    val translation: Boolean,
    val note: String = ""
)

object Languages {
    const val DEFAULT_PRIMARY = "en"
    const val DEFAULT_SECONDARY = "fa"

    val ALL: List<LanguageInfo> = listOf(
        LanguageInfo("en", "English", "English", "EN", false, true, true, "en-fa", false),
        LanguageInfo("fa", "فارسی", "Persian", "فا", true, true, true, "fa / en-fa", false),
        LanguageInfo("es", "Español", "Spanish", "ES", false, true, false, "", false),
        LanguageInfo("zh", "简体中文", "Chinese (Simplified)", "ZH", false, false, false, "", false,
            note = "needs a pinyin conversion engine"),
        LanguageInfo("hi", "हिन्दी", "Hindi", "HI", false, true, false, "", false),
        LanguageInfo("ar", "العربية", "Arabic", "AR", true, true, false, "", false),
        LanguageInfo("fr", "Français", "French", "FR", false, true, false, "", false),
        LanguageInfo("pt", "Português", "Portuguese", "PT", false, true, false, "", false),
        LanguageInfo("ru", "Русский", "Russian", "RU", false, true, false, "", false),
        LanguageInfo("ja", "日本語", "Japanese", "JA", false, false, false, "", false,
            note = "needs a kana-kanji conversion engine")
    )

    private val BY_CODE: Map<String, LanguageInfo> = ALL.associateBy { it.code }

    fun find(code: String): LanguageInfo? = BY_CODE[code]

    fun layoutFor(code: String, mode: String): KeyboardLayout = when (mode) {
        "num" -> Layouts.NUMBERS
        "sym" -> Layouts.SYMBOLS
        "numeric" -> Layouts.NUMERIC
        "phone" -> Layouts.PHONE
        "emoji" -> Layouts.EMOJI
        else -> Layouts.languageLayout(code) ?: Layouts.ENGLISH
    }

    /**
     * Speech recognition always follows the active keyboard language.
     * Unknown or keyboard-less codes fall back to English so a deleted or
     * stale stored value can never select another language silently.
     */
    fun speechLanguage(keyboardCode: String): String =
        if (supportsTyping(keyboardCode)) keyboardCode else DEFAULT_PRIMARY

    fun supportsTyping(code: String): Boolean = BY_CODE[code]?.layout == true

    /** Bundled offline speech recognition exists for English and Persian only. */
    fun supportsVoice(code: String): Boolean = code == "en" || code == "fa"

    /** Offline translation is not implemented for any language yet. */
    fun supportsTranslation(code: String): Boolean = BY_CODE[code]?.translation == true

    /** Next enabled typing language in the user's favourites (wraps around). */
    fun nextFavorite(current: String, favorites: List<String>): String {
        val list = favorites.filter { supportsTyping(it) }.distinct()
        if (list.isEmpty()) return if (current == "en") "fa" else "en"
        if (list.size == 1) return list[0]
        val i = list.indexOf(current)
        return if (i < 0) list[0] else list[(i + 1) % list.size]
    }

    /** One-line capability summary for the Language Manager. */
    fun summary(lang: LanguageInfo): String {
        val parts = ArrayList<String>()
        parts.add(if (lang.layout) "keyboard yes" else "keyboard no")
        parts.add(if (lang.voice) "voice yes" else "voice no")
        parts.add(if (lang.translation) "translation yes" else "translation no")
        return parts.joinToString(" · ")
    }
}
